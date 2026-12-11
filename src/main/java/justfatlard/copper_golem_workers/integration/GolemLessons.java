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
					"{former} is gone. They had you teaching golems, and a golem half taught is worse than one left sorting. ",
					"You were learning golems off {former}, weren't you. I'd not have butted in while they were about. Since they aren't: ",
					"*sets down a copper ingot* {former}'s student. I know about how far they got you. "),
				LessonApi.lines(
					"I've the next one for you when you've a minute. Bring your golem's programs with you. In your head is fine.",
					"*tapping a copper rod* There's another lesson when you want it. The golems aren't going anywhere.",
					"Next one's ready. It's one more word. They're all only one more word."),
				LessonApi.lines(
					"{former} is gone. There's a golem by their workshop still doing the last thing they showed it.",
					"You'll have heard about {former}. They were teaching you to talk to golems, weren't they."),
				LessonApi.lines(
					"*watches a golem go by* One of yours? It isn't wandering. Somebody taught you to say nearest.",
					"You've not once asked me why your golem is puffing smoke. That means you know to ask it.",
					"{mentor} taught you golems, didn't they. They always start people on Record.")),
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
					teacher.says("Honeycomb. Rub it on a golem and its copper stops going green, so it never turns into a statue by itself.");
					teacher.laterInTheVillage("Somewhere near the village a copper golem is carrying a stack from one chest to another, "
						+ "and back again, and nobody is telling it to.", 0);
				}
			}));
	}

	private static List<LessonApi.Lesson> lessons() {
		return List.of(
			new LessonApi.Lesson(
				"You've seen the copper golems shuffling things about. One of them can work for you. Sneak and right-click one "
					+ "with an empty hand and it's yours. Do it again and press Record. For a minute you are the golem. Open one "
					+ "chest, then another, and hold sneak to stop. Then come and tell me what it wrote down.",
				"record a golem taking from one chest and putting in another, then see {name}",
				"Sneak, empty hand, Record. Hold sneak to stop.",
				"*looks at the golem's rod* Two lines. Take from here, put into there. That's a program. You didn't write it, you did "
					+ "it, and the golem wrote it down for you.",
				"Open its programs again and press Text. Same two lines, as words. Every program is only lines like those, read from "
					+ "the top down and then round again from the top.",
				Items.CHEST, RECORDED, 6),

			new LessonApi.Lesson(
				"Your program is full of numbers. Those numbers are one exact chest. Move it a block and your golem stands there "
					+ "puzzled. Change the numbers to the words nearest chest, so the line says take any from nearest chest. "
					+ "Then come and see me.",
				"change a golem program to say nearest instead of numbers, then see {name}",
				"Write nearest chest, not numbers, and it finds its own.",
				"Good. Nearest means the closest one it can walk to, sixteen blocks around and eight up or down. Numbers are for the "
					+ "one block that matters. Words are for any block that will do.",
				"Any block name goes after nearest: nearest barrel, nearest lever. A # in front means a whole family, so #logs is every "
					+ "kind of log. And home is where it stood when you gave it the program. walk to home sends it back.",
				Items.COMPASS, NEAREST, 6),

			new LessonApi.Lesson(
				"A golem runs its program over and over, all day, whether you want it to or not. Give it a first line that says "
					+ "when powered nearest lever. Put a lever by it. Now it waits.",
				"start a golem program with when powered, then see {name}",
				"when powered: once each time. while powered: as long as it's on.",
				"*flicks a pretend lever* There. It does its lines once every time the lever goes on, and stands still the rest of the "
					+ "time. A button, a pressure plate or a daylight sensor works the same way.",
				"Now the thing nobody finds out alone. When a golem puffs smoke and walks off, a step went wrong. Look at it and type "
					+ "/golem program. It tells you which line, and why. Most times the chest was full.",
				Items.LEVER, WHEN, 8),

			new LessonApi.Lesson(
				"Now teach it to look before it walks. Write an if. if nearest barrel has any, then the steps, then end. It only does "
					+ "those steps when there's something in the barrel.",
				"write a golem program with an if in it, then see {name}",
				"if, then the steps, then end. Every if needs its own end.",
				"An if asks its question right where the golem stands. It doesn't walk anywhere to ask. Yes, and it does the lines "
					+ "inside. No, and it skips to the end.",
				"Put else before the end, and the lines after it run when the answer is no. There are lots of questions: is grown, for "
					+ "crops. holding. night. raining. monster near. Put not in front of any of them to turn it round.",
				Items.BARREL, IF, 8),

			new LessonApi.Lesson(
				"Doing a thing three times is three times the writing. Unless you write repeat 3, then the steps, then end. Make a "
					+ "program with a repeat in it.",
				"write a golem program with a repeat in it, then see {name}",
				"repeat 3, then the steps, then end. Up to a thousand times.",
				"Repeat does the counting for you. When the count runs out it carries on from the line after the end.",
				"Repeats and ifs go inside each other. The tree farm everyone copies is an if with a repeat inside it, and another if "
					+ "inside that, chopping logs until there are none. In the blocks view, the end comes with the repeat, and new steps go "
					+ "inside until you press end.",
				Items.REPEATER, REPEAT, 10),

			new LessonApi.Lesson(
				"Your golem can talk. Write on click, then ask Hello, what do you need?, then end, and end again. When anybody "
					+ "right-clicks it, the question comes up on their screen.",
				"write a golem program with on click and ask, then see {name}",
				"on click runs when someone clicks it. ask puts up buttons.",
				"*laughs* Every golem I know just stands there. Yours asks you things. Put choice lines under the ask, one for each "
					+ "button, and the steps under a choice run when that button is pressed.",
				"Inside an on click, clicker means whoever clicked. take emerald from clicker. give diamond to clicker. That's a shop that "
					+ "minds itself. You can still sneak and click it with an empty hand to open its programs.",
				Items.EMERALD, TALKS, 10),

			new LessonApi.Lesson(
				"Last one. Open your golem's programs and press Statue. It turns to copper where it stands, program and all. Break it "
					+ "with a pickaxe and bring it to me.",
				"bring {name} a golem statue that carries a program",
				"A statue keeps its program. Set it down and it wakes up working.",
				"*turns the statue over and reads it* There it is, kept in the copper. Set this down anywhere and it wakes up yours, "
					+ "running from the top, and where you set it is its new home.",
				"So now you can carry workers in your pocket, and statues of the same program stack. Press Share to give a program to a "
					+ "friend, or put it on the server for everyone. One that says nearest works for them too.",
				Items.COPPER_GOLEM_STATUE.weathering().unaffected(), STATUE, 12));
	}
}
