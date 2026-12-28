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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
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
				golem.setNoAi(true);
				golem.setOnGround(true);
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
				check(own.size() == 1 && own.getFirst().text().contains("take any from nearest chest")
					&& own.getFirst().text().contains("put any into nearest chest"), "the only chest, pointed at, is not written as the nearest: " + own);
				return null;
			});
			press(session, "chosen", Map.of());

			// What nearest would find, what it would miss, and each way to write a block that has several.
			BlockPos center = chest.offset(-3, 0, 2);
			BlockPos far = center.offset(5, 0, 3);
			BlockPos log = center.offset(-3, 0, -2);
			BlockPos wheat = center.offset(-1, 0, -2);
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				Kit.chest(level, far);
				level.setBlockAndUpdate(log, Blocks.OAK_LOG.defaultBlockState());
				level.setBlockAndUpdate(wheat.below(), Blocks.FARMLAND.defaultBlockState());
				level.setBlockAndUpdate(wheat, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
				return null;
			});
			point(session, "point:1:1", far, Direction.UP);
			reads(session, 1, "put any into " + where(far), "a chest that is not the nearest");
			press(session, "as:0", Map.of());
			reads(session, 1, "put any into nearest chest", "choosing nearest for it all the same");
			press(session, "chosen", Map.of());

			press(session, "add:break", Map.of());
			point(session, "point:2:0", log, Direction.UP);
			reads(session, 2, "break nearest oak_log", "a log");
			press(session, "as:1", Map.of());
			reads(session, 2, "break nearest #logs", "any log");
			press(session, "as:2", Map.of());
			reads(session, 2, "break " + where(log), "that log only");
			point(session, "point:2:0", wheat, Direction.UP);
			reads(session, 2, "break nearest grown wheat", "ripe wheat");
			press(session, "chosen", Map.of());

			press(session, "add:place", Map.of());
			point(session, "point:3:0", center.below(), Direction.UP);
			reads(session, 3, "place " + where(center), "the floor for a place");
			press(session, "close", Map.of());
			Kit.said("pointed at a chest for a put; the screen came back with the take still there");
		});
		Kit.passed("PointingAt");
	}

	private static void point(Smoke.Session session, String button, BlockPos at, Direction face) {
		press(session, button, Map.of());
		Kit.ask(session, server -> UseBlockCallback.EVENT.invoker().interact(session.player(), session.player().level(), InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(at), face, at, false)));
	}

	/** The line as the text view would show it. */
	private static void reads(Smoke.Session session, int line, String text, String what) {
		String is = Kit.ask(session, server -> ProgramScreen.lines(session.player()).get(line));
		check(is.equals(text), "pointing at " + what + " wrote \"" + is + "\", not \"" + text + "\"");
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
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
