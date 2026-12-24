package justfatlard.copper_golem_workers.puzzle;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.level.block.FenceGateBlock;

/**
 * The pen's sheep stay in it with the gate stood open: a level whose sheep stroll out while the golem is at
 * the chest cannot be won with the right program. Many pens at once, for one sheep seldom goes.
 */
public final class PenKeepsSheep implements FabricClientGameTest {
	private static final int PENS = 24;
	private static final int SPACING = 24;
	private static final int TICKS = 900;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			List<Room> rooms = ask(session, server -> {
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "difficulty peaceful");
				ServerLevel level = server.overworld();
				Puzzles.Puzzle pen = Puzzles.ALL.stream().filter(puzzle -> puzzle.name().equals("The pen")).findFirst().orElseThrow();
				List<Room> built = new ArrayList<>();
				for (int i = 0; i < PENS; i++) {
					BlockPos center = session.player().blockPosition().offset((i % 6) * SPACING - SPACING * 5 / 2, 24, (i / 6 - 2) * SPACING);
					Room room = Room.around(level, center);
					room.clear();
					pen.build().build(room, session.player().getUUID());
					check(sheepIn(room) == 2, "pen " + i + " was built with " + sheepIn(room) + " sheep in it");
					room.set(10, 0, 4, level.getBlockState(room.at(10, 0, 4)).setValue(FenceGateBlock.OPEN, true));
					built.add(room);
				}
				return built;
			});
			for (int waited = 0; waited < TICKS; waited += 20) {
				session.waitTicks(20);
				int ticks = waited + 20;
				ask(session, server -> {
					long out = rooms.stream().filter(room -> sheepIn(room) < 2).count();
					check(out == 0, out + " of " + PENS + " pens had lost a sheep through the open gate after " + ticks + " ticks");
					return null;
				});
			}
			ask(session, server -> {
				for (Room room : rooms) check(room.level().getBlockState(room.at(10, 0, 4)).getValue(FenceGateBlock.OPEN), "a gate was shut, so nothing was tried");
				return null;
			});
		});
		System.out.println("[copper-golem-workers test] PASSED PenKeepsSheep");
	}

	private static int sheepIn(Room room) {
		return room.within(Sheep.class, 9, 0, 12, 3).size();
	}

	private static <T> T ask(Smoke.Session session, Function<MinecraftServer, T> question) {
		AtomicReference<T> answer = new AtomicReference<>();
		session.onServer(server -> answer.set(question.apply(server)));
		return answer.get();
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
