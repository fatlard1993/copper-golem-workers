package justfatlard.copper_golem_workers.puzzle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import justfatlard.pvp_dimensions.api.GameRun;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/** Every level as it is really played, in an arena made for it: whole when the player arrives, and solved by its own answer. */
public final class SolvedInAMatch implements FabricClientGameTest {
	private static final int GIVE_UP = 2400;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			List<String> wrong = new ArrayList<>();
			for (int level = 1; level <= Puzzles.ALL.size(); level++) {
				Puzzles.Puzzle puzzle = Puzzles.ALL.get(level - 1);
				Room room = Match.play(session, level);
				session.waitTicks(60);
				List<String> loose = ask(session, server -> room.level().getEntitiesOfClass(ItemEntity.class, room.box()).stream().map(item -> item.getItem().toString()).toList());
				if (!loose.isEmpty()) wrong.add(puzzle.name() + " has come apart before anything is done: " + loose + " on the floor");

				ask(session, server -> {
					List<CopperGolem> golems = new ArrayList<>(room.golems());
					golems.sort(Comparator.comparingInt(CopperGolem::getId));
					for (int g = 0; g < golems.size(); g++) Programs.assign(golems.get(g), Program.parse(puzzle.answers().get(g)).program());
					return null;
				});
				session.waitTicks(40);
				if (puzzle.outfit() != null) {
					ask(session, server -> {
						ServerPlayer player = session.player();
						CopperGolem golem = room.golems().getFirst();
						BlockPos beside = golem.blockPosition().south();
						player.teleportTo(room.level(), beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5, java.util.Set.of(), 180F, 0F, true);
						return UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, golem, null);
					});
				}
				int at = level;
				int took = Match.waitFor(session, GIVE_UP, () -> justfatlard.pvp_dimensions.arena.Levels.solved(session.player(), GolemPuzzles.ID) >= at);
				if (took < 0) {
					wrong.add(puzzle.name() + " is not solved by its own answer (" + ask(session, server -> room.golems().stream().map(Programs::lastFailure)
						.filter(Objects::nonNull).findFirst().orElse("no step failed")) + ")");
				}
				System.out.println("[copper-golem-workers test] " + puzzle.name() + " in a match: " + (took < 0 ? "not solved" : "solved after " + took + " ticks"));
				ask(session, server -> {
					server.getCommands().performPrefixedCommand(session.player().createCommandSourceStack(), "pvp leave");
					return null;
				});
				check(Match.waitFor(session, 600, () -> GameRun.of(session.player()) == null) >= 0, "they could not leave " + puzzle.name());
			}
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[copper-golem-workers test] PASSED SolvedInAMatch");
	}
}
