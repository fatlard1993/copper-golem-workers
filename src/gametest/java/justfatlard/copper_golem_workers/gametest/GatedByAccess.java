package justfatlard.copper_golem_workers.gametest;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Nearest is the nearest a golem can get to: a barrel in a pen with its gate shut is passed over for one
 * farther off in the open, and opening the gate makes it the nearest again. The lever that sets the program
 * off stands in the pen too: a trigger is watched, not walked to, so the shut gate does not hide it.
 */
public final class GatedByAccess implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, 40), 7, 4);
				BlockPos penned = center.offset(3, 0, 0);
				BlockPos open = center.offset(-6, 0, 0);
				// Away from the pen: a chest beside a fence is a step up, and from its top a golem goes over the fence,
				// as any mob climbs out of a pen with a block beside it.
				BlockPos chest = center.offset(-3, 0, -3);
				BlockPos gate = penned.offset(-2, 0, 0);
				BlockPos lever = penned.offset(1, 0, 1);
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) level.setBlockAndUpdate(penned.offset(dx, 0, dz), Blocks.OAK_FENCE.defaultBlockState());
					}
				}
				level.setBlockAndUpdate(gate, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST)
					.setValue(FenceGateBlock.OPEN, false));
				// Set block by block, a fence joins only those set after it: settled as a fence built by hand is, with no gaps.
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						BlockPos post = penned.offset(dx, 0, dz);
						if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
							level.setBlockAndUpdate(post, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(post), level, post));
						}
					}
				}
				barrel(level, penned, new ItemStack(Items.COBBLESTONE, 16));
				barrel(level, open, new ItemStack(Items.BRICK, 16));
				Kit.chest(level, chest);
				level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState()
					.setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(String.join("\n",
					"when powered nearest lever",
					"take any from nearest barrel",
					"put any into nearest chest"));
				check(parsed.ok(), "the test program does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				return new BlockPos[] {penned, open, chest, gate, lever};
			});
			// A golem new to the world rests a few seconds before it first works; it must see the lever off first.
			session.waitTicks(240);

			flip(session, at[4], true);
			int shut = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), at[2]), Items.BRICK) == 16));
			check(shut > 0, "with the gate shut, the bricks from the open barrel did not come: " + report(session, at));
			Kit.ask(session, server -> {
				check(Kit.count(Kit.containerAt(server.overworld(), at[0]), Items.COBBLESTONE) == 16, "the barrel behind the shut gate was taken from");
				return null;
			});
			Kit.said("with the gate shut, it passed the penned barrel for the open one, in " + shut + " ticks");

			flip(session, at[4], false);
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				level.setBlockAndUpdate(at[3], level.getBlockState(at[3]).setValue(FenceGateBlock.OPEN, true));
				return null;
			});
			session.waitTicks(40);
			flip(session, at[4], true);
			int opened = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), at[2]), Items.COBBLESTONE) == 16));
			check(opened > 0, "with the gate open, the cobblestone from the penned barrel did not come: " + report(session, at));
			Kit.said("with the gate open, the penned barrel was the nearest again, in " + opened + " ticks");
		});
		Kit.passed("GatedByAccess");
	}

	private static void barrel(ServerLevel level, BlockPos at, ItemStack contents) {
		level.setBlockAndUpdate(at, Blocks.BARREL.defaultBlockState());
		Kit.containerAt(level, at).setItem(0, contents);
	}

	private static void flip(Smoke.Session session, BlockPos lever, boolean on) {
		Kit.ask(session, server -> {
			ServerLevel level = server.overworld();
			level.setBlockAndUpdate(lever, level.getBlockState(lever).setValue(LeverBlock.POWERED, on));
			return null;
		});
	}

	private static String report(Smoke.Session session, BlockPos[] at) {
		return Kit.ask(session, server -> {
			ServerLevel level = server.overworld();
			CopperGolem golem = level.getEntitiesOfClass(CopperGolem.class, new net.minecraft.world.phys.AABB(at[2]).inflate(12)).getFirst();
			Container chest = Kit.containerAt(level, at[2]);
			return "golem at " + golem.blockPosition().toShortString() + " holding " + golem.getMainHandItem() + ", last failure "
				+ Programs.lastFailure(golem) + "; chest " + chest.getItem(0) + " " + chest.getItem(1) + "; gate open "
				+ level.getBlockState(at[3]).getValue(FenceGateBlock.OPEN);
		});
	}
}
