package justfatlard.copper_golem_workers.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import justfatlard.copper_golem_workers.Possession;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A player who left in the middle of a recording comes back with their things kept on them, to be
 * given back with a move to where they stood. Held at the gate (spawn-lock's password pen, here a
 * stand-in that says the same to Pandorical), they are not moved and keep the stash; let in, they are
 * moved and given their things.
 */
public final class PossessionWaitsAtGate implements FabricClientGameTest {

	/** Who the stand-in gate holds, or null for nobody. Registered once: Pandorical keeps every test. */
	private static volatile UUID held;
	private static boolean registered;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Vec3[] places = Kit.ask(session, server -> {
				if (!registered) {
					PandoricalApi.heldWhile(player -> player.getUUID().equals(held));
					registered = true;
				}
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(40, 0, 40), 8, 3);
				Vec3 pen = Vec3.atBottomCenterOf(center.offset(-6, 0, 0));
				Vec3 stood = Vec3.atBottomCenterOf(center.offset(6, 0, 0));
				player.teleportTo(pen.x, pen.y, pen.z);
				player.getInventory().clearContent();

				List<ItemStack> items = new ArrayList<>();
				for (int slot = 0; slot < 4; slot++) items.add(ItemStack.EMPTY);
				items.set(3, new ItemStack(Items.DIAMOND, 5));
				player.setAttached(Possession.STASH, new Possession.Stash(UUID.randomUUID(), level.dimension(), stood, items, 0, java.util.Optional.empty()));

				held = player.getUUID();
				Possession.arrived(player);
				return new Vec3[] {pen, stood};
			});
			Vec3 pen = places[0];
			Vec3 stood = places[1];

			session.waitTicks(40);
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				check(player.position().distanceTo(pen) < 1.0, "a player held at the gate was moved out of it, to " + player.position());
				check(player.hasAttached(Possession.STASH), "a player held at the gate was given their stash");
				check(!player.getInventory().getItem(3).is(Items.DIAMOND), "a player held at the gate was given their things");
				held = null;
				return null;
			});

			session.waitTicks(40);
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				check(player.position().distanceTo(stood) < 1.0, "let in, the player was not put back where they stood, but at " + player.position());
				check(!player.hasAttached(Possession.STASH), "let in, the player's stash was kept");
				check(player.getInventory().getItem(3).is(Items.DIAMOND) && player.getInventory().getItem(3).getCount() == 5,
					"let in, the player did not get their things back");
				player.getInventory().clearContent();
				return null;
			});
			Kit.said("a stash waits while the player is held at the gate, and comes back once they are let in");
		});
		held = null;
		Kit.passed("PossessionWaitsAtGate");
	}
}
