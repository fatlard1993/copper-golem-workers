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
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A repeat runs its lines exactly as many times as it says: three stacks of five thrown out of a chest
 * holding five, leaving two. Then an if chooses: a chest that has a diamond flips the lever on the yes
 * side and leaves the one after the else alone.
 */
public final class LoopsAndChoices implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(-40, 0, 40), 6, 4);
				BlockPos bricks = center.offset(-3, 0, -3);
				BlockPos diamonds = center.offset(3, 0, -3);
				BlockPos spot = center.offset(0, 0, 3);
				BlockPos yes = center.offset(-2, 0, -4);
				BlockPos no = center.offset(2, 0, -4);
				ItemStack[] five = new ItemStack[5];
				for (int i = 0; i < 5; i++) five[i] = new ItemStack(Items.BRICK, 5);
				Kit.chest(level, bricks, five);
				Kit.chest(level, diamonds, new ItemStack(Items.DIAMOND));
				for (BlockPos lever : new BlockPos[] {yes, no}) {
					level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState()
						.setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
				}
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(String.join("\n",
					"repeat 3",
					"take brick from " + where(bricks),
					"throw toward " + where(spot),
					"end",
					"if " + where(diamonds) + " has diamond",
					"use " + where(yes),
					"else",
					"use " + where(no),
					"end",
					"wait 1200"));
				check(parsed.ok(), "the test program does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				return new BlockPos[] {bricks, spot, yes, no};
			});

			int done = Kit.waitFor(session, 2400, () -> Kit.ask(session, server ->
				server.overworld().getBlockState(at[2]).getValue(LeverBlock.POWERED)));
			check(done > 0, "the lever after the if was not flipped");
			session.waitTicks(40);
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				check(Kit.count(Kit.containerAt(level, at[0]), Items.BRICK) == 10, "the repeat did not take exactly three stacks: "
					+ Kit.count(Kit.containerAt(level, at[0]), Items.BRICK) + " bricks left of 25");
				int thrown = 0;
				for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(at[1]).inflate(2.5),
					item -> item.getItem().is(Items.BRICK))) thrown += item.getItem().getCount();
				check(thrown == 15, "the repeat did not throw three stacks: " + thrown + " bricks thrown");
				check(!level.getBlockState(at[3]).getValue(LeverBlock.POWERED), "the else ran though the if held");
				return null;
			});
			Kit.said("a repeat ran three times and an if took its yes side in " + done + " ticks");
		});
		Kit.passed("LoopsAndChoices");
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
