package justfatlard.copper_golem_workers.gametest;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Statues;
import justfatlard.copper_golem_workers.integration.GolemLessons;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import justfatlard.village_quests.api.LessonApi;
import justfatlard.village_quests.quest.LessonProgress;
import justfatlard.village_quests.quest.LessonQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * The toolsmith's golem lessons are registered with Village Quests, every program a lesson tells
 * the player to write reads as the language and passes that lesson's check, and the first lesson is
 * finished by a recorded program in the player's own programs, which the toolsmith reads and
 * leaves where it was. A golem made a statue carries its program to the last lesson.
 */
public final class ToolsmithTeaches implements FabricClientGameTest {

	/** Every chance in a lesson's policy taken: the offer is made whenever it may be. */
	private static final Random ALWAYS = new Random() {
		@Override
		public float nextFloat() {
			return 0F;
		}
	};

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.ask(session, server -> {
				LessonApi.Craft craft = LessonApi.registered().stream()
					.filter(registered -> registered.key().equals(GolemLessons.KEY)).findFirst().orElse(null);
				check(craft != null, "the golem lessons are not registered with Village Quests");
				check(craft.profession().equals(GolemLessons.PROFESSION), "the golem lessons are taught by " + craft.profession());
				check(craft.lessons().size() == 7, "the golem lessons are " + craft.lessons().size() + " long");

				// What the lessons tell the player to write, as they say it.
				expect(GolemLessons.RECORDED, "take brick from 1 2 3\nput brick into 4 5 6\n", "take brick from 1 2 3\n");
				expect(GolemLessons.NEAREST, "take any from nearest chest\nput any into nearest barrel\n", "take any from 1 2 3\n");
				expect(GolemLessons.WHEN, "when powered nearest lever\ntake any from nearest barrel\n", "take any from nearest barrel\n");
				expect(GolemLessons.IF, "if nearest barrel has any\ntake any from nearest barrel\nput any into nearest chest\nend\n", "wait 20\n");
				expect(GolemLessons.REPEAT, "repeat 3\nwait 20\nend\n", "wait 20\n");
				expect(GolemLessons.TALKS, "on click\nask Hello, what do you need?\nend\nend\n", "look at nearest player\n");

				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(0, 0, -90), 4, 4);
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
				List<Library.Saved> before = Library.own(player);
				player.setAttached(Library.LIBRARY, List.of());

				Villager toolsmith = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				check(toolsmith != null, "could not create a villager");
				VillagerQuest lesson = LessonQuest.tryCreate(toolsmith, "Tess", GolemLessons.PROFESSION, level, player.getUUID(), 100, ALWAYS);
				check(lesson != null, "a toolsmith offered no golem lesson to a player the village knows well");
				check(!lesson.checkCompletion(player), "the first lesson counted as done with no program at all");

				Library.put(player, new Library.Saved(UUID.randomUUID(), "Typed", null, "take brick from 1 2 3\n"));
				check(!lesson.checkCompletion(player), "the first lesson counted as done with a program that only takes");
				Library.Saved recorded = new Library.Saved(UUID.randomUUID(), "Recorded", null, "take brick from 1 2 3\nput brick into 4 5 6\n");
				Library.put(player, recorded);
				check(lesson.checkCompletion(player), "the first lesson did not see a recorded program among the player's own");
				lesson.onComplete(player);
				check(LessonProgress.beatsDone(level, player.getUUID(), toolsmith.getUUID(), GolemLessons.KEY) == 1,
					"finishing the first lesson did not count");
				check(Library.find(player, recorded.id()) != null, "the toolsmith took the player's program");

				// The last lesson: a golem's statue, carrying its program.
				player.setAttached(Library.LIBRARY, before);
				CopperGolem golem = Kit.golem(level, center.offset(2, 0, 0));
				golem.setAttached(Owners.OWNER, player.getUUID());
				Programs.assign(golem, Program.parse("take any from nearest chest\nput any into nearest barrel\n").program());
				check(GolemLessons.NEAREST.shownBy(player), "a golem of the player's nearby, running the program, was not seen");
				check(!GolemLessons.STATUE.shownBy(player), "the statue lesson passed with no statue");
				check(Statues.become(level, golem), "the golem did not become a statue");
				if (!(level.getBlockEntity(center.offset(2, 0, 0)) instanceof CopperGolemStatueBlockEntity statue)) {
					throw new AssertionError("no statue where the golem stood");
				}
				ItemStack carried = new ItemStack(level.getBlockState(center.offset(2, 0, 0)).getBlock().asItem());
				carried.set(DataComponents.CUSTOM_DATA, statue.components().get(DataComponents.CUSTOM_DATA));
				check(GolemLessons.STATUE.test(carried), "a statue carrying a program did not pass the statue lesson");
				check(GolemLessons.NEAREST.test(carried), "a statue did not show the program it carries");
				level.removeBlock(center.offset(2, 0, 0), false);
				return null;
			});
			Kit.said("the toolsmith's seven golem lessons are registered, and the first is finished by a recorded program");
		});
		Kit.passed("ToolsmithTeaches");
	}

	/** {@code does} passes the lesson, and {@code doesNot} parses and does not. */
	private static void expect(GolemLessons.Wants wants, String does, String doesNot) {
		Program.Parsed yes = Program.parse(does);
		check(yes.ok(), "a program a lesson asks for does not parse: " + does + yes.problems());
		check(wants.does().test(yes.program()), "a program a lesson asks for does not pass it: " + does);
		Program.Parsed no = Program.parse(doesNot);
		check(no.ok() && !wants.does().test(no.program()), "a program a lesson does not ask for passes it: " + doesNot);
	}
}
