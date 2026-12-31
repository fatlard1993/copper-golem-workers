package justfatlard.copper_golem_workers.puzzle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import justfatlard.copper_golem_workers.Hands;
import justfatlard.copper_golem_workers.Main;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Possession;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.api.GameRun;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import org.jspecify.annotations.Nullable;

/**
 * Golem puzzles: a room for each level, a job in it the player may not do by hand, and a copper
 * golem to program to do it. A foreman stands in the gallery to say what each level wants, give
 * hints one at a time, start a level over, and send the player on to the next once it is solved.
 *
 * <p>A game of PvP Dimensions, loaded only where that mod is, by its {@code pvp-dimensions-game}
 * entrypoint. Played alone with {@code /pvp play}, it goes on from level to level in one arena; a
 * preset of it played together is won once the last level is solved.
 */
public final class GolemPuzzles implements ArenaGame {
	public static final String ID = Main.MOD_ID + ":golem_puzzles";
	private static final String FOREMAN = "Foreman Pell";
	private static final String LEVEL = "copper-golem-workers.level";
	private static final String SOLVED = "copper-golem-workers.solved";

	/** What a run keeps between its seconds that its saved data need not: rebuilt from that after a restart. */
	private static final class State {
		int level;
		boolean solved;
		int heldFor;
		/** A PvP Dimensions that asks for {@link #hint} draws it and the status on a corner board, and leaves the line above the hotbar alone. */
		boolean onABoard;
		@Nullable GameRun run;
		/** The program each golem of the room was last seen with: a different one starts the job afresh. */
		final Map<UUID, String> given = new HashMap<>();
		GameRun.@Nullable Guide foreman;
		final Map<UUID, Integer> hintsShown = new HashMap<>();
		/** Who has clicked the foreman, and so knows to. */
		final Set<UUID> asked = new HashSet<>();
	}

	private static final Identifier FIRST = Main.id("puzzle_golems_first");
	private static final Identifier LAST = Main.id("puzzle_golems");

	/** How many ticks a line that answers something stays above the hotbar before the job is back there. */
	private static final int BRIEFLY = 80;

	private final Map<String, State> states = new HashMap<>();

	private record Said(String line, long until) {}

	private final Map<UUID, Said> said = new HashMap<>();

