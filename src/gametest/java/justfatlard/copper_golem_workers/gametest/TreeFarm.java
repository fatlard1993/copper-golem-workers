package justfatlard.copper_golem_workers.gametest;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A small tree farm as a player would write it: break the logs into a chest while there are any, pick up
 * the saplings lying about, and plant one on top of the grass with {@code place on}, in place of the tuft
 * growing there.
 */
public final class TreeFarm implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(40, 0, 40), 6, 4);
				BlockPos trunk = center.offset(3, 0, 0);
				BlockPos chest = center.offset(-3, 0, -3);
				BlockPos grass = center.offset(-3, -1, 2);
				BlockPos fallen = center.offset(0, 0, 3);
				level.setBlockAndUpdate(trunk, Blocks.OAK_LOG.defaultBlockState());
				level.setBlockAndUpdate(trunk.above(), Blocks.OAK_LOG.defaultBlockState());
				level.setBlockAndUpdate(grass, Blocks.GRASS_BLOCK.defaultBlockState());
				// Grass as it grows, with a tuft on it: room for a sapling all the same.
				level.setBlockAndUpdate(grass.above(), Blocks.SHORT_GRASS.defaultBlockState());
				Kit.chest(level, chest);
				for (int i = 0; i < 4; i++) {
					ItemEntity sapling = new ItemEntity(level, fallen.getX() + 0.2 * i + 0.2, fallen.getY(), fallen.getZ() + 0.5,
						new ItemStack(Items.OAK_SAPLING), 0, 0, 0);
					sapling.setNoPickUpDelay();
					sapling.setUnlimitedLifetime();
					level.addFreshEntity(sapling);
				}
				// One on show, never to be picked up: pick up leaves it where it is.
				ItemEntity shown = new ItemEntity(level, fallen.getX() + 0.5, fallen.getY(), fallen.getZ() + 0.9, new ItemStack(Items.BIRCH_SAPLING), 0, 0, 0);
				shown.setNeverPickUp();
				shown.setUnlimitedLifetime();
				level.addFreshEntity(shown);
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(String.join("\n",
					"repeat 4",
					"  if nearest oak_log is oak_log",
					"    break nearest oak_log",
					"    put any into " + where(chest),
					"  end",
					"end",
					"pick up #saplings near " + where(fallen),
					"if holding #saplings",
					"  place on nearest grass_block",
					"end",
					"wait 1200"));
				check(parsed.ok(), "the test program does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				return new BlockPos[] {trunk, chest, grass, fallen};
			});

			int done = Kit.waitFor(session, 3000, () -> Kit.ask(session, server ->
				server.overworld().getBlockState(at[2].above()).is(Blocks.OAK_SAPLING)));
			check(done > 0, "no sapling was planted on the grass");
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				check(level.getBlockState(at[0]).isAir() && level.getBlockState(at[0].above()).isAir(), "the trunk was not cut down");
				int logs = Kit.count(Kit.containerAt(level, at[1]), Items.OAK_LOG);
				check(logs == 2, "the chest holds " + logs + " logs, not the trunk's 2");
				check(!level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(at[3]).inflate(3), item -> item.getItem().is(Items.BIRCH_SAPLING)).isEmpty(),
					"the sapling never to be picked up was picked up");
				return null;
			});
			Kit.said("cut a two-log trunk into a chest, picked up saplings and planted one on grass in " + done + " ticks");
		});
		Kit.passed("TreeFarm");
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
