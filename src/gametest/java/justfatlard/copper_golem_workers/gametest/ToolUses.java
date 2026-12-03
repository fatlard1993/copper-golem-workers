package justfatlard.copper_golem_workers.gametest;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Tool;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Every way a tool is used, taken from one chest and put back: a hoe tills dirt, an axe strips a log and
 * cuts one, worn by both, the log dropping beside the block with the axe in hand; bone meal grows wheat; a
 * bucket milks a cow. And shears, which are no help on wood, leave a log to the copper pickaxe.
 */
public final class ToolUses implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, -40), 7, 4);
				BlockPos tools = center.offset(-4, 0, -3);
				BlockPos dirt = center.offset(-2, -1, 2);
				BlockPos stripped = center.offset(0, 0, 3);
				BlockPos cut = center.offset(2, 0, 3);
				BlockPos wheat = center.offset(4, 0, 2);
				BlockPos lever = center.offset(-1, 0, -4);
				BlockPos pen = center.offset(5, 0, -2);
				Kit.chest(level, tools, new ItemStack(Items.IRON_HOE), new ItemStack(Items.IRON_AXE), new ItemStack(Items.BONE_MEAL, 4), new ItemStack(Items.BUCKET));
				level.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
				// Water in reach, as a field has: farmland with none turns back to dirt at its first random tick,
				// about a minute on average, and the whole program takes longer than that.
				level.setBlockAndUpdate(dirt.offset(-2, 0, 2), Blocks.WATER.defaultBlockState());
				level.setBlockAndUpdate(stripped, Blocks.OAK_LOG.defaultBlockState());
				level.setBlockAndUpdate(cut, Blocks.OAK_LOG.defaultBlockState());
				level.setBlockAndUpdate(wheat.below(), Blocks.FARMLAND.defaultBlockState());
				level.setBlockAndUpdate(wheat, ((CropBlock) Blocks.WHEAT).getStateForAge(0));
				level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState()
					.setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
				Cow cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
				cow.snapTo(pen.getX() + 0.5, pen.getY(), pen.getZ() + 0.5, 0F, 0F);
				cow.setNoAi(true);
				level.addFreshEntity(cow);
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(String.join("\n",
					"take iron_hoe from " + where(tools),
					"use " + where(dirt),
					"put any into " + where(tools),
					"take iron_axe from " + where(tools),
					"use " + where(stripped),
					"if holding #axes",
					"  use " + where(lever),
					"end",
					"break " + where(cut),
					"put any into " + where(tools),
					"take bone_meal from " + where(tools),
					"use " + where(wheat),
					"put any into " + where(tools),
					"take bucket from " + where(tools),
					"use on nearest cow",
					"put any into " + where(tools),
					"wait 1200"));
				check(parsed.ok(), "the test program does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				return new BlockPos[] {tools, dirt, stripped, cut, wheat, lever};
			});

			int done = Kit.waitFor(session, 3600, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), at[0]), Items.MILK_BUCKET) == 1));
			check(done > 0, "no milk came back to the chest: " + Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				CopperGolem golem = level.getEntitiesOfClass(CopperGolem.class, new net.minecraft.world.phys.AABB(at[0]).inflate(12)).getFirst();
				Container tools = Kit.containerAt(level, at[0]);
				java.util.List<String> held = new java.util.ArrayList<>();
				for (int slot = 0; slot < tools.getContainerSize(); slot++) if (!tools.getItem(slot).isEmpty()) held.add(tools.getItem(slot).toString());
				return "last failure " + Programs.lastFailure(golem) + "; golem at " + golem.blockPosition().toShortString() + " holding " + golem.getMainHandItem()
					+ "; dirt " + level.getBlockState(at[1]).getBlock() + ", stripped " + level.getBlockState(at[2]).getBlock() + ", cut " + level.getBlockState(at[3]).getBlock()
					+ ", wheat " + level.getBlockState(at[4]) + ", lever " + level.getBlockState(at[5]).getValue(LeverBlock.POWERED)
					+ "; chest " + held + "; cows " + level.getEntitiesOfClass(Cow.class, golem.getBoundingBox().inflate(16)).stream().map(cow -> cow.blockPosition().toShortString()).toList();
			}));
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				check(level.getBlockState(at[1]).is(Blocks.FARMLAND), "the hoe did not till the dirt");
				check(level.getBlockState(at[2]).is(Blocks.STRIPPED_OAK_LOG), "the axe did not strip the log");
				check(level.getBlockState(at[5]).getValue(LeverBlock.POWERED), "if holding #axes did not hold with an axe in hand");
				check(level.getBlockState(at[3]).isAir(), "the log was not cut");
				check(!level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at[3]).inflate(2),
					item -> item.getItem().is(Items.OAK_LOG)).isEmpty(), "the cut log did not drop beside it, the axe being in hand");
				check(((CropBlock) Blocks.WHEAT).getAge(level.getBlockState(at[4])) > 0, "bone meal did not grow the wheat");
				Container tools = Kit.containerAt(level, at[0]);
				int hoeWear = -1, axeWear = -1;
				for (int slot = 0; slot < tools.getContainerSize(); slot++) {
					ItemStack stack = tools.getItem(slot);
					if (stack.is(Items.IRON_HOE)) hoeWear = stack.getDamageValue();
					if (stack.is(Items.IRON_AXE)) axeWear = stack.getDamageValue();
				}
				check(hoeWear == 1, "the hoe came back worn " + hoeWear + ", not once");
				check(axeWear == 2, "the axe came back worn " + axeWear + ", not twice (a strip and a cut)");
				check(Kit.count(tools, Items.BONE_MEAL) == 3, "bone meal used was not one of the four");
				check(Kit.count(tools, Items.BUCKET) == 0, "the empty bucket is still in the chest");
				// What breaks a log: an axe, being better at it, and never shears, which are not.
				var log = Blocks.OAK_LOG.defaultBlockState();
				check(Tool.using(log, new ItemStack(Items.IRON_AXE)).is(Items.IRON_AXE), "an axe was not used on a log");
				check(Tool.using(log, new ItemStack(Items.SHEARS)).is(Items.COPPER_PICKAXE), "shears were used on a log");
				return null;
			});
			Kit.said("tilled, stripped, saw its axe, cut, grew wheat and milked a cow, each tool put back, in " + done + " ticks");
		});
		Kit.passed("ToolUses");
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
