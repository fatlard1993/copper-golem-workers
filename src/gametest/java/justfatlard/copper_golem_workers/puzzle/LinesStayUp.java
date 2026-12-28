package justfatlard.copper_golem_workers.puzzle;

import java.util.Map;
import justfatlard.copper_golem_workers.Possession;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.pvp_dimensions.ui.GameHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/** The job of somebody playing alone stays in sight, in the corner where PvP Dimensions has a board there and else above the hotbar, where a recording's count is not written over by it. */
public final class LinesStayUp implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Match.play(session, 1);
			String job = Puzzles.ALL.getFirst().job();
			for (int tick = 0; tick < 100; tick += 5) {
				check(tells(context, session, job), "with the level just begun, the line reads \"" + line(context) + "\" and the board \"" + board(session) + "\"");
				session.waitTicks(5);
			}
			Match.record(session);
			session.waitTicks(15);
			for (int tick = 0; tick < 100; tick += 5) {
				check(line(context).startsWith("Recording"), "while recording, the line reads \"" + line(context) + "\"");
				session.waitTicks(5);
			}
			ask(session, server -> {
				Possession.endFor(session.player());
				return null;
			});
			ask(session, server -> {
				ServerPlayer player = session.player();
				ProgramScreen.open(player, Match.room(player).golems().getFirst());
				press(player, "new");
				press(player, "add:take");
				press(player, "point:0:1");
				return null;
			});
			session.waitTicks(25);
			for (int tick = 0; tick < 100; tick += 5) {
				check(line(context).startsWith("Right-click"), "while pointing, the line reads \"" + line(context) + "\"");
				session.waitTicks(5);
			}
			ask(session, server -> {
				ServerPlayer player = session.player();
				BlockPos floor = player.blockPosition().below();
				UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
				press(player, "close");
				return null;
			});
			session.waitTicks(400);
			check(tells(context, session, job), "the job is gone: the line reads \"" + line(context) + "\" and the board \"" + board(session) + "\"");
			check(!line(context).startsWith("Right-click"), "the line still says to point, with the pointing done");
		});
		System.out.println("[copper-golem-workers test] PASSED LinesStayUp");
	}

	private static void press(ServerPlayer player, String button) {
		PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(PandoricalApi.screensImpl().openScreenId(player.getUUID()), button, "click", Map.of()));
	}

	private static boolean tells(ClientGameTestContext context, Smoke.Session session, String job) {
		return board(session).startsWith(job) || line(context).startsWith(job);
	}

	/** What the player was last sent to do on the corner board; empty before PvP Dimensions 1.20.4, which kept no such line. */
	private static String board(Smoke.Session session) {
		return ask(session, server -> {
			try {
				var sent = GameHud.class.getDeclaredField("sent");
				sent.setAccessible(true);
				for (Object board : ((Map<?, ?>) sent.get(null)).values()) {
					if (((Map<?, ?>) board).get("hint") instanceof Map<?, ?> hint) return String.valueOf(hint.get(ComponentType.PROP_TEXT));
				}
				return "";
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	/** What can be read above the hotbar; empty once it has faded, though the game keeps the words. */
	private static String line(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			try {
				var left = mc.gui.hud.getClass().getDeclaredField("overlayMessageTime");
				left.setAccessible(true);
				if (left.getInt(mc.gui.hud) <= 0) return "";
				var said = mc.gui.hud.getClass().getDeclaredField("overlayMessageString");
				said.setAccessible(true);
				return said.get(mc.gui.hud) instanceof Component line ? line.getString() : "";
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}
}
