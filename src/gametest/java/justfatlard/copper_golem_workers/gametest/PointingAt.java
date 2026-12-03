package justfatlard.copper_golem_workers.gametest;

import java.util.List;
import java.util.Map;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Pointing at a block for a step: the place box's button closes the screen, the next block clicked goes
 * into the box, and the screen opens again on the program, its unsaved edits still there.
 */
public final class PointingAt implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos chest = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(40, 0, -40), 5, 3);
				BlockPos into = center.offset(3, 0, -2);
				Kit.chest(level, into);
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, player.getUUID());
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				ProgramScreen.open(player, golem);
				return into;
			});

			press(session, "new", Map.of());
			press(session, "add:take", Map.of());
			press(session, "add:put", Map.of());
			press(session, "point:1:1", Map.of());
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				check(PandoricalApi.screensImpl().openScreenId(player.getUUID()) == null, "the screen stayed open to point from");
				UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
				check(PandoricalApi.screensImpl().openScreenId(player.getUUID()) != null, "the screen did not open again after pointing");
				return null;
			});
			press(session, "save", Map.of());
			Kit.ask(session, server -> {
				List<Library.Saved> own = Library.own(session.player());
				String where = chest.getX() + " " + chest.getY() + " " + chest.getZ();
				check(own.size() == 1 && own.getFirst().text().contains("take any from nearest chest")
					&& own.getFirst().text().contains("put any into " + where), "the pointed block is not where the put works: " + own);
				return null;
			});
			press(session, "close", Map.of());
			Kit.said("pointed at a chest for a put; the screen came back with the take still there");
		});
		Kit.passed("PointingAt");
	}

	private static void press(Smoke.Session session, String component, Map<String, String> data) {
		Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			check(screen != null, "the program screen is not open for " + component);
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", data));
			return null;
		});
	}
}
