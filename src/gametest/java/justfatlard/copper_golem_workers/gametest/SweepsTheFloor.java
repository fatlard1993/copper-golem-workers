package justfatlard.copper_golem_workers.gametest;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

import java.util.List;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * Things on the floor of a sorting golem's room: cobblestone goes to its chest, a disc with no chest to the
 * copper chest, and what was just dropped, or was put there never to be picked up, stays where it is.
 * With no copper chest in reach a golem sweeps nothing.
 */
public final class SweepsTheFloor implements FabricClientGameTest {
	private static final int GIVE_UP = 3000;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, 40), 6, 3);
				Kit.chest(level, center.offset(4, 0, 2), new ItemStack(Items.COBBLESTONE));
				Kit.copperChest(level, center.offset(-4, 0, 0));
				lay(level, center.offset(2, 0, -2), new ItemStack(Items.COBBLESTONE, 40));
				lay(level, center.offset(-2, 0, 2), new ItemStack(Items.MUSIC_DISC_CAT));
				lay(level, center.offset(0, 0, -2), new ItemStack(Items.DIAMOND)).setNeverPickUp();
				Kit.golem(level, center);
				return new BlockPos[] {center.offset(4, 0, 2), center.offset(-4, 0, 0), center};
			});
			session.waitTicks(180);
			check(lying(session, at[2], Items.COBBLESTONE) == 40 && lying(session, at[2], Items.MUSIC_DISC_CAT) == 1, "things just dropped were taken before anybody could want them back");
			int took = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), at[0]), Items.COBBLESTONE) == 41
					&& Kit.count(Kit.containerAt(server.overworld(), at[1]), Items.MUSIC_DISC_CAT) == 1));
			check(took > 0, "the floor was not swept: " + lying(session, at[2], Items.COBBLESTONE) + " cobblestone and "
				+ lying(session, at[2], Items.MUSIC_DISC_CAT) + " disc still lie there");
			check(lying(session, at[2], Items.DIAMOND) == 1, "a thing put there never to be picked up was");
			Kit.said("the floor was swept in " + took + " ticks");

			Kit.ask(session, server -> {
				server.overworld().removeBlock(at[1], false);
				server.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(at[2]).inflate(9)).forEach(ItemEntity::discard);
				lay(server.overworld(), at[2].offset(2, 0, -2), new ItemStack(Items.COBBLESTONE, 3));
				return null;
			});
			session.waitTicks(700);
			check(lying(session, at[2], Items.COBBLESTONE) == 3, "a golem with no copper chest swept the floor");
		});
		Kit.passed("SweepsTheFloor");
	}

	private static ItemEntity lay(ServerLevel level, BlockPos at, ItemStack stack) {
		ItemEntity item = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, stack, 0, 0, 0);
		item.setDefaultPickUpDelay();
		level.addFreshEntity(item);
		return item;
	}

	private static int lying(Smoke.Session session, BlockPos center, Item item) {
		return Kit.ask(session, server -> {
			List<ItemEntity> there = server.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(9), one -> one.getItem().is(item));
			return there.stream().mapToInt(one -> one.getItem().getCount()).sum();
		});
	}
}