	public GolemPuzzles() {
		Possession.ENDED.register(this::shown);
		// A run is told of its game once a second, and a click made in that second would be put back with the room.
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (State state : states.values()) {
				try {
					takeUpPrograms(state);
				} catch (RuntimeException e) {
					// As the match itself does with a game that fails: one broken room is no reason to stop the server.
					Main.LOGGER.error("A golem puzzle could not take up a new program", e);
				}
			}
		});
		// The next world opened numbers its matches from the start again.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			states.clear();
			said.clear();
		});
		Hands.golemsOnly = GolemPuzzles::isGolems;
		// Before the one that would only claim it: in here the first click opens it as well.
		UseEntityCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
		UseEntityCallback.EVENT.register(FIRST, (player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer server && player.isShiftKeyDown() && entity instanceof CopperGolem golem
					&& golem.entityTags().contains(Room.TAG) && Owners.of(golem) == null && ProgramScreen.canShow(server)) {
				golem.setAttached(Owners.OWNER, server.getUUID());
			}
			return InteractionResult.PASS;
		});
		// After every other listener, so a click a program answers is still the program's.
		UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LAST);
		UseEntityCallback.EVENT.register(LAST, (player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer server) || !(entity instanceof CopperGolem golem) || !entity.entityTags().contains(Room.TAG)) {
				return InteractionResult.PASS;
			}
			// Whatever they hold: a level may have put it there, and nothing in here is for using on a golem.
			if (player.isShiftKeyDown()) return hand == InteractionHand.MAIN_HAND ? Owners.opened(server, golem) : InteractionResult.FAIL;
			say(server, "Your golem has to do the job, not you. Sneak and right-click for its programs", BRIEFLY);
			return InteractionResult.FAIL;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer && entity.entityTags().contains(Room.TAG) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String name() {
		return "Golem puzzles";
	}

	@Override
	public String icon() {
		return "minecraft:copper_ingot";
	}

	@Override
	public String about() {
		return "Program a copper golem to do the job in each room; you may not do it by hand";
	}

	@Override
	public int levels() {
		return Puzzles.ALL.size();
	}

	@Override
	public String levelName(int level) {
		return level + ". " + puzzle(level).name();
	}

	/** Above the hotbar, where a match with no corner board writes {@link #status} every other second: that says this too, until it is read. */
	private void say(ServerPlayer player, String line, int ticks) {
		said.put(player.getUUID(), new Said(line, player.level().getGameTime() + ticks));
		player.sendOverlayMessage(Component.literal(line));
	}

	// --- The run ---

	@Override
	public void begin(GameRun run) {
		start(run, Math.max(1, run.firstLevel()));
	}

	@Override
	public void joined(GameRun run, ServerPlayer player) {
		State state = state(run);
		if (run.alone()) {
			for (CopperGolem golem : room(run).golems()) if (Owners.of(golem) == null) golem.setAttached(Owners.OWNER, player.getUUID());
		}
		ready(run, state, player);
		say(player, job(run, player), BRIEFLY);
	}

	@Override
	public void left(GameRun run, ServerPlayer player) {
		State state = states.get(run.id());
		if (state != null) state.hintsShown.remove(player.getUUID());
		said.remove(player.getUUID());
		Puzzles.takeBack(player);
		// For whoever stays to take on: a room is no use with a golem nobody in it may program.
		for (CopperGolem golem : room(run).golems()) if (player.getUUID().equals(Owners.of(golem))) golem.removeAttached(Owners.OWNER);
	}

	@Override
	public void tick(GameRun run) {
		State state = state(run);
		if (state.foreman == null || !state.foreman.here()) state.foreman = foreman(run);
		room(run).strays();
		if (state.solved) return;
		// What a player does while showing it is not the golem doing it.
		if (room(run).golems().stream().anyMatch(Possession::isPossessed)) {
			state.heldFor = 0;
			return;
		}
		for (ServerPlayer player : run.players()) {
			if (Puzzles.shutIn(room(run), player)) setDown(run, puzzle(state.level), player);
		}
		Puzzles.Puzzle puzzle = puzzle(state.level);
		if (!puzzle.solved().holds(room(run), run.players())) {
			state.heldFor = 0;
			return;
		}
		if (++state.heldFor < Math.max(1, puzzle.hold())) return;
		solved(run, state);
	}

	@Override
	public InteractionResult useBlock(GameRun run, ServerPlayer player, BlockPos pos, InteractionHand hand) {
		// While they are the golem, the click is the golem's, whichever of the two is asked about it first.
		if (!room(run).holds(pos) || Possession.isPossessing(player) || ProgramScreen.pointing(player) || !worked(run.level().getBlockState(pos))) return InteractionResult.PASS;
		say(player, "Your golem has to do that, not you", BRIEFLY);
		return InteractionResult.FAIL;
	}

	/** What a click would do the job with: open a container, flip a lever, swing a gate or door, press a button. */
	private static boolean worked(net.minecraft.world.level.block.state.BlockState state) {
		net.minecraft.world.level.block.Block block = state.getBlock();
		return state.hasBlockEntity() || block instanceof net.minecraft.world.level.block.LeverBlock
			|| block instanceof net.minecraft.world.level.block.FenceGateBlock || block instanceof net.minecraft.world.level.block.DoorBlock
			|| block instanceof net.minecraft.world.level.block.TrapDoorBlock || block instanceof net.minecraft.world.level.block.ButtonBlock;
	}

	@Override
	public @Nullable String status(GameRun run, ServerPlayer player) {
		State state = state(run);
		if (!state.onABoard) {
			// What they are showing the golem is counted on that line, and pointing for a step says how there.
			if (Possession.isPossessing(player) || ProgramScreen.pointing(player)) return null;
			Said last = said.get(player.getUUID());
			return last != null && player.level().getGameTime() < last.until() ? last.line() : job(run, player);
		}
		return (state.solved ? "Solved: " : "Level " + state.level + " of " + levels() + ": ") + puzzle(state.level).name();
	}

	/** A line kept under {@link #status}, by a PvP Dimensions that has one; not an override, for the ones that do not. */
	public String hint(GameRun run, ServerPlayer player) {
		state(run).onABoard = true;
		return job(run, player);
	}

	private String job(GameRun run, ServerPlayer player) {
		State state = state(run);
		if (state.solved) return state.level >= levels() ? "Solved! That was the last room" : "Solved! See Pell for the next room";
		return puzzle(state.level).job() + (state.asked.contains(player.getUUID()) ? "" : ". Pell can help");
	}

	@Override
	public void end(GameRun run) {
		states.remove(run.id());
	}

	/**
	 * A golem of a room was shown what to do: the room goes back to how the level starts, for the golem to
	 * do the job itself.
	 */
	private void shown(ServerPlayer player, CopperGolem golem) {
		if (!golem.entityTags().contains(Room.TAG)) return;
		for (State state : states.values()) {
			GameRun run = state.run;
			if (run == null || state.solved || run.level() != golem.level() || !room(run).golems().contains(golem)) continue;
			putBack(run, state);
			for (ServerPlayer one : run.players()) {
				one.sendSystemMessage(Component.literal("The room is back as it was. Now it's the golem's turn."));
			}
			return;
		}
	}

	/** A golem given another program starts on the room as the level builds it, not as the last one left it. */
	private void takeUpPrograms(State state) {
		GameRun run = state.run;
		if (run == null || state.solved || run.players().isEmpty() || room(run).golems().stream().anyMatch(Possession::isPossessed) || !givenAnother(run, state)) return;
		putBack(run, state);
		for (ServerPlayer player : run.players()) say(player, "A new program: the room is back as it was", BRIEFLY);
	}

	/** Whether a golem has a program it had not when last asked; one not seen before is only remembered. */
	private static boolean givenAnother(GameRun run, State state) {
		boolean another = false;
		for (CopperGolem golem : room(run).golems()) {
			Programs.Assignment assignment = Programs.of(golem);
			String now = assignment == null ? "" : assignment.text();
			String before = state.given.put(golem.getUUID(), now);
			another |= before != null && !before.equals(now);
		}
		return another;
	}

	/** The level's job as it started, its golems kept with their programs: whatever went astray, or was spent, is back. */
	private static void putBack(GameRun run, State state) {
		state.heldFor = 0;
		Room room = room(run).keepingGolems();
		room.clear();
		puzzle(state.level).build().build(room, null);
		givenAnother(run, state);
		for (ServerPlayer player : run.players()) outfit(state, player);
	}

	/** Whether what lies in a room is the golem's to pick up, not this player's; a level that hands things out is played with them. */
	private static boolean isGolems(ServerPlayer player, ItemEntity item) {
		GameRun run = GameRun.of(player);
		if (run == null || Room.around(run.level(), run.center()).golems().isEmpty() || !room(run).holds(item.blockPosition())) return false;
		return puzzle(run.data().getIntOr(LEVEL, 1)).outfit() == null;
	}

	// --- Levels ---

	private static Puzzles.Puzzle puzzle(int level) {
		return Puzzles.ALL.get(Math.clamp(level, 1, Puzzles.ALL.size()) - 1);
	}

	private static Room room(GameRun run) {
		return Room.around(run.level(), run.center());
	}

	/** The run's state, read back from its saved data the first time it is asked for after a restart. */
	private State state(GameRun run) {
		State known = states.computeIfAbsent(run.id(), id -> {
			State state = new State();
			state.level = Math.max(1, run.data().getIntOr(LEVEL, Math.max(1, run.firstLevel())));
			state.solved = run.data().getBooleanOr(SOLVED, false);
			return state;
		});
		known.run = run;
		return known;
	}

	/** The room swept and built for this level, everyone inside handed what it needs and told the job in a line. */
	private void start(GameRun run, int level) {
		State state = state(run);
		// With no run to its name, a recording ending here puts no room back: this builds a new one.
		state.run = null;
		for (ServerPlayer player : run.players()) Possession.endFor(player);
		state.run = run;
		state.level = level;
		state.solved = false;
		state.heldFor = 0;
		state.hintsShown.clear();
		run.data().putInt(LEVEL, level);
		run.data().putBoolean(SOLVED, false);
		Room room = room(run);
		room.clear();
		List<ServerPlayer> players = run.players();
		puzzle(level).build().build(room, run.alone() && !players.isEmpty() ? players.getFirst().getUUID() : null);
		if (state.foreman == null || !state.foreman.here()) state.foreman = foreman(run);
		else state.foreman.moveTo(room.at(1, 0, 7), 180F);
		for (ServerPlayer player : players) {
			ready(run, state, player);
			say(player, job(run, player), BRIEFLY);
		}
	}

	/** Set down in the gallery, with what the level hands out. */
	private static void ready(GameRun run, State state, ServerPlayer player) {
		setDown(run, puzzle(state.level), player);
		outfit(state, player);
	}

	/** What the level hands out, and nothing kept from the last one; what is the player's own stays, where a match lets it in. */
	private static void outfit(State state, ServerPlayer player) {
		Puzzles.takeBack(player);
		Puzzles.Outfit outfit = puzzle(state.level).outfit();
		if (outfit != null && !state.solved) outfit.hand(player);
	}

	private static void setDown(GameRun run, Puzzles.Puzzle puzzle, ServerPlayer player) {
		BlockPos stand = room(run).at(puzzle.stand()[0], 0, puzzle.stand()[1]);
		player.teleportTo(run.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, java.util.Set.of(), 180F, 0F, true);
	}

	private void solved(GameRun run, State state) {
		state.solved = true;
		run.data().putBoolean(SOLVED, true);
		for (ServerPlayer player : run.players()) {
			run.solve(player, state.level);
			player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1F, 1F);
			say(player, job(run, player), BRIEFLY);
		}
		if (!run.alone() && state.level >= levels()) run.winTogether("every room's job done by a golem");
	}

	// --- The foreman ---

	private GameRun.Guide foreman(GameRun run) {
		return run.guide(FOREMAN, "minecraft:villager", room(run).at(1, 0, 7), 180F, player -> {
			state(run).asked.add(player.getUUID());
			talk(run, state(run), player);
		});
	}

	/** What the foreman says when clicked, and only then: the job, or well done. */
	private void talk(GameRun run, State state, ServerPlayer player) {
		GameRun.Guide foreman = state.foreman;
		if (foreman == null || !foreman.here()) return;
		Puzzles.Puzzle puzzle = puzzle(state.level);
		if (state.solved) {
			boolean last = state.level >= levels();
			String text = "Solved: " + puzzle.name() + ". Your golem did all of it."
				+ (last ? " That was the last room. You can write a program for anything a golem can do now." : " Next: " + puzzle(state.level + 1).name() + ".");
			List<String> choices = last ? List.of("Levels", "Leave") : List.of("Next level", "Stay a while", "Leave");
			foreman.say(player, text, choices, (who, choice) -> {
				String picked = choices.get(choice);
				switch (picked) {
					case "Next level" -> start(run, state.level + 1);
					case "Levels" -> levels(run, who);
					case "Leave" -> leave(who);
					default -> { }
				}
			});
			return;
		}
		int shown = state.hintsShown.getOrDefault(player.getUUID(), 0);
		String text = "Level " + state.level + ": " + puzzle.name() + ".\n" + puzzle.task();
		List<String> choices = new ArrayList<>();
		choices.add(shown == 0 ? "A hint" : shown < puzzle.hints().size() ? "Another hint" : "The answer again");
		choices.add("Start over");
		choices.add("Levels");
		choices.add("Leave");
		foreman.say(player, text, choices, (who, choice) -> {
			switch (choice) {
				case 0 -> hint(run, state, who);
				case 1 -> start(run, state.level);
				case 2 -> levels(run, who);
				case 3 -> leave(who);
				default -> { }
			}
		});
	}

	/** The next hint, the last of which is a program that does it. */
	private void hint(GameRun run, State state, ServerPlayer player) {
		GameRun.Guide foreman = state.foreman;
		if (foreman == null) return;
		List<String> hints = puzzle(state.level).hints();
		int shown = Math.min(state.hintsShown.getOrDefault(player.getUUID(), 0) + 1, hints.size());
		state.hintsShown.put(player.getUUID(), shown);
		List<String> choices = shown < hints.size() ? List.of("Another hint", "Thanks") : List.of("Thanks");
		foreman.say(player, hints.get(shown - 1), choices, (who, choice) -> {
			if (choice == 0 && shown < hints.size()) hint(run, state, who);
		});
	}

	/** Every level this player may start: each one solved, and the one after. */
	private void levels(GameRun run, ServerPlayer player) {
		State state = state(run);
		GameRun.Guide foreman = state.foreman;
		if (foreman == null) return;
		int open = Math.min(run.solved(player) + 1, levels());
		List<String> choices = new ArrayList<>();
		for (int level = 1; level <= open; level++) choices.add(levelName(level));
		foreman.say(player, "Which room? You've solved " + run.solved(player) + " of " + levels() + ".", choices,
			(who, choice) -> start(run, choice + 1));
	}

	private static void leave(ServerPlayer player) {
		player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "pvp leave");
	}
}
