package justfatlard.copper_golem_workers.gametest;

import java.util.ArrayList;
import java.util.List;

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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Every observation asked of a real world, each one put so that it holds: one lever a condition, flipped
 * by an if around it, and a second behind its opposite that must stay off. A lever left off, or a second
 * one flipped, names the observation that answered wrong, so one stuck at yes fails as surely as one
 * stuck at no.
 */
public final class Observations implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.command(session, "weather clear");
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(40, 0, -40), 8, 5);
				BlockPos bricks = center.offset(-4, 0, 3);
				BlockPos full = center.offset(-2, 0, 3);
				BlockPos empty = center.offset(0, 0, 3);
				BlockPos wheat = center.offset(3, 0, 3);
				BlockPos spot = center.offset(5, 0, 3);
				ItemStack[] five = new ItemStack[5];
				for (int i = 0; i < 5; i++) five[i] = new ItemStack(Items.BRICK, 5);
				Kit.chest(level, bricks, five);
				// Full as stacks are here, which stackz makes more than 64.
				Container filled = Kit.chest(level, full);
				int most = Math.min(new ItemStack(Items.DIRT).getMaxStackSize(), filled.getMaxStackSize());
				for (int slot = 0; slot < filled.getContainerSize(); slot++) filled.setItem(slot, new ItemStack(Items.DIRT, most));
				level.setBlockAndUpdate(empty, Blocks.BARREL.defaultBlockState());
				level.setBlockAndUpdate(wheat.below(), Blocks.FARMLAND.defaultBlockState());
				level.setBlockAndUpdate(wheat, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
				ItemEntity lying = new ItemEntity(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, new ItemStack(Items.STICK));
				lying.setNeverPickUp();
				lying.setUnlimitedLifetime();
				level.addFreshEntity(lying);

				String[] conditions = {
					where(bricks) + " is chest",
					where(bricks) + " has 20 brick",
					"not " + where(bricks) + " has 30 brick",
					where(empty) + " is empty",
					where(full) + " is full",
					"not " + where(bricks) + " is full",
					"power " + where(bricks) + " above 0",
					"not power " + where(empty) + " above 0",
					"nearest wheat is grown",
					"player near",
					"items near " + where(spot),
					"not raining",
					"not hurt",
					"holding 5 brick",
					"not holding 6 brick",
					"not zombie near",
				};
				// Two golems, half the conditions each: both sides of sixteen is longer than a program gets.
				List<List<String>> programs = List.of(new ArrayList<>(), new ArrayList<>());
				List<BlockPos> levers = new ArrayList<>();
				List<BlockPos> opposites = new ArrayList<>();
				for (int i = 0; i < conditions.length; i++) {
					BlockPos lever = center.offset(-7 + i, 0, -4);
					BlockPos opposite = center.offset(-7 + i, 0, -2);
					for (BlockPos at : new BlockPos[] {lever, opposite}) {
						level.setBlockAndUpdate(at, Blocks.LEVER.defaultBlockState()
							.setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
					}
					levers.add(lever);
					opposites.add(opposite);
					String other = conditions[i].startsWith("not ") ? conditions[i].substring(4) : "not " + conditions[i];
					List<String> program = programs.get(i < conditions.length / 2 ? 0 : 1);
					program.add("if " + conditions[i]);
					program.add("use " + where(lever));
					program.add("end");
					program.add("if " + other);
					program.add("use " + where(opposite));
					program.add("end");
				}
				session.player().teleportTo(center.getX() + 0.5, center.getY(), center.getZ() - 2.5);
				for (int g = 0; g < 2; g++) {
					programs.get(g).add("wait 1200");
					CopperGolem golem = Kit.golem(level, center.offset(g == 0 ? -3 : 3, 0, 0));
					golem.setAttached(Owners.OWNER, session.player().getUUID());
					golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BRICK, 5));
					Program.Parsed parsed = Program.parse(String.join("\n", programs.get(g)));
					check(parsed.ok(), "the test program does not parse: " + parsed.problems());
					Programs.assign(golem, parsed.program());
				}
				return new Object[] {conditions, levers, opposites};
			});
			String[] conditions = (String[]) setup[0];
			@SuppressWarnings("unchecked") List<BlockPos> levers = (List<BlockPos>) setup[1];
			@SuppressWarnings("unchecked") List<BlockPos> opposites = (List<BlockPos>) setup[2];

			// The last lever is flipped by the last condition, and its opposite comes after it: a moment more for that.
			int done = Kit.waitFor(session, 3600, () -> Kit.ask(session, server ->
				server.overworld().getBlockState(levers.get(levers.size() / 2 - 1)).getValue(LeverBlock.POWERED)
					&& server.overworld().getBlockState(levers.getLast()).getValue(LeverBlock.POWERED)));
			session.waitTicks(100);
			Kit.ask(session, server -> {
				List<String> wrong = new ArrayList<>();
				for (int i = 0; i < levers.size(); i++) {
					if (!server.overworld().getBlockState(levers.get(i)).getValue(LeverBlock.POWERED)) wrong.add(conditions[i]);
					if (server.overworld().getBlockState(opposites.get(i)).getValue(LeverBlock.POWERED)) wrong.add("the opposite of " + conditions[i]);
				}
				check(wrong.isEmpty(), "these answered against the world: " + wrong);
				return null;
			});
			check(done > 0, "the runs did not reach their last levers");
			Kit.said("all " + conditions.length + " observations answered as the world has it, in " + done + " ticks");
		});
		Kit.passed("Observations");
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
