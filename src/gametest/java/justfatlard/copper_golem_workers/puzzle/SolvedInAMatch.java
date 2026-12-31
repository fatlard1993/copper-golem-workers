package justfatlard.copper_golem_workers.puzzle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import justfatlard.pvp_dimensions.api.GameRun;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/**
 * Every level as it is really played, in an arena made for it: the room the player arrives in is the one
 * {@link PuzzlesSolve} sees solved by its own answer, block for block, and a level worked in a match is counted.
 */
public final class SolvedInAMatch implements FabricClientGameTest {
	private static final int GIVE_UP = 2400;
	/** Worked to the end in a match: what is carried, a lever and lamps held lit, an animal's pen, and a player's click. The rest are the same rooms, solved in {@link PuzzlesSolve}. */
	private static final List<String> WORKED = List.of("Fetch", "Lights on", "The pen", "The shop");

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			List<String> wrong = new ArrayList<>();
			for (String name : WORKED) check(Puzzles.ALL.stream().anyMatch(puzzle -> puzzle.name().equals(name)), "there is no level called " + name);
			List<Room> open = ask(session, server -> {
				List<Room> built = new ArrayList<>();
				for (int i = 0; i < Puzzles.ALL.size(); i++) {
					Room room = Room.around(server.overworld(), session.player().blockPosition().offset((i % 4) * 24 - 36, 24, (i / 4 + 1) * 24));
					room.clear();
					Puzzles.ALL.get(i).build().build(room, session.player().getUUID());
					built.add(room);
				}
				return built;
			});
			session.waitTicks(60);
			List<Set<String>> meant = ask(session, server -> open.stream().map(SolvedInAMatch::contents).toList());
			ask(session, server -> {
				open.forEach(Room::clear);
				return null;
			});
			for (int level = 1; level <= Puzzles.ALL.size(); level++) {
				Puzzles.Puzzle puzzle = Puzzles.ALL.get(level - 1);
				Room room = Match.play(session, level);
				session.waitTicks(60);
				List<String> loose = ask(session, server -> room.level().getEntitiesOfClass(ItemEntity.class, room.box()).stream().map(item -> item.getItem().toString()).toList());
				if (!loose.isEmpty()) wrong.add(puzzle.name() + " has come apart before anything is done: " + loose + " on the floor");
				Set<String> there = ask(session, server -> contents(room));
				Set<String> missing = new TreeSet<>(meant.get(level - 1));
				missing.removeAll(there);
				there.removeAll(meant.get(level - 1));
				if (!missing.isEmpty() || !there.isEmpty()) wrong.add(puzzle.name() + "'s room in a match is not the one it is solved in: it lacks " + missing + " and has " + there);
				if (!WORKED.contains(puzzle.name())) {
					leave(session, puzzle);
					continue;
				}

				ask(session, server -> {
					List<CopperGolem> golems = new ArrayList<>(room.golems());
					golems.sort(Comparator.comparingInt(CopperGolem::getId));
					for (int g = 0; g < golems.size(); g++) Programs.assign(golems.get(g), Program.parse(puzzle.answers().get(g)).program());
					return null;
				});
				if (puzzle.outfit() != null) {
					// A click before the room is put back for the new program is put back with it.
					ItemEntity litter = ask(session, server -> litter(room));
					check(Match.waitFor(session, GIVE_UP, litter::isRemoved) >= 0, puzzle.name() + "'s room was never put back for its golem's new program");
					ask(session, server -> {
						ServerPlayer player = session.player();
						CopperGolem golem = room.golems().getFirst();
						BlockPos beside = golem.blockPosition().south();
						player.teleportTo(room.level(), beside.getX() + 0.5, beside.getY(), beside.getZ() + 0.5, Set.of(), 180F, 0F, true);
						return UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, golem, null);
					});
				}
				int at = level;
				int took = Match.waitFor(session, GIVE_UP, () -> justfatlard.pvp_dimensions.arena.Levels.solved(session.player(), GolemPuzzles.ID) >= at);
				if (took < 0) {
					wrong.add(puzzle.name() + " is not solved by its own answer (" + ask(session, server -> room.golems().stream().map(Programs::lastFailure)
						.filter(Objects::nonNull).findFirst().orElse("no step failed")) + ")");
				}
				System.out.println("[copper-golem-workers test] " + puzzle.name() + " in a match: " + (took < 0 ? "not solved" : "solved after " + took + " ticks"));
				leave(session, puzzle);
			}
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[copper-golem-workers test] PASSED SolvedInAMatch");
	}

	private static void leave(Smoke.Session session, Puzzles.Puzzle puzzle) {
		ask(session, server -> {
			server.getCommands().performPrefixedCommand(session.player().createCommandSourceStack(), "pvp leave");
			return null;
		});
		check(Match.waitFor(session, 600, () -> GameRun.of(session.player()) == null) >= 0, "they could not leave " + puzzle.name());
	}

	/** Something on a room's floor that nobody picks up: it goes when the room is put back. */
	private static ItemEntity litter(Room room) {
		BlockPos spot = room.at(6, 0, 7);
		ItemEntity litter = new ItemEntity(room.level(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, new ItemStack(Items.STICK));
		litter.setNeverPickUp();
		room.level().addFreshEntity(litter);
		return litter;
	}

	/** The room's blocks, what its containers hold, and how many of each creature it has, each where it stands but the creatures, which wander. */
	private static Set<String> contents(Room room) {
		Set<String> all = new TreeSet<>();
		for (int east = -1; east <= Room.WIDTH; east++) for (int up = -1; up <= 4; up++) for (int south = -1; south <= Room.DEPTH; south++) {
			String at = " at " + east + "," + up + "," + south;
			all.add(BuiltInRegistries.BLOCK.getKey(room.level().getBlockState(room.at(east, up, south)).getBlock()) + at);
			if (!(room.level().getBlockEntity(room.at(east, up, south)) instanceof Container container)) continue;
			for (int slot = 0; slot < container.getContainerSize(); slot++) if (!container.getItem(slot).isEmpty()) all.add(container.getItem(slot) + at + " in slot " + slot);
		}
		Map<String, Integer> creatures = new TreeMap<>();
		for (Entity entity : room.level().getEntitiesOfClass(Entity.class, room.box(), entity -> entity.entityTags().contains(Room.TAG))) {
			creatures.merge(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(), 1, Integer::sum);
		}
		creatures.forEach((kind, many) -> all.add(many + " " + kind));
		return all;
	}
}
