package justfatlard.copper_golem_workers.gametest;

import java.util.Map;
import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.golem.CopperGolem;

/** Several steps typed into one line, a letter at a time, are those steps and no more once saved, and a button on another line still means that line. */
public final class TypedSemicolons implements FabricClientGameTest {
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
			press(session, "new", Map.of());
			press(session, "view:text", Map.of());
			press(session, "add:line", Map.of());
			press(session, "line:0", Map.of("text", "wait 7"));
			press(session, "add:line", Map.of());
			press(session, "line:1", Map.of("text", "wait 9"));
			type(session, "line:0", "wait 5; wait 6");
			press(session, "remove:1", Map.of());
			type(session, "line:1", "take any from nearest chest; wait 8; put any into nearest barrel");
			press(session, "save", Map.of());
			String saved = Kit.ask(session, server -> Library.own(session.player()).stream().map(Library.Saved::text).reduce("", String::concat).strip());
			String meant = "wait 5\ntake any from nearest chest\nwait 8\nput any into nearest barrel";
			if (!saved.equals(meant)) throw new AssertionError("typed as one line, the program saved is " + saved.replace('\n', '/'));
		});
		Kit.passed("TypedSemicolons");
	}

	/** As a keyboard does it: the box's whole text, again for each letter. */
	private static void type(Smoke.Session session, String box, String text) {
		for (int typed = 1; typed <= text.length(); typed++) {
			String now = text.substring(0, typed);
			act(session, box, Map.of("text", now));
		}
		session.waitTicks(4);
	}

	private static void press(Smoke.Session session, String component, Map<String, String> data) {
		act(session, component, data);
		session.waitTicks(4);
	}

	private static void act(Smoke.Session session, String component, Map<String, String> data) {
		Kit.ask(session, server -> {
			String screen = PandoricalApi.screensImpl().openScreenId(session.player().getUUID());
			PandoricalApi.screensImpl().handleAction(session.player(), new ScreenActionC2S(screen, component, "click", data));
			return null;
		});
	}
}
