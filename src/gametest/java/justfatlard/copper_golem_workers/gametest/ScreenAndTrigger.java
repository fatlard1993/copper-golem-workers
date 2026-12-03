package justfatlard.copper_golem_workers.gametest;

import java.util.Map;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Its owner writes a program on the screen, as the client's buttons and boxes would: a take and a put
 * from the blocks view's verbs, their places typed into fields, and a {@code when powered} line on a
 * lever, which goes first however late it was added. A line typed wrong cannot be saved. Saved, the
 * golem waits: nothing moves until the lever goes on, then one run moves one stack, and the second
 * stack stays put until the next pulse.
 */
public final class ScreenAndTrigger implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(0, 0, 40), 5, 3);
				BlockPos from = center.offset(-2, 0, -2);
				BlockPos into = center.offset(2, 0, -2);
				BlockPos lever = center.offset(0, 0, 3);
				Kit.chest(level, from, new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64));
				Kit.chest(level, into);
				level.setBlockAndUpdate(lever.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState());
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, player.getUUID());
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				ProgramScreen.open(player, golem);
				return new Object[] {golem, from, into, lever};
			});
			CopperGolem golem = (CopperGolem) setup[0];
			BlockPos from = (BlockPos) setup[1];
			BlockPos into = (BlockPos) setup[2];
			BlockPos lever = (BlockPos) setup[3];

			press(session, "add:take", Map.of());
			press(session, "f:0:1", Map.of("text", where(from)));
			press(session, "add:put", Map.of());
			press(session, "f:1:1", Map.of("text", where(into)));
			press(session, "add:when", Map.of());
			press(session, "f:0:0", Map.of("text", where(lever)));
			press(session, "add:wait", Map.of());
			press(session, "f:3:0", Map.of("text", "forever"));
			press(session, "save", Map.of());
			check(Kit.ask(session, server -> Programs.of(golem)) == null, "a program with a bad line was saved");
			session.waitTicks(10);
			shoot(context, "copper-golem-workers-program-blocks");

			press(session, "view:text", Map.of());
			press(session, "remove:3", Map.of());
			session.waitTicks(10);
			shoot(context, "copper-golem-workers-program-text");
			press(session, "save", Map.of());
			String saved = Kit.ask(session, server -> Programs.of(golem) == null ? "" : Programs.of(golem).text());
			String expected = "when powered " + where(lever) + "\n"
				+ "take any from " + where(from) + "\n"
				+ "put any into " + where(into) + "\n";
			check(saved.equals(expected), "the screen saved\n" + saved + "not\n" + expected);
			press(session, "close", Map.of());

			session.waitTicks(200);
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), into), Items.COBBLESTONE)) == 0,
				"the golem ran before its lever was pulled");
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				((LeverBlock) Blocks.LEVER).pull(level.getBlockState(lever), level, lever, null);
				return null;
			});
			int ran = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), into), Items.COBBLESTONE) == 64));
			check(ran > 0, "pulling the lever did not run the program. Last run stopped at " + Kit.ask(session, server -> Programs.lastFailure(golem)));
			session.waitTicks(300);
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), into), Items.COBBLESTONE)) == 64,
				"one pulse ran the program more than once");
			Kit.said("written on the screen; the lever set it off, once, " + ran + " ticks to the put");
		});
		Kit.passed("ScreenAndTrigger");
	}

	/** Sends what the client sends when a button is pressed or a box typed in. */
	private static void press(Smoke.Session session, String component, Map<String, String> data) {
		Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			check(screen != null, "the program screen is not open for " + component);
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", data));
			return null;
		});
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static void shoot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1280, 720).disableCounterPrefix());
	}
}
