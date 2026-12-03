package justfatlard.copper_golem_workers.gametest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import justfatlard.copper_golem_workers.Ledger;

import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Sixteen chests, each holding one kind of thing, and a stack of flint whose chest is the farthest
 * of them. Vanilla's golem tries the ten nearest and starts again, forever. This one finds it, moves
 * the whole stack in one trip, and takes the next stack of flint straight there from memory,
 * opening no other chest on the way.
 */
public final class SortsFarAndRemembers implements FabricClientGameTest {

	private static final List<Item> KINDS = List.of(
		Items.STONE, Items.DIRT, Items.SAND, Items.GRAVEL, Items.OAK_LOG, Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT,
		Items.REDSTONE, Items.LAPIS_LAZULI, Items.DIAMOND, Items.EMERALD, Items.BONE, Items.STRING, Items.FEATHER);
	private static final int GIVE_UP = 4000;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			// With stackz a chest slot holds far more than 64: a whole stack is then more than 64.
			int stack = FabricLoader.getInstance().isModLoaded("stackz") ? 200 : 64;
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition(), 8, 4);
				int next = 0;
				BlockPos flintChest = null;
				for (int dz : new int[] {-3, 3}) {
					for (int dx = -7; dx <= 7; dx += 2) {
						BlockPos pos = center.offset(dx, 0, dz);
						if (dx == 7 && dz == 3) {
							Kit.chest(level, pos, new ItemStack(Items.FLINT));
							flintChest = pos;
						} else {
							Kit.chest(level, pos, new ItemStack(KINDS.get(next++)));
						}
					}
				}
				BlockPos source = center.offset(-7, 0, 0);
				Kit.copperChest(level, source, new ItemStack(Items.FLINT, stack));
				Kit.golem(level, center.offset(-6, 0, 0));
				return new BlockPos[] {flintChest, source};
			});
			BlockPos flintChest = at[0];
			BlockPos source = at[1];

			int first = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), flintChest), Items.FLINT) == stack + 1));
			check(first > 0, "the flint did not reach the farthest chest, past ten others, in " + GIVE_UP + " ticks");
			Kit.said("the first stack of flint reached the 16th chest in " + first + " ticks");
			long firstDone = Kit.ask(session, server -> server.overworld().getGameTime());
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), source), Items.FLINT) == 0),
				"flint is left in the copper chest: the stack did not move whole");

			Kit.ask(session, server -> {
				Kit.containerAt(server.overworld(), source).setItem(0, new ItemStack(Items.FLINT, stack));
				return null;
			});
			int second = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), flintChest), Items.FLINT) == 2 * stack + 1));
			check(second > 0, "the second stack of flint did not arrive");
			Kit.said("the second stack, from memory, in " + second + " ticks");
			// From memory it opens the copper chest and the flint chest, and no chest besides.
			Set<BlockPos> opened = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				CopperGolem golem = level.getEntitiesOfClass(CopperGolem.class, new AABB(flintChest).inflate(20)).getFirst();
				Set<BlockPos> since = new HashSet<>();
				golem.getAttached(Ledger.LEDGER).entries().forEach((pos, seen) -> {
					if (seen.at() > firstDone) since.add(pos.pos());
				});
				return since;
			});
			check(opened.equals(Set.of(source, flintChest)), "for the second stack the golem opened " + opened
				+ ", not only the copper chest and the flint chest: it did not remember");

			check(Kit.ask(session, server -> server.overworld().getEntitiesOfClass(CopperGolem.class,
				new AABB(flintChest).inflate(20)).stream().allMatch(g -> g.getMainHandItem().isEmpty())),
				"the golem is still holding something");
		});
		Kit.passed("SortsFarAndRemembers");
	}
}
