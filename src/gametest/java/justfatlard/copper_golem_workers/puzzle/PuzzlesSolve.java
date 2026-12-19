package justfatlard.copper_golem_workers.puzzle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Every level of the golem puzzles, built side by side in the sky and solved by the program its
 * foreman's last hint gives: so no level ships that its own answer cannot solve, and none that is
 * solved before a golem has done anything.
 */
public final class PuzzlesSolve implements FabricClientGameTest {
	private static final int GIVE_UP = 3600;
	/** Rooms in a grid round the player, near enough for every one to be ticking. */
	private static final int SPACING = 24;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			command(session, "difficulty peaceful");
			command(session, "time set day");
			session.waitTicks(2);
			int count = Puzzles.ALL.size();
			List<Room> rooms = ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				List<Room> built = new ArrayList<>();
				for (int i = 0; i < count; i++) {
					BlockPos center = player.blockPosition().offset((i % 4) * SPACING - SPACING * 3 / 2, 24, (i / 4 + 1) * SPACING);
					Room room = Room.around(level, center);
					room.clear();
					Puzzles.Puzzle puzzle = Puzzles.ALL.get(i);
					puzzle.build().build(room, player.getUUID());
					check(!puzzle.solved().holds(room, List.of(player)), puzzle.name() + " is solved before any golem has worked");
					List<CopperGolem> golems = new ArrayList<>(room.golems());
					golems.sort(Comparator.comparingInt(CopperGolem::getId));
					check(golems.size() == puzzle.answers().size(), puzzle.name() + " has " + golems.size() + " golems for "
						+ puzzle.answers().size() + " answers");
					for (int g = 0; g < golems.size(); g++) {
						Program.Parsed parsed = Program.parse(puzzle.answers().get(g));
						check(parsed.ok(), puzzle.name() + "'s answer does not parse: " + parsed.problems());
						Programs.assign(golems.get(g), parsed.program());
					}
					built.add(room);
				}
				return built;
			});

			// The shop is solved by a click: the player walks up holding the emerald and clicks.
			int shop = Puzzles.ALL.size() - 1;
			session.waitTicks(40);
			ask(session, server -> {
				ServerPlayer player = session.player();
				Room room = rooms.get(shop);
				BlockPos stand = room.at(6, 0, 6);
				player.teleportTo(room.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, java.util.Set.of(), 180F, 0F, true);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD));
				CopperGolem golem = room.golems().getFirst();
				return UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, golem, null);
			});

			int[] held = new int[count];
			boolean[] done = new boolean[count];
			for (int waited = 0; waited < GIVE_UP; waited += 20) {
				session.waitTicks(20);
				int ticks = waited + 20;
				boolean all = ask(session, server -> {
					boolean every = true;
					for (int i = 0; i < count; i++) {
						if (done[i]) continue;
						Puzzles.Puzzle puzzle = Puzzles.ALL.get(i);
						held[i] = puzzle.solved().holds(rooms.get(i), List.of(session.player())) ? held[i] + 1 : 0;
						done[i] = held[i] >= Math.max(1, puzzle.hold());
						if (done[i]) said(puzzle.name() + " solved after " + ticks + " ticks");
						every &= done[i];
					}
					return every;
				});
				if (all) break;
			}
			ask(session, server -> {
				List<String> stuck = new ArrayList<>();
				for (int i = 0; i < count; i++) {
					if (done[i]) continue;
					String why = rooms.get(i).golems().stream().map(Programs::lastFailure).filter(Objects::nonNull).findFirst().orElse("no step failed");
					stuck.add(Puzzles.ALL.get(i).name() + " (" + why + ")");
				}
				check(stuck.isEmpty(), "not solved by their own answers: " + stuck);
				return null;
			});
		});
		System.out.println("[copper-golem-workers test] PASSED PuzzlesSolve");
	}

	private static void command(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(
			server.createCommandSourceStack().withPosition(session.player().position()), command));
	}

	private static <T> T ask(Smoke.Session session, Function<MinecraftServer, T> question) {
		AtomicReference<T> answer = new AtomicReference<>();
		session.onServer(server -> answer.set(question.apply(server)));
		return answer.get();
	}

	private static void said(String line) {
		System.out.println("[copper-golem-workers test] " + line);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
