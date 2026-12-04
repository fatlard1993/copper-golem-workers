package justfatlard.copper_golem_workers.gametest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * The README's doorman, with the test's player in Bob's place: the door shut with nobody near, opened when
 * that player comes, shut again once they go. With the list as the README has it, Alice and Bob, the same
 * player at the door gets nothing, and a door someone else opens is shut again.
 */
public final class Doorman implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			String example = example();
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, 40), 14, 4);
				BlockPos door = center.offset(-8, 0, -3);
				BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
				level.setBlock(door, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
				level.setBlockAndUpdate(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
				CopperGolem golem = Kit.golem(level, center.offset(-8, 0, 0));
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				String name = session.player().getGameProfile().name();
				check(!name.equalsIgnoreCase("alice") && !name.equalsIgnoreCase("bob"), "the test player is called " + name);
				assign(golem, example.replace("Bob", name));
				session.player().teleportTo(center.getX() + 10.5, center.getY(), center.getZ() + 0.5);
				return new Object[] {golem, door, center};
			});
			CopperGolem golem = (CopperGolem) setup[0];
			BlockPos door = (BlockPos) setup[1];
			BlockPos center = (BlockPos) setup[2];

			// A golem new to the world rests a few seconds before it first works.
			session.waitTicks(240);
			check(!open(session, door), "the door opened with nobody near");

			go(session, center.offset(-6, 0, 1));
			int opened = Kit.waitFor(session, 600, () -> open(session, door));
			check(opened > 0, "the door did not open for a player on the list: " + failure(session, golem));
			Kit.said("the doorman opened the door for a player on its list in " + opened + " ticks");

			go(session, center.offset(10, 0, 0));
			int shut = Kit.waitFor(session, 600, () -> !open(session, door));
			check(shut > 0, "the door was not shut once the player had gone: " + failure(session, golem));
			Kit.said("and shut it once they had gone, in " + shut + " ticks");

			// The list as the README has it: this player is not on it.
			Kit.ask(session, server -> {
				assign(golem, example);
				return null;
			});
			session.waitTicks(40);
			go(session, center.offset(-6, 0, 1));
			session.waitTicks(300);
			check(!open(session, door), "the door opened for a player not on the list");
			check(Kit.ask(session, server -> Programs.lastFailure(golem)) == null, "the doorman failed a step: " + failure(session, golem));
			Kit.said("a player not on the list stood at the door and it stayed shut");

			// Opened by someone else with no guest near: shut again, not left the wrong way round.
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				((DoorBlock) Blocks.OAK_DOOR).setOpen(null, level, level.getBlockState(door), door, true);
				return null;
			});
			int reshut = Kit.waitFor(session, 600, () -> !open(session, door));
			check(reshut > 0, "a door opened by someone else was left open: " + failure(session, golem));
			Kit.said("a door someone else opened was shut again in " + reshut + " ticks");
		});
		Kit.passed("Doorman");
	}

	private static void assign(CopperGolem golem, String text) {
		Program.Parsed parsed = Program.parse(text);
		check(parsed.ok(), "the doorman does not parse: " + parsed.problems());
		Programs.assign(golem, parsed.program());
	}

	private static void go(Smoke.Session session, BlockPos to) {
		Kit.ask(session, server -> {
			session.player().teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
			return null;
		});
	}

	private static boolean open(Smoke.Session session, BlockPos door) {
		return Kit.ask(session, server -> server.overworld().getBlockState(door).getValue(DoorBlock.OPEN));
	}

	private static String failure(Smoke.Session session, CopperGolem golem) {
		return Kit.ask(session, server -> "golem at " + golem.blockPosition().toShortString() + ", last failure " + Programs.lastFailure(golem));
	}

	private static String example() {
		try (InputStream in = Doorman.class.getResourceAsStream("/examples/doorman.golem")) {
			check(in != null, "no doorman example");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
