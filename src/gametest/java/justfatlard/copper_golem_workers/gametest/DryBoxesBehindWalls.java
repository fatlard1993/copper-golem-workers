package justfatlard.copper_golem_workers.gametest;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * Six dry ice boxes: four beyond the walls and nearer, two at the far end of the yard. The golem still ices
 * the two, and every ice there was is somewhere.
 */
public final class DryBoxesBehindWalls implements FabricClientGameTest {
	private static final int GIVE_UP = 3000;

	private record Yard(List<BlockPos> walledOff, List<BlockPos> open, BlockPos ice, BlockPos copper, CopperGolem golem) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		if (!FabricLoader.getInstance().isModLoaded("lets-cook-justfatlard")) {
			Kit.said("SKIPPED DryBoxesBehindWalls: Lets Cook is not here");
			return;
		}
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Yard yard = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, -40), 12, 3);
				List<BlockPos> walledOff = List.of(center.offset(-1, 0, -7), center.offset(1, 0, -7), center.offset(-1, 0, 7), center.offset(1, 0, 7));
				List<BlockPos> open = List.of(center.offset(11, 0, -2), center.offset(11, 0, 2));
				for (List<BlockPos> boxes : List.of(walledOff, open)) for (BlockPos box : boxes) {
					level.setBlockAndUpdate(box, BuiltInRegistries.BLOCK.getValue(Identifier.parse("lets-cook-justfatlard:ice_box")).defaultBlockState());
				}
				Kit.chest(level, center.offset(1, 0, 2), new ItemStack(Items.ICE, 64), new ItemStack(Items.ICE, 64));
				// Somewhere to put ice back, should it think there is nowhere for it.
				Kit.copperChest(level, center.offset(-1, 0, 2));
				return new Yard(walledOff, open, center.offset(1, 0, 2), center.offset(-1, 0, 2), Kit.golem(level, center));
			});

			int iced = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server -> yard.open.stream().allMatch(box -> ice(server.overworld(), box) == 16)));
			String where = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				return "%s in the boxes it can get to, %s in those it cannot, %d in the chest, %d in the copper chest, %d in its hand, %d on the floor".formatted(
					yard.open.stream().map(box -> ice(level, box)).toList(), yard.walledOff.stream().map(box -> ice(level, box)).toList(),
					ice(level, yard.ice), ice(level, yard.copper), held(yard.golem), lying(level, yard.golem));
			});
			check(iced > 0, "the boxes it can get to were never iced: " + where);
			int left = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				return IntStream.of(ice(level, yard.open.toArray(BlockPos[]::new)), ice(level, yard.walledOff.toArray(BlockPos[]::new)),
					ice(level, yard.ice, yard.copper), held(yard.golem), lying(level, yard.golem)).sum();
			});
			check(left == 128, "of 128 ice there is " + left + ": " + where);
			Kit.said("two ice boxes iced past four behind walls in " + iced + " ticks");
		});
		Kit.passed("DryBoxesBehindWalls");
	}

	private static int ice(ServerLevel level, BlockPos... containers) {
		return Arrays.stream(containers).mapToInt(at -> Kit.count(Kit.containerAt(level, at), Items.ICE)).sum();
	}

	private static int held(CopperGolem golem) {
		return golem.getMainHandItem().is(Items.ICE) ? golem.getMainHandItem().getCount() : 0;
	}

	private static int lying(ServerLevel level, CopperGolem golem) {
		return level.getEntitiesOfClass(ItemEntity.class, new AABB(golem.blockPosition()).inflate(32), item -> item.getItem().is(Items.ICE)).stream()
			.mapToInt(item -> item.getItem().getCount()).sum();
	}
}
