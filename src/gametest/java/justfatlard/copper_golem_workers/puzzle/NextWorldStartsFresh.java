package justfatlard.copper_golem_workers.puzzle;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.arena.Games;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/** A world closed in the middle of a match leaves nothing of it for the first match of the next world opened. */
public final class NextWorldStartsFresh implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		GolemPuzzles game = (GolemPuzzles) Games.game(GolemPuzzles.ID);
		String[] ids = new String[2];
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Room room = Match.play(session, 1);
			ids[0] = ask(session, server -> {
				BlockPos beside = room.at(3, 0, 7);
				session.player().teleportTo(room.level(), beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5, Set.of(), 90F, 10F, true);
				return GameRun.of(session.player()).id();
			});
			session.waitTicks(10);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			session.waitTicks(10);
			check(!hint(session, game).endsWith("Pell can help"), "Pell was not asked, so this asks nothing: \"" + hint(session, game) + "\"");
			context.runOnClient(mc -> mc.gui.screen().onClose());
		});
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Match.play(session, 1);
			ids[1] = ask(session, server -> GameRun.of(session.player()).id());
			check(ids[0].equals(ids[1]), "the two worlds number their matches apart, so this asks nothing: " + ids[0] + ", " + ids[1]);
			check(hint(session, game).endsWith("Pell can help"), "a match in the last world is still going in this one, with Pell asked already: \"" + hint(session, game) + "\"");
		});
		System.out.println("[copper-golem-workers test] PASSED NextWorldStartsFresh");
	}

	private static String hint(Smoke.Session session, GolemPuzzles game) {
		return ask(session, server -> game.hint(GameRun.of(session.player()), session.player()));
	}
}
