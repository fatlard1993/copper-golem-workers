package justfatlard.copper_golem_workers.gametest;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Lets Cook's ice box in a sorting golem's room. An empty ice slot is filled from the chest the ice is in,
 * with a golem's worth and not the chest's; bread goes to the box past a chest that holds bread; rotten
 * flesh goes to its chest; and a box run down is filled again.
 */
public final class KeepsIceBoxes implements FabricClientGameTest {
	private static final int GIVE_UP = 4000;
	private static final int ICE_SLOT = 9;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!FabricLoader.getInstance().isModLoaded("lets-cook-justfatlard")) {
			Kit.said("SKIPPED KeepsIceBoxes: Lets Cook is not here");
			return;
		}
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, 40), 6, 3);
				BlockPos box = center.offset(4, 0, -2), ice = center.offset(4, 0, 2), bread = center.offset(0, 0, 2), flesh = center.offset(0, 0, -2);
				BlockPos source = center.offset(-4, 0, 0);
				level.setBlockAndUpdate(box, BuiltInRegistries.BLOCK.getValue(Identifier.parse("lets-cook-justfatlard:ice_box")).defaultBlockState());
				Kit.chest(level, ice, new ItemStack(Items.ICE, 64));
				Kit.chest(level, bread, new ItemStack(Items.BREAD));
				Kit.chest(level, flesh, new ItemStack(Items.ROTTEN_FLESH));
				Kit.copperChest(level, source, new ItemStack(Items.BREAD, 12), new ItemStack(Items.ROTTEN_FLESH, 5));
				Kit.golem(level, center);
				return new BlockPos[] {box, ice, bread, flesh, source};
			});

			int iced = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server -> ice(server.overworld(), at[0]) == 16));
			check(iced > 0, "the ice box was never iced: " + Kit.ask(session, server -> ice(server.overworld(), at[0])));
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), at[1]), Items.ICE)) == 48,
				"the golem took more ice than the box was short of");
			int sorted = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server -> {
				Container source = Kit.containerAt(server.overworld(), at[4]);
				return Kit.count(source, Items.BREAD) + Kit.count(source, Items.ROTTEN_FLESH) == 0
					&& Kit.count(Kit.containerAt(server.overworld(), at[3]), Items.ROTTEN_FLESH) == 6;
			}));
			check(sorted > 0, "the copper chest was not sorted, or the rotten flesh went astray");
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), at[0]), Items.BREAD)) == 12,
				"the bread is not in the ice box");

			Kit.ask(session, server -> {
				Kit.containerAt(server.overworld(), at[0]).setItem(ICE_SLOT, new ItemStack(Items.ICE, 3));
				return null;
			});
			int again = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server -> ice(server.overworld(), at[0]) == 16));
			check(again > 0, "a box low on ice was not filled up");
			Kit.said("ice in " + iced + " ticks, food sorted in " + sorted + ", ice again in " + again);
		});
		Kit.passed("KeepsIceBoxes");
	}

	/** Never short of one it has just melted: the box has food in it by then. */
	private static int ice(ServerLevel level, BlockPos box) {
		return Kit.containerAt(level, box).getItem(ICE_SLOT).getCount();
	}
}
