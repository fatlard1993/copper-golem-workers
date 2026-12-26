package justfatlard.copper_golem_workers.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Statues;
import justfatlard.pandorical.program.Program;
import justfatlard.pandorical.program.Step;
import justfatlard.pandorical.program.Target;
import justfatlard.pandorical.program.Trigger;
import justfatlard.village_quests.api.LessonApi;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A toolsmith teaching the golem's program language, one small program at a time.
 *
 * <p>Registered with Village Quests when that mod is present. The language is the hardest thing in
 * this mod to find your way into, and the README is a reference, not a road: it lists every step at
 * once. The lessons are the road. Record one first, so the first program is something the player
 * did rather than wrote; then the four words that turn a recording into a program (nearest, when,
 * if, repeat); then a golem that talks back; then carrying one as a statue.
 *
 * <p>A toolsmith, because a golem here is a tool you make and then teach: built from copper, fitted
 * with what it holds, and worth exactly what its program is worth. Nobody else in a village works
 * with copper and tools at once.
 *
 * <p>What a lesson asks for is a program, not an item, so the check reads programs: the player's own
 * (where Record, the screen and {@code /golem program set} all keep them), any golem of theirs
 * standing near them, and a golem statue in their inventory, which carries its program on it. The
 * lesson's {@link LessonApi.Lesson#wants} is a {@link Wants}, which answers for a statue in hand,
 * and {@link LessonApi.Hooks#holdsElsewhere} asks the same of the rest. The last lesson wants the
 * statue itself.
 *
 * <p>This class must only be touched behind a mod-loaded check. It refers to Village Quests types
 * directly, so loading it without that mod present throws.
 */
public final class GolemLessons {
	private GolemLessons() {}

	public static final String KEY = "copper-golem-workers:golem-programs";
	public static final String PROFESSION = "toolsmith";

	/** How far from the player a golem of theirs counts as shown. */
	private static final double NEAR = 16.0;

	/**
	 * What a lesson wants: a program that does a thing. Tested against a stack it answers for a golem
	 * statue carrying such a program; {@link #shownBy} answers for the player's programs and golems.
	 *
	 * @param statueOnly only a statue will do: the lesson is the statue
	 */
	public record Wants(Predicate<Program> does, boolean statueOnly) implements Predicate<ItemStack> {
		@Override
		public boolean test(ItemStack stack) {
			Library.Saved saved = Statues.programOn(stack);
			return saved != null && !saved.isSort() && this.does.test(parse(saved.text()));
		}

		/** Whether one of the player's own programs, or a golem of theirs nearby, does it. */
		public boolean shownBy(ServerPlayer player) {
			if (this.statueOnly) return false;
			for (Library.Saved saved : Library.own(player)) {
				if (this.does.test(parse(saved.text()))) return true;
			}
			if (!(player.level() instanceof ServerLevel level)) return false;
			List<CopperGolem> golems = level.getEntities(EntityTypes.COPPER_GOLEM, player.getBoundingBox().inflate(NEAR),
				golem -> player.getUUID().equals(Owners.of(golem)));
			for (CopperGolem golem : golems) {
				Program running = Programs.programOf(golem);
				if (running != null && this.does.test(running)) return true;
			}
			return false;
		}
	}

	/** The program a text reads as, or an empty one for text with a mistake in it, which does nothing. */
	private static Program parse(String text) {
		Program.Parsed parsed = Program.parse(text);
		return parsed.ok() ? parsed.program() : new Program(List.of());
	}

	private static boolean has(Program program, Class<? extends Step> kind) {
		for (Step step : program.steps()) {
			if (kind.isInstance(step)) return true;
		}
		return false;
	}

	/** Every place a step names, for asking whether any of them is found rather than given. */
	private static List<Target> places(Program program) {
		List<Target> places = new ArrayList<>();
		for (Step step : program.steps()) {
			switch (step) {
				case Step.Take take -> places.add(take.from());
				case Step.Put put -> places.add(put.into());
				case Step.Use use -> places.add(use.at());
				case Step.Break breaking -> places.add(breaking.at());
				case Step.Place place -> places.add(place.at());
				case Step.PlaceOn placeOn -> places.add(placeOn.on());
				case Step.Walk walk -> places.add(walk.to());
				case Step.Throw toss -> places.add(toss.toward());
				default -> {}
			}
		}
		return places;
	}

	// What each lesson wants, by name, so the tests can ask for the same.

	public static final Wants RECORDED = new Wants(program -> has(program, Step.Take.class) && has(program, Step.Put.class), false);
	public static final Wants NEAREST = new Wants(program -> places(program).stream().anyMatch(Target.Nearest.class::isInstance), false);
	public static final Wants WHEN = new Wants(program ->
		program.trigger() instanceof Trigger.WhenPowered || program.trigger() instanceof Trigger.WhilePowered, false);
	public static final Wants IF = new Wants(program -> has(program, Step.If.class), false);
	public static final Wants REPEAT = new Wants(program -> has(program, Step.Repeat.class), false);
	public static final Wants TALKS = new Wants(program -> has(program, Step.OnClick.class) && has(program, Step.Ask.class), false);
	public static final Wants STATUE = new Wants(program -> !program.steps().isEmpty(), true);

	public static void register() {
		LessonApi.register(new LessonApi.Craft(
			KEY,
			PROFESSION,
			LessonApi.Policy.standard(),
			lessons(),
			new LessonApi.Openings(
				LessonApi.lines(
					"{former} has died, and I'm sorry. They were teaching you to program golems, and I can teach you the rest. ",
					"I know {former} was teaching you to program golems. I can carry on now that they've died. ",
					"You were {former}'s student. I'll start from where they stopped. "),
				LessonApi.lines(
					"I've got your next golem lesson ready. Ask me for work when you have a minute.",
					"I can teach you something else about golems. Ask me for work when you want to start.",
					"Your next golem lesson is ready. It's only one more word to learn."),
				LessonApi.lines(
					"{former} has died. They were teaching you to program golems, weren't they? I can teach you the rest if "
						+ "you ask me for work.",
					"I heard about {former}. I know golems too, so ask me for work if you want to finish your lessons."),
				LessonApi.lines(
					"You know how to program a copper golem! Somebody taught you well.",
					"I hear you can write a program for a copper golem. Not many people can.",
					"{mentor} taught you to program golems, didn't they? They're a good teacher.")),
			new LessonApi.Hooks() {
				/** The work is a program, and the program is the player's: shown, never handed over. */
				@Override
				public boolean takesTheWork() {
					return false;
				}

				@Override
				public boolean holdsElsewhere(ServerPlayer player, Predicate<ItemStack> wanted) {
					return wanted instanceof Wants wants && wants.shownBy(player);
				}

				@Override
				public void onGraduate(ServerPlayer player, ServerLevel world, LessonApi.Teacher teacher) {
					teacher.give(new ItemStack(Items.HONEYCOMB, 4));
					teacher.says("Here's some honeycomb. Use it on a copper golem and it stops going green. A golem that goes "
						+ "fully green turns into a statue.");
					teacher.laterInTheVillage("I heard you finished all the golem lessons. Now you can have one carry things "
						+ "between your chests all day!", 0);
				}
			}));
	}

	private static List<LessonApi.Lesson> lessons() {
		return List.of(
			new LessonApi.Lesson(
				"A copper golem can work for you. Sneak and right-click one with an empty hand, and it's yours. Do the same "
					+ "again and press Record. Now show it the job: take something from one chest, put it in another, "
					+ "and hold sneak to stop. You have a minute. Then come and tell me.",
				"record a copper golem taking from one chest and putting in another, then tell {name}",
				"Well done, that's your first program.",
				"Your golem has written down two steps: take from this chest, and put into that one. That's a program, and the "
					+ "golem will repeat it.",
				"If you open its programs and press Text, you can read those steps as words. The golem starts at the top line, "
					+ "goes down to the bottom, and then starts again.",
				Items.CHEST, RECORDED, 6),

			new LessonApi.Lesson(
				"The numbers in your golem's program are the exact places of your chests. If you move a chest, the golem can't "
					+ "find it. Change the numbers to the words nearest chest, so the line says: take any from nearest "
					+ "chest. Then come and tell me.",
				"change a golem program to say nearest instead of numbers, then tell {name}",
				"Well done, now it can find a chest by itself.",
				"Nearest means the closest one the golem can walk to, up to 16 blocks away and 8 blocks up or down. Use "
					+ "numbers when it has to be one exact block, and nearest when any will do.",
				"You can put any block after nearest, like nearest barrel or nearest lever. A # means a whole group, so #logs "
					+ "is every kind of log. Home is where the golem stood when you gave it the program, so walk to "
					+ "home sends it back there.",
				Items.COMPASS, NEAREST, 6),

			new LessonApi.Lesson(
				"A golem repeats its program all day. If you only want it to work sometimes, make the first line say: when "
					+ "powered nearest lever. Then put a lever near the golem. It will wait until you switch the lever "
					+ "on. Come and tell me when you've done it.",
				"start a golem program with when powered, then tell {name}",
				"Well done, now it waits for you.",
				"With when powered, the golem does its steps once each time the lever is switched on. With while powered, it "
					+ "keeps going for as long as the lever is on. Buttons, pressure plates and daylight detectors "
					+ "work too.",
				"If a golem puffs smoke and walks away, one of its steps went wrong. Look at the golem and type /golem "
					+ "program, and it tells you which line and why. Usually the chest was full.",
				Items.LEVER, WHEN, 8),

			new LessonApi.Lesson(
				"A golem can check something before it does a job. Write: if nearest barrel has any. Put the steps under that, "
					+ "and then a line that says end. It only does those steps when there's something in the barrel. "
					+ "Tell me when you've written one.",
				"write a golem program with an if in it, then tell {name}",
				"Well done. Remember that every if needs its own end.",
				"The golem checks from where it's standing, without walking over. If the answer is yes, it does the steps "
					+ "between if and end. If it's no, it skips them.",
				"Put else before the end, and the steps after it happen when the answer is no. You can also ask if a crop is "
					+ "grown, if it's holding something, if it's night, if it's raining, or if there's a monster near. "
					+ "Put not in front to ask the opposite.",
				Items.BARREL, IF, 8),

			new LessonApi.Lesson(
				"If you want a golem to do something three times, you don't have to write it three times. Write repeat 3, then "
					+ "the steps, then end. Make a program with a repeat in it and tell me.",
				"write a golem program with a repeat in it, then tell {name}",
				"Well done. A repeat can go up to 1,000 times.",
				"The golem does the steps between repeat and end as many times as you said, and then goes on to the line after "
					+ "end.",
				"You can put repeats and ifs inside each other. To chop down a tree, check for a log with an if, and put a "
					+ "repeat inside it that chops until there are none left. If you're using blocks instead of text, "
					+ "press end when you've put in all the steps that belong inside.",
				Items.REPEATER, REPEAT, 10),

			new LessonApi.Lesson(
				"Your golem can talk to people! Write these four lines: on click, then ask Hello, what do you need?, then end, "
					+ "then end again. When somebody right-clicks the golem, they'll see the question. Tell me when it "
					+ "works.",
				"write a golem program with on click and ask, then tell {name}",
				"Well done, now it talks!",
				"To give people answers to pick from, put lines that start with choice under the ask. Each choice is a button, "
					+ "and the steps under it happen when somebody presses that button.",
				"Inside on click, the word clicker means the person who clicked. So take emerald from clicker, then give "
					+ "diamond to clicker, makes a shop. You can still sneak and right-click the golem with an empty "
					+ "hand to open its programs.",
				Items.EMERALD, TALKS, 10),

			new LessonApi.Lesson(
				"This is the last lesson. Open your golem's programs and press Statue. The golem turns into a statue and keeps "
					+ "its program. Break the statue with a pickaxe and bring it to me.",
				"show {name} a golem statue that carries a program",
				"Well done! You can keep the statue.",
				"When you put the statue down, it turns back into your golem and starts its program from the top. Wherever you "
					+ "put it is its new home.",
				"Statues with the same program stack, so you can carry a lot of golems at once. You can also press Share to "
					+ "give a program to a friend, or to everybody on the server. Programs that say nearest will work "
					+ "for them too.",
				Items.COPPER_GOLEM_STATUE.weathering().unaffected(), STATUE, 12));
	}
}
