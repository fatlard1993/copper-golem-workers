package justfatlard.copper_golem_workers.gametest;

import java.util.UUID;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.kragle.KragleMarks;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A program run through every kind of step: logs taken from the nearest chest that has them and put
 * in another by position, a lever used, stone broken as a copper pickaxe breaks it (its
 * cobblestone landing in the golem's hand) and that cobblestone placed back, and the nearest button
 * used by tag, written press as programs saved before use still say it. Beside it, a golem told to
 * break a block somebody else glued with Kragle leaves it whole; the gluer's own golem breaks theirs.
 */
public final class ProgramsRun implements FabricClientGameTest {

	private static final int GIVE_UP = 2400;

	@Override
	public void runTest(ClientGameTestContext context) {
		check(FabricLoader.getInstance().isModLoaded("kragle"), "kragle is not on the test runtime: build it (mc-build kragle)");
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(40, 0, 0), 6, 4);
				BlockPos logs = center.offset(-4, 0, -3);
				BlockPos into = center.offset(4, 0, -3);
				BlockPos lever = center.offset(0, 0, -4);
				BlockPos stone = center.offset(4, 0, 3);
				BlockPos button = center.offset(-4, 1, 4);
				Kit.chest(level, logs, new ItemStack(Items.OAK_LOG, 10));
				Kit.chest(level, into);
				level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState()
					.setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
				level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(button, Blocks.STONE_BUTTON.defaultBlockState()
					.setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.NORTH));

				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(String.join("\n",
					"take #logs from nearest chest",
					"put any into " + into.getX() + " " + into.getY() + " " + into.getZ(),
					"use nearest lever",
					"break " + stone.getX() + " " + stone.getY() + " " + stone.getZ(),
					"place " + stone.getX() + " " + stone.getY() + " " + stone.getZ(),
					"press nearest #buttons",
					"wait 1200"));
				check(parsed.ok(), "the test program does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());

				// Two golems, two blocks of glue: one glued by a stranger, one by the player who owns its golem.
				BlockPos glueYard = Kit.yard(level, session.player().blockPosition().offset(40, 0, 30), 6, 3);
				BlockPos strangers = glueYard.offset(-3, 0, 2);
				BlockPos owners = glueYard.offset(3, 0, 2);
				level.setBlockAndUpdate(strangers, Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(owners, Blocks.STONE.defaultBlockState());
				KragleMarks.get(level).glue(strangers, UUID.randomUUID(), "a stranger");
				KragleMarks.get(level).glue(owners, session.player().getUUID(), session.player().getName().getString());
				for (BlockPos glued : new BlockPos[] {strangers, owners}) {
					CopperGolem breaker = Kit.golem(level, glued.offset(0, 0, -2));
					breaker.setAttached(Owners.OWNER, session.player().getUUID());
					Programs.assign(breaker, Program.parse("break " + glued.getX() + " " + glued.getY() + " " + glued.getZ() + "; wait 1200").program());
				}
				return new BlockPos[] {into, lever, stone, button, strangers, owners};
			});
			BlockPos into = at[0], lever = at[1], stone = at[2], button = at[3], strangers = at[4], owners = at[5];

			boolean[] pressed = {false};
			int took = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				if (level.getBlockState(button).getValue(ButtonBlock.POWERED)) pressed[0] = true;
				return pressed[0];
			}));
			check(took > 0, "the program never reached its last step, pressing the button. Last run stopped at "
				+ Kit.ask(session, server -> server.overworld().getEntitiesOfClass(CopperGolem.class, new net.minecraft.world.phys.AABB(into).inflate(12))
					.stream().map(Programs::lastFailure).filter(java.util.Objects::nonNull).findFirst().orElse("nothing: it never failed")));
			Kit.said("the program ran through to the button in " + took + " ticks");
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				check(Kit.count(Kit.containerAt(level, into), Items.OAK_LOG) == 10, "the logs were not taken and put by position");
				check(level.getBlockState(lever).getValue(LeverBlock.POWERED), "the lever was not flipped");
				check(level.getBlockState(stone).is(Blocks.COBBLESTONE), "the stone was not broken into cobblestone and placed back: "
					+ level.getBlockState(stone));
				check(level.getBlockState(strangers).is(Blocks.STONE), "a golem broke a block somebody else glued");
				check(level.getBlockState(owners).isAir(), "the owner's golem did not break the block its owner glued");
				return null;
			});
		});
		Kit.passed("ProgramsRun");
	}
}
