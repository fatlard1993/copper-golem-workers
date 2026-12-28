package justfatlard.copper_golem_workers.puzzle;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.api.GameRun;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/**
 * A level starts and is solved with nothing opened over it, only a line saying the job and that Pell can
 * help; clicked, he opens his full help every time, and the line leaves him out from then on.
 */
public final class PellWaitsToBeAsked implements FabricClientGameTest {
	/** What the line has room for on the corner board. */
	private static final int ROOM = 60;

	@Override
	public void runTest(ClientGameTestContext context) {
		for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
			check((puzzle.job() + ". Pell can help").length() <= ROOM, puzzle.name() + "'s line is too long for the board: " + puzzle.job());
		}
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			GolemPuzzles game = FabricLoader.getInstance().getEntrypoints(ArenaGame.ENTRYPOINT, ArenaGame.class).stream()
				.filter(GolemPuzzles.class::isInstance).map(GolemPuzzles.class::cast).findFirst().orElseThrow();
			Room room = Match.play(session, 1);
			session.waitTicks(40);
			check(context.computeOnClient(mc -> mc.gui.screen() == null), "something opened over the level as it started");
			check(line(session, game).endsWith("Pell can help"), "the line does not say who can help: " + line(session, game));

			for (int click = 0; click < 2; click++) {
				ask(session, server -> {
					BlockPos beside = room.at(3, 0, 7);
					session.player().teleportTo(room.level(), beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5, Set.of(), 90F, 10F, true);
					return null;
				});
				session.waitTicks(10);
				context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
				session.waitTicks(10);
				check(context.computeOnClient(mc -> mc.gui.screen() != null), "Pell did not answer click " + (click + 1));
				context.runOnClient(mc -> mc.gui.screen().onClose());
				session.waitTicks(10);
			}

			check(line(session, game).equals(Puzzles.ALL.getFirst().job()), "the line still sends them to Pell after they have been: " + line(session, game));
			ask(session, server -> {
				room.set(9, 0, 2, net.minecraft.world.level.block.Blocks.AIR);
				room.container(9, 2, net.minecraft.world.level.block.Blocks.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COPPER_INGOT, 16));
				return null;
			});
			check(Match.waitFor(session, 200, () -> justfatlard.pvp_dimensions.arena.Levels.solved(session.player(), GolemPuzzles.ID) == 1) >= 0, "the level was not solved, so this proves nothing");
			session.waitTicks(20);
			check(context.computeOnClient(mc -> mc.gui.screen() == null), "something opened over the level as it was solved");
			check(line(session, game).startsWith("Solved!"), "a solved level's line says \"" + line(session, game) + "\"");
		});
		System.out.println("[copper-golem-workers test] PASSED PellWaitsToBeAsked");
	}

	private static String line(Smoke.Session session, GolemPuzzles game) {
		return ask(session, server -> game.hint(GameRun.of(session.player()), session.player()));
	}
}
