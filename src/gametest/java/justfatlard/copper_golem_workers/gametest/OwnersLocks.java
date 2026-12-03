package justfatlard.copper_golem_workers.gametest;

import justfatlard.chest_utils.block.ChestLocks;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Two yards alike: a copper chest of cobblestone, a chest of cobblestone the player has locked with
 * Chest Utils, and an empty chest. The player's own golem files the cobblestone into the locked chest,
 * which its owner may open. A golem nobody owns may not, and starts the empty chest instead.
 */
public final class OwnersLocks implements FabricClientGameTest {

	private static final int GIVE_UP = 2400;

	@Override
	public void runTest(ClientGameTestContext context) {
		check(FabricLoader.getInstance().isModLoaded("chest-utils"),
			"chest-utils is not on the test runtime: build it (mc-build chest-utils) so locks are tested");
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[][] yards = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos[][] out = new BlockPos[2][];
				for (int i = 0; i < 2; i++) {
					BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, -40 - 20 * i), 6, 3);
					BlockPos locked = center.offset(4, 0, -2);
					BlockPos empty = center.offset(4, 0, 2);
					Kit.chest(level, locked, new ItemStack(Items.COBBLESTONE));
					Kit.chest(level, empty);
					ChestLocks.get(level).lock(session.player(), level.getBlockState(locked), locked);
					Kit.copperChest(level, center.offset(-4, 0, 0), new ItemStack(Items.COBBLESTONE, 16));
					CopperGolem golem = Kit.golem(level, center);
					if (i == 0) golem.setAttached(Owners.OWNER, session.player().getUUID());
					out[i] = new BlockPos[] {locked, empty};
				}
				return out;
			});

			int owned = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), yards[0][0]), Items.COBBLESTONE) == 17));
			check(owned > 0, "the owner's golem did not file into its owner's locked chest");
			int nobodys = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), yards[1][1]), Items.COBBLESTONE) == 16));
			check(nobodys > 0, "the unowned golem did not start the empty chest");
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), yards[1][0]), Items.COBBLESTONE) == 1),
				"the unowned golem put cobblestone in a locked chest");
			Kit.said("owned golem used its owner's lock; the unowned one kept out");
		});
		Kit.passed("OwnersLocks");
	}
}
