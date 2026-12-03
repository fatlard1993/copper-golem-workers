package justfatlard.copper_golem_workers.gametest;

import java.util.Map;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Possession;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Its owner sneak-uses a golem and becomes it: small, holding only what the golem held. Using one
 * chest takes its whole stack; using another puts it. Holding sneak ends it: the player is back
 * where they stood with every item they had, the golem holds what they held, and its program is the
 * two steps, by position. The program then runs and moves the next stack the same way.
 */
public final class PossessionRecords implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(-40, 0, 0), 5, 3);
				BlockPos from = center.offset(-1, 0, -2);
				BlockPos into = center.offset(1, 0, -2);
				Kit.chest(level, from, new ItemStack(Items.BRICK, 20));
				Kit.chest(level, into);
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, player.getUUID());

				// Beside it, where a right-click reaches: the screen refuses a golem across the yard.
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
				Vec3 stood = player.position();
				// A plain empty hand is vanilla's; sneaking opens the programs, and Record there becomes the golem.
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				UseEntityCallback.EVENT.invoker().interact(player, level, InteractionHand.MAIN_HAND, golem, null);
				check(PandoricalApi.screensImpl().openScreenId(player.getUUID()) == null, "a plain empty-hand use opened the screen");
				player.setShiftKeyDown(true);
				UseEntityCallback.EVENT.invoker().interact(player, level, InteractionHand.MAIN_HAND, golem, null);
				player.setShiftKeyDown(false);
				String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
				check(screen != null, "sneak-using its own golem did not open its programs");
				check(!Possession.isPossessing(player), "sneak-using its own golem became it without Record");
				PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, "record", "click", Map.of()));
				check(Possession.isPossessing(player), "Record did not make the player the golem");
				check(PandoricalApi.screensImpl().openScreenId(player.getUUID()) == null, "the screen stayed open over the recording");
				check(player.getAttributeValue(Attributes.SCALE) < 0.7, "the player is not the golem's size");
				check(player.getInventory().getItem(3).isEmpty(), "the player's own things were not set aside");

				use(player, level, from);
				check(player.getMainHandItem().is(Items.BRICK) && player.getMainHandItem().getCount() == 20, "the chest did not give its whole stack");
				use(player, level, into);
				check(player.getMainHandItem().isEmpty(), "the other chest did not take what was held");
				return new Object[] {golem, stood, from, into};
			});
			CopperGolem golem = (CopperGolem) setup[0];
			Vec3 stood = (Vec3) setup[1];
			BlockPos from = (BlockPos) setup[2];
			BlockPos into = (BlockPos) setup[3];

			// Holding sneak finishes.
			Kit.ask(session, server -> {
				session.player().setShiftKeyDown(true);
				return null;
			});
			session.waitTicks(40);
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				player.setShiftKeyDown(false);
				check(!Possession.isPossessing(player), "holding sneak did not end it");
				check(player.position().distanceTo(stood) < 0.5, "the player was not put back where they stood");
				check(player.getInventory().getItem(3).is(Items.DIAMOND) && player.getInventory().getItem(3).getCount() == 5,
					"the player's own things did not come back");
				check(player.getAttributeValue(Attributes.SCALE) > 0.99, "the player is still small");
				String text = Programs.of(golem) == null ? "" : Programs.of(golem).text();
				String expected = "take brick from " + from.getX() + " " + from.getY() + " " + from.getZ() + "\n"
					+ "put brick into " + into.getX() + " " + into.getY() + " " + into.getZ() + "\n";
				check(text.equals(expected), "the recorded program is\n" + text + "not\n" + expected);
				check(PandoricalApi.screensImpl().openScreenId(player.getUUID()) != null, "the screen did not open again on what was recorded");
				Kit.containerAt(server.overworld(), from).setItem(0, new ItemStack(Items.BRICK, 7));
				return null;
			});

			int ran = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), into), Items.BRICK) == 27));
			check(ran > 0, "the recorded program did not move the next stack");

			// The screen that opened again chose what was recorded: its Delete, pressed twice, takes that one
			// from the golem, which goes back to sorting.
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				for (int press = 0; press < 2; press++) {
					String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
					check(screen != null, "the screen opened after recording is gone");
					PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, "delete", "click", Map.of()));
				}
				check(Programs.of(golem) == null, "the screen that opened after recording was not on the recorded program");
				return null;
			});
			Kit.said("recorded by possession, and replayed in " + ran + " ticks");
		});
		Kit.passed("PossessionRecords");
	}

	private static void use(ServerPlayer player, ServerLevel level, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		UseBlockCallback.EVENT.invoker().interact(player, level, InteractionHand.MAIN_HAND, hit);
	}
}
