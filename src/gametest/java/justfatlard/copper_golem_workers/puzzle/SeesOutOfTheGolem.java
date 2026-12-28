package justfatlard.copper_golem_workers.puzzle;

import com.mojang.blaze3d.platform.InputConstants;
import justfatlard.copper_golem_workers.Possession;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.GameType;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/**
 * Whoever is recording a golem has it neither in their view nor under their crosshair, while somebody
 * else still sees it at work, and in a match, where players may break nothing, they can still show it
 * breaking. The golem and the game mode are back once it ends.
 */
public final class SeesOutOfTheGolem implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Room room = Match.play(session, 5);
			context.runOnClient(mc -> mc.gui.setScreen(null));
			check(ask(session, server -> session.player().gameMode()) == GameType.ADVENTURE, "a match is no longer in adventure mode, so breaking proves nothing");
			ServerPlayer other = ask(session, server -> Match.somebodyElse(server, "Onlooker"));
			CopperGolem golem = Match.record(session);
			session.waitTicks(20);
			check(context.computeOnClient(mc -> mc.level.getEntity(golem.getId()) == null), "the golem being recorded is still drawn round its recorder's eyes");
			check(ask(session, server -> golem.broadcastToPlayer(other)), "somebody else is no longer shown the golem being recorded");

			BlockPos carrot = room.at(6, 0, 1);
			ask(session, server -> {
				session.player().teleportTo(room.level(), carrot.getX() + 0.5, carrot.getY(), carrot.getZ() + 1.6, java.util.Set.of(), 180F, 30F, true);
				return null;
			});
			session.waitTicks(10);
			check(ask(session, server -> !room.level().getBlockState(carrot).isAir()), "there is no carrot to break, so breaking it proves nothing");
			context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_LEFT, 20);
			session.waitTicks(10);
			check(ask(session, server -> room.level().getBlockState(carrot).isAir()), "a carrot could not be broken while recording in a match");

			ask(session, server -> {
				Possession.endFor(session.player());
				check(session.player().gameMode() == GameType.ADVENTURE, "the match's own game mode did not come back");
				return null;
			});
			session.waitTicks(20);
			check(context.computeOnClient(mc -> mc.level.getEntity(golem.getId()) != null), "the golem did not come back into view after recording");
			ask(session, server -> {
				server.getPlayerList().remove(other);
				return null;
			});
		});
		System.out.println("[copper-golem-workers test] PASSED SeesOutOfTheGolem");
	}
}
