package justfatlard.copper_golem_workers.gametest;

import java.util.List;
import java.util.Map;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.OpenScreenS2C;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.golem.CopperGolem;

/** The program screen is never taller than the player's window, with its steps, its text or who to share with showing. */
public final class ProgramScreenFits implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			CopperGolem golem = Kit.ask(session, server -> {
				BlockPos center = Kit.yard(server.overworld(), session.player().blockPosition().offset(40, 0, -40), 5, 3);
				CopperGolem made = Kit.golem(server.overworld(), center);
				made.setAttached(Owners.OWNER, session.player().getUUID());
				session.player().teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				return made;
			});
			session.waitTicks(20);
			Kit.ask(session, server -> {
				ProgramScreen.open(session.player(), golem);
				return null;
			});
			for (String shown : List.of("new", "view:text", "view:blocks", "share")) {
				Kit.ask(session, server -> {
					String screen = PandoricalApi.screensImpl().openScreenId(session.player().getUUID());
					PandoricalApi.screensImpl().handleAction(session.player(), new ScreenActionC2S(screen, shown, "click", Map.of()));
					return null;
				});
				session.waitTicks(5);
				int[] tall = context.computeOnClient(mc -> {
					try {
						var definition = mc.gui.screen().getClass().getDeclaredField("screenDef");
						definition.setAccessible(true);
						return new int[] {((OpenScreenS2C) definition.get(mc.gui.screen())).height(), mc.gui.screen().height};
					} catch (ReflectiveOperationException | NullPointerException e) {
						throw new AssertionError("the program screen is not open after " + shown, e);
					}
				});
				if (tall[0] > tall[1]) throw new AssertionError("after " + shown + " the program screen is " + tall[0] + " tall, in a window of " + tall[1]);
			}
		});
		Kit.passed("ProgramScreenFits");
	}
}
