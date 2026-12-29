package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.pandorical.program.Draft;
import justfatlard.pandorical.program.Program;
import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentDef;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

/**
 * A player's programs on a screen, opened from one of their golems: a chip for each across the top,
 * Sort first, and the chosen one below, two ways. As blocks, a row a step with its verb and fields;
 * as text, a line a step. Both edit one {@link Draft}, so a switch between them loses nothing.
 *
 * <p>Save keeps the program in the player's library, and every golem of theirs running it takes the
 * new text; Run gives it to the golem the screen was opened from. Sort can be read and copied, never
 * changed; under its steps is what golems are told to {@link LeftAlone leave alone}. Edits to several programs are held until the screen closes, so moving between them loses
 * nothing either.
 *
 * <p>Typing changes the draft without drawing the screen again, which would take the keyboard away
 * mid-word; only the marks on bad lines and the line of problems follow it. Save refuses a program
 * that does not parse, so a golem never runs half of what was being typed.
 */
public final class ProgramScreen {
	private ProgramScreen() {}

	static final String TYPE = Main.MOD_ID + ":program";

	/** Wide enough for "nearest copper_chest" whole in a step's place box beside its point button, and narrow enough for an 854 by 480 window at GUI scale 2. */
	private static final int WIDTH = 370;
	private static final int PAD = 6;
	private static final int ROW = 22;
	private static final int BUTTON = 18;
	private static final int CHIP = 15;
	private static final int INNER = WIDTH - 2 * PAD;
	/** The width of a row inside the list, leaving room for its scrollbar. */
	private static final int LINE = INNER - 8;
	private static final int NAME_LENGTH = 24;
	/** A line in the text view takes a whole program pasted in as one line, steps between {@code ;}. */
	private static final String PASTE_LENGTH = "8192";
	/** The width of the button at the end of a place box that points at a block for it. */
	private static final int POINT = 14;
	/** Who and where to share a program with, three rows of six of them at most. */
	private static final int MOST_CHOICES = 18;
	/** How long pointing waits for a click before giving up. */
	private static final int POINT_TICKS = 60 * 20;

	private static final String INK = "#FF404040";
	private static final String FAINT = "#FF707070";
	private static final String BAD = "#FFB02020";
	private static final String GOOD = "#00000000";
	private static final String COPPER = "#B4684D";

	/** The colour down the edge of a step, by what kind of thing it does. */
	private static final Map<String, String> ACCENT = Map.ofEntries(
		Map.entry("take", "#4A90D9"), Map.entry("put", "#4A90D9"), Map.entry("give", "#4A90D9"), Map.entry("trade", "#4A90D9"), Map.entry("sort", "#4A90D9"), Map.entry("throw", "#4A90D9"), Map.entry("pick up", "#4A90D9"),
		Map.entry("use on", "#D94A4A"),
		Map.entry("use", "#D94A4A"), Map.entry("attack", "#D94A4A"),
		Map.entry("break", "#B07A3A"), Map.entry("place", "#B07A3A"), Map.entry("place on", "#B07A3A"),
		Map.entry("walk", "#5AAA5A"), Map.entry("sail", "#5AAA5A"), Map.entry("look", "#5AAA5A"), Map.entry("wait", "#8A8A8A"), Map.entry("statue", "#8A8A8A"),
		Map.entry("repeat", "#9A5AD9"), Map.entry("if", "#9A5AD9"), Map.entry("else", "#9A5AD9"), Map.entry("end", "#9A5AD9"),
		Map.entry("when", "#C8A020"), Map.entry("while", "#C8A020"),
		Map.entry("on click", "#3AA8A8"), Map.entry("on horn", "#3AA8A8"), Map.entry("ask", "#3AA8A8"), Map.entry("show", "#3AA8A8"), Map.entry("choice", "#3AA8A8"), Map.entry("say", "#3AA8A8"));

	/** A verb's own words, a darker shade of its accent: the accent itself is too light to read on the panel. */
	private static final Map<String, String> INKS = Map.ofEntries(
		Map.entry("take", "#FF2A5FA0"), Map.entry("put", "#FF2A5FA0"), Map.entry("give", "#FF2A5FA0"), Map.entry("trade", "#FF2A5FA0"), Map.entry("sort", "#FF2A5FA0"), Map.entry("throw", "#FF2A5FA0"), Map.entry("pick up", "#FF2A5FA0"),
		Map.entry("use on", "#FFA02828"),
		Map.entry("use", "#FFA02828"), Map.entry("attack", "#FFA02828"),
		Map.entry("break", "#FF7A5020"), Map.entry("place", "#FF7A5020"), Map.entry("place on", "#FF7A5020"),
		Map.entry("walk", "#FF2F7A2F"), Map.entry("sail", "#FF2F7A2F"), Map.entry("look", "#FF2F7A2F"), Map.entry("wait", "#FF555555"), Map.entry("statue", "#FF555555"),
		Map.entry("repeat", "#FF6A2FA0"), Map.entry("if", "#FF6A2FA0"), Map.entry("else", "#FF6A2FA0"), Map.entry("end", "#FF6A2FA0"),
		Map.entry("when", "#FF8A6A00"), Map.entry("while", "#FF8A6A00"),
		Map.entry("on click", "#FF1F6F6F"), Map.entry("on horn", "#FF1F6F6F"), Map.entry("ask", "#FF1F6F6F"), Map.entry("show", "#FF1F6F6F"), Map.entry("choice", "#FF1F6F6F"), Map.entry("say", "#FF1F6F6F"));

	/** Every verb a step can show without a colour and an ink of its own; none, or the screen draws it in grey. */
	static java.util.Set<String> uncoloured(java.util.Collection<String> verbs) {
		java.util.Set<String> missing = new java.util.TreeSet<>();
		for (String verb : verbs) if (!ACCENT.containsKey(verb) || !INKS.containsKey(verb)) missing.add(verb);
		return missing;
	}

	private enum View { BLOCKS, TEXT }

	/** One program as it is being edited: what is saved of it, if anything yet, and the edits. */
	private static final class Working {
		final UUID id;
		Library.@Nullable Saved saved;
		/** Set for a program on the server's shelf: read, run and copied here, never changed. */
		Shelf.@Nullable Shared shared;
		Draft draft;
		String name;
		@Nullable DyeColor colour;
		/**
		 * Where the next step goes, as a line index, inside the repeat or if last added; -1 for the bottom.
		 * Set by adding a repeat or an if, moved past its end by the end button, and back to the bottom by
		 * anything that moves lines about, which would leave it pointing somewhere else.
		 */
		int cursor = -1;
		/** Lines being typed with a {@code ;} in them, by their place: several steps, but not until the typing is done. */
		final TreeMap<Integer, String> typing = new TreeMap<>();

		Working(UUID id, Library.@Nullable Saved saved, String name, @Nullable DyeColor colour, String text) {
			this.id = id;
			this.saved = saved;
			this.name = name;
			this.colour = colour;
			this.draft = new Draft(text);
		}

		/** What a box says now; false while it is several steps still being typed. A whole program pasted in grows it by more than a letter. */
		boolean typed(int line, String text) {
			if (line < 0 || line >= this.draft.lines().size()) return true;
			String before = this.typing.getOrDefault(line, this.draft.lines().get(line));
			this.typing.remove(line);
			if (!text.contains(";")) {
				this.draft.set(line, text);
				return true;
			}
			this.typing.put(line, text);
			return text.length() > before.length() + 1;
		}

		/** Makes the lines typed with a {@code ;} the steps they are. A line that was at this place is at the one returned. */
		int settle(int line) {
			int at = line;
			for (Map.Entry<Integer, String> typed : this.typing.descendingMap().entrySet()) {
				int size = this.draft.lines().size();
				this.draft.set(typed.getKey(), typed.getValue());
				if (typed.getKey() < line) at += this.draft.lines().size() - size;
			}
			this.typing.clear();
			return at;
		}

		static Working of(Library.Saved saved) {
			return new Working(saved.id(), saved, saved.name(), saved.colour(), saved.text());
		}

		static Working of(Shelf.Shared shared) {
			Working working = new Working(shared.id(), null, shared.name(), shared.colour(), shared.text());
			working.shared = shared;
			return working;
		}

		boolean isSort() {
			return Library.SORT_ID.equals(this.id);
		}

		/** Sort, or one on the server's shelf: neither is the player's to change. */
		boolean fixed() {
			return this.isSort() || this.shared != null;
		}

		/** Unsaved work of the player's own: not Sort or a shelf one, which are never saved here. */
		boolean unsaved() {
			return !this.fixed() && this.saved == null;
		}

		boolean changed() {
			return this.saved == null || !this.name.equals(this.saved.name()) || this.colour != this.saved.colour()
				|| !this.draft.text().equals(new Draft(this.saved.text()).text());
		}
	}

	private static final class Editing {
		final UUID golem;
		/** Every program touched since the screen opened, and new ones not yet saved, in order made. */
		final Map<UUID, Working> working = new LinkedHashMap<>();
		UUID selected;
		View view = View.BLOCKS;
		int scroll;
		boolean confirmingDelete;
		/** The chips show the server's shelf instead of the player's own programs. */
		boolean shelf;
		/** The palette's place shows who and where to share the program with. */
		boolean sharing;
		/** The palette's place shows the ways to write the block just pointed at. */
		@Nullable Captured captured;
		@Nullable String said;
		@Nullable String screenId;

		Editing(UUID golem, UUID selected) {
			this.golem = golem;
			this.selected = selected;
		}
	}

	private static final Map<UUID, Editing> EDITING = new ConcurrentHashMap<>();

	/** A place box waiting for its block to be clicked, with the screen's edits set aside until it reopens. */
	private record Pointing(Editing editing, UUID program, int line, int field, long until) {}

	/** A block pointed at, and every way to write it in the box it was pointed at for. */
	private record Captured(UUID program, int line, int field, List<Capture.Choice> choices) {}

	private static final Map<UUID, Pointing> POINTING = new ConcurrentHashMap<>();

	/** Edits left after pointing from too far from the golem to reopen on it: picked up when its screen opens next. */
	private static final Map<UUID, Editing> PARKED = new ConcurrentHashMap<>();

	static void register() {
		ScreenApi screens = PandoricalApi.screens();
		screens.onActionFallback(TYPE, ProgramScreen::pressed);
		screens.onClose(TYPE, player -> EDITING.remove(player.getUUID()));
		// A screen and a pointing end with the player's connection; everything ends with the world, since
		// singleplayer starts the next one in the same JVM, under the same player.
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			EDITING.remove(handler.getPlayer().getUUID());
			POINTING.remove(handler.getPlayer().getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			EDITING.clear();
			POINTING.clear();
			PARKED.clear();
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
			player instanceof ServerPlayer server && POINTING.containsKey(server.getUUID()) ? pointed(server, hit.getBlockPos(), hit.getDirection()) : InteractionResult.PASS);
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
			player instanceof ServerPlayer server && POINTING.containsKey(server.getUUID()) ? pointed(server, pos, direction) : InteractionResult.PASS);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Map.Entry<UUID, Pointing> entry : POINTING.entrySet()) {
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
				Pointing pointing = entry.getValue();
				if (player == null) {
					POINTING.remove(entry.getKey());
				} else if (player.isShiftKeyDown() && server.overworld().getGameTime() > pointing.until() - POINT_TICKS + 20
						|| server.overworld().getGameTime() > pointing.until()) {
					POINTING.remove(entry.getKey());
					reopen(player, pointing, player.isShiftKeyDown() ? "Kept as it was" : "Pointing ran out: kept as it was");
				} else if (server.overworld().getGameTime() % 20 == 0) {
					player.sendOverlayMessage(Component.literal("Right-click the block for this step. Sneak to keep it as it is."));
				}
			}
		});
	}

	/** Whether the next block this player clicks goes into a place box rather than being used. */
	public static boolean pointing(ServerPlayer player) {
		return POINTING.containsKey(player.getUUID()) || Marking.marking(player);
	}

	/** The golem whose list of what is left alone is on this player's screen; null when it is not. */
	static @Nullable CopperGolem listingLeftAlone(ServerPlayer player) {
		Editing editing = EDITING.get(player.getUUID());
		return editing == null || !Library.SORT_ID.equals(editing.selected) ? null : golem(player, editing);
	}

	/** The lines of the program on this player's screen, as edited. */
	public static List<String> lines(ServerPlayer player) {
		Editing editing = EDITING.get(player.getUUID());
		return editing == null ? List.of() : List.copyOf(selected(player, editing).draft.lines());
	}

	/** Whether this player's client can show the screen; the command is the way in for the rest. */
	public static boolean canShow(ServerPlayer player) {
		return PandoricalApi.isAvailable(player);
	}

	/** Opens {@code player}'s programs from {@code golem}, theirs, with the one it runs chosen, or as left when pointing from afar. */
	public static void open(ServerPlayer player, CopperGolem golem) {
		Editing parked = PARKED.remove(player.getUUID());
		EDITING.put(player.getUUID(), parked != null && parked.golem.equals(golem.getUUID()) ? parked : new Editing(golem.getUUID(), Programs.idOf(golem)));
		show(player);
	}

	/** The block clicked while pointing goes into the place box, and the screen opens again on it with the other ways to write it. */
	private static InteractionResult pointed(ServerPlayer player, BlockPos clicked, Direction face) {
		Pointing pointing = POINTING.remove(player.getUUID());
		if (pointing == null) return InteractionResult.PASS;
		Working working = pointing.editing().working.get(pointing.program());
		Draft.Shape shape = working == null || pointing.line() < 0 || pointing.line() >= working.draft.lines().size() ? null : Draft.shape(working.draft.lines().get(pointing.line()));
		if (shape == null) {
			reopen(player, pointing, "That step is gone");
			return InteractionResult.SUCCESS;
		}
		ServerLevel level = (ServerLevel) player.level();
		// Placing goes against the face clicked, as it does from the hand: the block clicked is in the way of it.
		BlockPos pos = shape.verb().equals("place") && !level.getBlockState(clicked).canBeReplaced() ? clicked.relative(face) : clicked;
		CopperGolem golem = level.getEntity(pointing.editing().golem) instanceof CopperGolem there ? there : null;
		List<Capture.Choice> choices = Capture.of(level, golem, shape.verb(), pos);
		Capture.Choice first = Capture.first(choices);
		working.draft.setField(pointing.line(), pointing.field(), first.text());
		pointing.editing().captured = choices.size() < 2 ? null : new Captured(pointing.program(), pointing.line(), pointing.field(), choices);
		reopen(player, pointing, first == choices.getFirst() || choices.size() < 2 ? "Took " + first.label() : "Took " + first.label() + ": nearest would not find it from here");
		return InteractionResult.SUCCESS;
	}

	private static void reopen(ServerPlayer player, Pointing pointing, String said) {
		reopen(player, pointing.editing(), pointing.program(), said, "Go back to the golem and open its programs to save it.");
	}

	private static void reopen(ServerPlayer player, Editing editing, UUID program, String said, String fromAfar) {
		editing.selected = program;
		editing.said = said;
		editing.screenId = null;
		if (golem(player, editing) == null) {
			PARKED.put(player.getUUID(), editing);
			player.sendSystemMessage(Component.literal(said + ". " + fromAfar));
			return;
		}
		EDITING.put(player.getUUID(), editing);
		show(player);
	}

	/** Opens again after a recording, on the program it made, for the recording to be a start on writing it. */
	static void recorded(ServerPlayer player, CopperGolem golem, Library.Saved program) {
		if (!canShow(player)) return;
		Editing editing = new Editing(golem.getUUID(), program.id());
		editing.said = "Recorded";
		EDITING.put(player.getUUID(), editing);
		show(player);
	}

	/** The programs shown as chips: Sort, the player's own, then new ones not yet saved. */
	private static List<Working> chips(ServerPlayer player, Editing editing) {
		List<Working> chips = new ArrayList<>();
		if (editing.shelf) {
			for (Shelf.Shared shared : Shelf.all(player.level().getServer())) chips.add(working(player, editing, shared.id()));
			return chips;
		}
		for (Library.Saved saved : Library.all(player)) chips.add(working(player, editing, saved.id()));
		for (Working working : editing.working.values()) {
			if (!working.fixed() && (working.saved == null || Library.find(player, working.id) == null)) {
				if (!chips.contains(working)) chips.add(working);
			}
		}
		return chips;
	}

	/** The program of {@code id} as being edited, starting its edits from the saved one. */
	private static @Nullable Working working(ServerPlayer player, Editing editing, UUID id) {
		Working working = editing.working.get(id);
		if (working != null) return working;
		Library.Saved saved = Library.find(player, id);
		Shelf.Shared shared = saved == null ? Shelf.find(player.level().getServer(), id) : null;
		if (saved == null && shared == null) return null;
		working = saved != null ? Working.of(saved) : Working.of(shared);
		editing.working.put(id, working);
		return working;
	}

	private static Working selected(ServerPlayer player, Editing editing) {
		Working working = working(player, editing, editing.selected);
		if (working != null) return working;
		editing.selected = Library.SORT_ID;
		return working(player, editing, Library.SORT_ID);
	}

	private static void show(ServerPlayer player) {
		Editing editing = EDITING.get(player.getUUID());
		CopperGolem golem = editing == null ? null : golem(player, editing);
		if (editing == null || golem == null) return;
		Working current = selected(player, editing);
		boolean readOnly = current.fixed();
		List<String> lines = current.draft.lines();
		Set<Integer> bad = current.draft.badLines();
		List<Integer> depths = current.draft.depths();

		List<ComponentBuilder> over = new ArrayList<>();
		int y = PAD;

		// The chips: a program each, coloured, and a + for another while there is room.
		List<Working> chips = chips(player, editing);
		boolean room = ownCount(player, editing) < Library.most(player.level().getServer());
		int perRow = INNER / (CHIP + 2);
		boolean adds = room && !editing.shelf;
		int count = chips.size() + (adds ? 1 : 0) + 1;
		UUID running = Programs.idOf(golem);
		for (int i = 0; i < count; i++) {
			int x = PAD + (i % perRow) * (CHIP + 2);
			int chipY = y + (i / perRow) * (CHIP + 3);
			if (i == count - 1) {
				over.add(button("shelf", x, chipY, CHIP, CHIP, editing.shelf ? "←" : "≡",
					editing.shelf ? "Back to your programs" : "Programs shared on the server, for anyone to run or copy"));
				continue;
			}
			if (i == chips.size()) {
				over.add(button("new", x, chipY, CHIP, CHIP, "+", "A new program"));
				continue;
			}
			Working chip = chips.get(i);
			String tip = chip.name + (chip.shared != null ? ", by " + chip.shared.authorName() : "") + (chip.id.equals(running) ? " (this golem runs it)" : "")
				+ (chip.changed() && !chip.fixed() ? " (not saved)" : "");
			ComponentBuilder button = button("pick:" + chip.id, x, chipY, CHIP, CHIP, initial(chip.name), tip)
				.prop(ComponentType.PROP_ACCENT, hex(chip.colour));
			if (chip.id.equals(editing.selected)) button.prop(ComponentType.PROP_STYLE, "pressed");
			else if (chip.id.equals(running)) button.prop(ComponentType.PROP_STYLE, "accepted");
			over.add(button);
		}
		y += ((count + perRow - 1) / perRow) * (CHIP + 3) + 2;

		// The chosen program's name, colour, and what can be done to it as a whole.
		over.add(input("name", PAD, y + 1, 96, current.name, !readOnly).prop(ComponentType.PROP_MAX_LENGTH, String.valueOf(NAME_LENGTH)));
		over.add(button("colour", PAD + 99, y, 18, BUTTON, "■", readOnly ? (current.shared != null ? "Shared by " + current.shared.authorName() : "Sort wears plain copper")
				: "Its colour, on the knob of its golems' rods: " + (current.colour == null ? "copper" : current.colour.getSerializedName().replace('_', ' ')) + ". Click for the next")
			.prop(ComponentType.PROP_ACCENT, hex(current.colour)).prop(ComponentType.PROP_ENABLED, String.valueOf(!readOnly)));
		over.add(button("copy", PAD + 120, y, 34, BUTTON, "Copy", room ? "A new program, the same as this one" : "Your programs are full")
			.prop(ComponentType.PROP_ENABLED, String.valueOf(room)));
		boolean removable = current.shared != null && Shelf.mayRemove(player, current.shared);
		over.add(button("delete", PAD + 157, y, 46, BUTTON, editing.confirmingDelete ? "Sure?" : current.shared != null ? "Remove" : "Delete",
				current.shared != null ? (removable ? editing.confirmingDelete ? "Click again to take it off the server" : "Take it off the server" : "Only who shared it, or an operator, takes it off")
				: readOnly ? "Sort is built in" : editing.confirmingDelete ? "Click again to delete it for good" : "Delete this program")
			.prop(ComponentType.PROP_ENABLED, String.valueOf(!readOnly || removable)));
		ComponentBuilder share = button("share", PAD + 206, y, 40, BUTTON, "Share", "Give a copy to another player, put it on the server for everyone, or copy it as text");
		over.add(editing.sharing ? share.prop(ComponentType.PROP_STYLE, "pressed") : share);
		over.add(tab("view:blocks", WIDTH - PAD - 92, y, 48, "Blocks", editing.view == View.BLOCKS));
		over.add(tab("view:text", WIDTH - PAD - 42, y, 42, "Text", editing.view == View.TEXT));
		y += BUTTON + 4;

		// The list has what room the window leaves it: under it stand the verbs or whatever is in their place, the problem line and the bottom buttons.
		Captured captured = editing.captured != null && editing.captured.program().equals(current.id) ? editing.captured : null;
		int choosing = captured != null ? (captured.choices().size() + 2) / 2 : editing.sharing ? rowsOfSix(Math.min(MOST_CHOICES, player.level().getServer().getPlayerList().getPlayers().size() + 2))
			: readOnly || editing.view == View.TEXT ? 1 : rowsOfSix(offered().size());
		int below = 4 + choosing * (BUTTON + 2) + 2 + 12 + BUTTON + PAD;
		int rows = Math.clamp((PandoricalApi.screens().viewport(player).height() - y - below) / ROW, 1, 8);
		List<ComponentDef> rowDefs = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			List<ComponentBuilder> parts = editing.view == View.BLOCKS ? block(i, lines.get(i), depths.get(i), bad.contains(i), readOnly) : textLine(i, lines.get(i), bad.contains(i), readOnly);
			for (ComponentBuilder part : parts) rowDefs.add(part.build());
		}
		if (editing.view == View.BLOCKS && current.cursor >= 0 && !readOnly) {
			int depth = current.cursor < depths.size() ? depths.get(current.cursor) + 1 : 1;
			int indent = 6 + 10 * Math.min(depth, 4);
			rowDefs.add(new ComponentBuilder("cursor", ComponentType.PANEL).bounds(indent, Math.max(0, current.cursor * ROW - 1), LINE - 50 - indent, 2)
				.prop(ComponentType.PROP_BACKGROUND, COPPER).prop(ComponentType.PROP_BORDER, "flat")
				.prop(ComponentType.PROP_BORDER_COLOR, COPPER).build());
		}
		List<LeftAlone.Entry> leftAlone = current.isSort() ? LeftAlone.of((ServerLevel) golem.level(), golem) : List.of();
		if (current.isSort()) leftAlone(rowDefs, lines.size(), leftAlone, player, golem);
		int listY = y;
		y += rows * ROW + 4;

		if (captured != null) {
			// Two to a row: an id and the word nearest are too long for six.
			int w = (INNER - 2) / 2;
			Draft.Shape shape = Draft.shape(lines.get(captured.line()));
			String now = shape == null ? "" : shape.fields().get(captured.field());
			for (int i = 0; i <= captured.choices().size(); i++) {
				Capture.Choice choice = i < captured.choices().size() ? captured.choices().get(i) : null;
				ComponentBuilder button = button(choice == null ? "chosen" : "as:" + i, PAD + (i % 2) * (w + 2), y + (i / 2) * (BUTTON + 2), w, BUTTON,
					choice == null ? "Done" : choice.label(), choice == null ? "Back to the steps" : choice.tip());
				over.add(choice != null && choice.text().equals(now) ? button.prop(ComponentType.PROP_STYLE, "pressed") : button);
			}
			y += choosing * (BUTTON + 2);
		} else if (editing.sharing) {
			// Rows of six, as the verbs: copy as text, the server, everyone else on, and back.
			int perRow2 = 6;
			int w = (INNER - 2 * (perRow2 - 1)) / perRow2;
			List<ComponentBuilder> choices = new ArrayList<>();
			choices.add(button("text-out", 0, 0, w, BUTTON, "As text", "Its steps on one line, to copy from chat: paste them into a line of the text view, or anywhere outside the game"));
			boolean publishable = !current.fixed() && current.saved != null && !current.changed();
			choices.add(button("publish", 0, 0, w, BUTTON, "Server", current.fixed() ? "Only your own programs go on the server"
					: publishable ? "Put it on the server, for anyone to run or copy whenever they like" : "Save it first")
				.prop(ComponentType.PROP_ENABLED, String.valueOf(publishable)));
			for (ServerPlayer other : player.level().getServer().getPlayerList().getPlayers()) {
				if (other == player || choices.size() >= MOST_CHOICES - 1) continue;
				String name = other.getGameProfile().name();
				choices.add(button("give:" + other.getUUID(), 0, 0, w, BUTTON, name, "Offer " + name + " a copy, to keep or turn down"));
			}
			choices.add(button("share", 0, 0, w, BUTTON, "Back", "Back to the steps"));
			for (int i = 0; i < choices.size(); i++) {
				over.add(choices.get(i).bounds(PAD + (i % perRow2) * (w + 2), y + (i / perRow2) * (BUTTON + 2), w, BUTTON));
			}
			y += rowsOfSix(choices.size()) * (BUTTON + 2);
		} else if (current.isSort()) {
			over.add(button("leave:chest", PAD, y, 50, BUTTON, "A chest", "Leave a chest alone: the screen closes, and you right-click it. Golems then neither take from it nor put in it. Sneak to cancel"));
			over.add(button("leave:area", PAD + 52, y, 50, BUTTON, "An area", "Leave an area alone, its chests and what lies on its floor: the screen closes, and you right-click two opposite corners, one at the bottom and one at the top. Sneak to cancel"));
			over.add(text("readonly", PAD + 108, y + 5, "Built in: copy it to change its steps.", FAINT));
			y += BUTTON + 2;
		} else if (readOnly) {
			over.add(text("readonly", PAD, y + 4, "Shared by " + current.shared.authorName() + ": copy it to make one you can change.", FAINT));
			y += BUTTON + 2;
		} else if (editing.view == View.BLOCKS) {
			// Rows of six: any more to a row and "repeat" or "place on" no longer fits its button.
			int perVerbRow = 6;
			int w = (INNER - 2 * (perVerbRow - 1)) / perVerbRow;
			List<String> verbs = offered();
			for (int i = 0; i < verbs.size(); i++) {
				String verb = verbs.get(i);
				var add = button("add:" + verb, PAD + (i % perVerbRow) * (w + 2), y + (i / perVerbRow) * (BUTTON + 2), w, BUTTON, verb, hint(verb));
				// A verb with no colour of its own gets the plain button, never a null one.
				if (ACCENT.containsKey(verb)) add.prop(ComponentType.PROP_ACCENT, ACCENT.get(verb));
				over.add(add);
			}
			y += rowsOfSix(verbs.size()) * (BUTTON + 2);
		} else {
			over.add(button("add:line", PAD, y, 60, BUTTON, "+ Line", "Add an empty line at the end"));
			y += BUTTON + 2;
		}
		y += 2;

		over.add(text("problems", PAD, y, problems(current), BAD).prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(INNER)).prop(ComponentType.PROP_MAX_LINES, "1"));
		over.add(text("said", PAD, y, said(editing, current, golem), FAINT).prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(INNER)).prop(ComponentType.PROP_MAX_LINES, "1"));
		y += 12;

		boolean runs = current.id.equals(running) && !current.changed();
		over.add(button("save", PAD, y, 44, BUTTON, "Save", readOnly ? "Sort is built in" : "Keep it, and update every golem of yours running it")
			.prop(ComponentType.PROP_STYLE, "accepted").prop(ComponentType.PROP_ENABLED, String.valueOf(!readOnly)));
		over.add(button("run", PAD + 48, y, 56, BUTTON, runs ? "Running" : "Run this", runs ? "This golem runs it" : "Save it if need be, and give it to this golem")
			.prop(ComponentType.PROP_ENABLED, String.valueOf(!runs)).prop(ComponentType.PROP_ACCENT, hex(current.colour)));
		over.add(button("record", PAD + 108, y, 50, BUTTON, "Record", "Become the golem and show it what to do: what you do is a new program. What is not saved here is lost"));
		over.add(button("statue", PAD + 162, y, 50, BUTTON, "Statue", "Turn it into a statue to carry, with the program it runs and what it holds. Placed, it wakes and runs it from there"));
		over.add(button("close", WIDTH - PAD - 50, y, 50, BUTTON, "Close", "Close; what is not saved is lost"));
		y += BUTTON + PAD;

		ScreenBuilder screen = new ScreenBuilder(TYPE).title("Programs").pauseGame(false).size(WIDTH, y);
		screen.panel("dialog", 0, 0, WIDTH, y, Map.of(ComponentType.PROP_BORDER, "beveled"));
		for (ComponentBuilder component : over) screen.component(component);
		int total = Math.max(lines.size(), 1) + (current.isSort() ? 1 + leftAlone.size() : 0);
		screen.scrollPanel("rows", PAD, listY, INNER, rows * ROW, Map.of(
			ComponentType.PROP_ITEM_HEIGHT, String.valueOf(ROW),
			ComponentType.PROP_VISIBLE_ITEMS, String.valueOf(rows),
			ComponentType.PROP_TOTAL_ITEMS, String.valueOf(total),
			ComponentType.PROP_SHOW_SCROLLBAR, String.valueOf(total > rows),
			ComponentType.PROP_SCROLL_OFFSET, String.valueOf(Math.max(0, Math.min(editing.scroll, total - rows))),
			ComponentType.PROP_BACKGROUND, "#30000000"), rowDefs);
		editing.screenId = screen.screenId();
		PandoricalApi.screens().open(player, screen.build());
	}

	/** Under Sort's steps, from row {@code at}: a heading, then a row for each thing left alone. */
	private static void leftAlone(List<ComponentDef> rows, int at, List<LeftAlone.Entry> entries, ServerPlayer player, CopperGolem golem) {
		rows.add(text("left-alone", 6, at * ROW + 7, entries.isEmpty() ? "Leave alone: nothing yet, so every chest in reach is sorted" : "Leave alone:", INK).build());
		for (LeftAlone.Entry entry : entries) {
			int y = ++at * ROW;
			boolean may = LeftAlone.mayRemove(player, entry);
			rows.add(text("left:" + entry.id(), 12, y + 7, LeftAlone.describe((ServerLevel) golem.level(), entry, golem), INK)
				.prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(LINE - 32)).prop(ComponentType.PROP_MAX_LINES, "1").build());
			rows.add(button("unleave:" + entry.id(), LINE - 16, y + 2, 15, BUTTON, "✕", may ? "Let golems sort here again. Added by " + entry.makerName()
				: "Added by " + entry.makerName() + ": only they or an operator can remove it").prop(ComponentType.PROP_ENABLED, String.valueOf(may)).build());
		}
	}

	private static int rowsOfSix(int buttons) {
		return (buttons + 5) / 6;
	}

	/** Every verb a step can start with here: sail only where a mod sails ships. A Pandorical without the verb has no {@code sailing()} either, and is not asked. */
	static List<String> offered() {
		List<String> verbs = new ArrayList<>(Draft.VERBS);
		// Pandorical's own list leaves giving out.
		if (!verbs.contains("give")) verbs.add(verbs.indexOf("put") + 1, "give");
		if (verbs.contains("sail") && !PandoricalApi.sailing().available()) verbs.remove("sail");
		return verbs;
	}

	private static String hint(String verb) {
		return switch (verb) {
			case "when", "while" -> "Say when it runs: " + verb + " a block is powered";
			case "give" -> "Inside an on click: hand what it holds to the player who clicked. A take from clicker is the other way round";
			case "use on" -> "Use what it holds on the nearest creature of a kind: shears on a sheep, a bucket on a cow";
			case "pick up" -> "Walk to items lying in reach, or around a place if one is given, and pick them up, as many as its hand holds";
			case "place on" -> "Place what it holds on top of a block, where there is room: a sapling on grass";
			case "sail" -> "Take the helm of the ship it is on, or the nearest docked one, and sail her to a berth by name. Name a berth with /ship-berth name, aboard a docked ship";
			case "repeat" -> "Run the steps between this and its end a number of times";
			case "if" -> "Run the steps between this and its else or end only when something holds: a block is or has something, is grown, full or empty, powered, someone is near, day, raining, hurt; or not";
			case "else" -> "Inside an if: the steps after this run when it does not hold";
			case "end" -> "Where a repeat, an if, an ask, a show, an on click or an on horn ends";
			case "on click" -> "The steps between this and its end run when a player right-clicks it, any player; with an item, only for one holding that. Sneak with an empty hand to open its programs, as ever";
			case "on horn" -> "The steps between this and its end run when a player blows a goat horn it can hear, any player; with a call, only for that one: ponder, sing, seek, feel, admire, call, yearn or dream, or the whole id of one a data pack or a mod adds";
			case "ask" -> "Ask the player who clicked, on a screen: a button for each choice between this and its end";
			case "show" -> "Show the player who clicked a screen written as a data file, data/<namespace>/pandorical/screens/<name>.json; a choice naming a button runs when it is pressed";
			case "choice" -> "Inside an ask: one button, and the steps after it run when it is pressed. Inside a show: the button it names";
			default -> "Add a " + verb + " step at the end";
		};
	}

	/**
	 * A line from the palette, at the cursor. Whatever opens a block comes with its end and puts the cursor
	 * between them, so the steps added next go inside; end, with the cursor inside one, closes it rather
	 * than adding another. A trigger reads first, as it prints first.
	 */
	private static void add(Working current, String verb, String here) {
		Draft draft = current.draft;
		int size = draft.lines().size();
		int at = current.cursor < 0 || current.cursor > size ? size : current.cursor;
		String line = verb.equals("line") ? "" : verb.equals("give") ? "give any to clicker" : Draft.fresh(verb, here);
		if (line.startsWith("when ") || line.startsWith("while ")) {
			draft.insert(0, line);
			if (current.cursor >= 0 && draft.lines().size() > size) current.cursor++;
			return;
		}
		if (verb.equals("end") && current.cursor >= 0 && at < size && draft.lines().get(at).strip().equalsIgnoreCase("end")) {
			current.cursor = at + 1 >= size ? -1 : at + 1;
			return;
		}
		draft.insert(at, line);
		if (draft.lines().size() == size) return;
		if (Draft.opensBlock(verb)) {
			draft.insert(at + 1, "end");
			current.cursor = at + 1;
		} else if (current.cursor >= 0) {
			current.cursor = at + 1;
		}
	}

	/** A step as a block: its verb in its colour, a box per field, and the words between them. */
	private static List<ComponentBuilder> block(int i, String line, int depth, boolean bad, boolean readOnly) {
		List<ComponentBuilder> parts = new ArrayList<>();
		int y = i * ROW;
		Draft.Shape shape = Draft.shape(line);
		parts.add(mark(i, y, bad));
		int end = readOnly ? LINE : LINE - 50;
		if (shape == null) {
			parts.add(input("line:" + i, 6, y + 2, end - 6, line, !readOnly).prop(ComponentType.PROP_MAX_LENGTH, PASTE_LENGTH));
		} else {
			// Lines inside a repeat or an if sit in from it, as far as they are deep, up to four deep.
			int indent = 10 * Math.min(depth, 4);
			parts.add(new ComponentBuilder("verb:" + i, ComponentType.TEXT).bounds(6 + indent, y + 7, 40, 9)
				.prop(ComponentType.PROP_TEXT, shape.verb()).prop(ComponentType.PROP_COLOR, INKS.getOrDefault(shape.verb(), "#FF404040")));
			// Past the longest verb, "place on".
			int x = 48 + indent;
			int room = end - x;
			List<String> fields = shape.fields();
			switch (shape.verb()) {
				case "take", "put", "pick up" -> {
					parts.add(input("f:" + i + ":0", x, y + 2, 74, fields.get(0), !readOnly));
					parts.add(text("join:" + i, x + 78, y + 7, shape.joins().get(0), INK));
					parts.add(input("f:" + i + ":1", x + 104, y + 2, room - 104 - (readOnly ? 0 : POINT), fields.get(1), !readOnly));
				}
				case "give", "trade" -> {
					parts.add(input("f:" + i + ":0", x, y + 2, 74, fields.get(0), !readOnly));
					parts.add(text("join:" + i, x + 78, y + 7, shape.joins().get(0), INK));
					parts.add(input("f:" + i + ":1", x + 104, y + 2, room - 104, fields.get(1), !readOnly));
				}
				case "walk", "look", "sail", "throw", "when", "while", "use on" -> {
					parts.add(text("join:" + i, x, y + 7, shape.joins().get(0), INK));
					int gap = switch (shape.verb()) {
						case "walk", "look", "sail" -> 16;
						case "throw" -> 40;
						default -> 46;
					};
					parts.add(input("f:" + i + ":0", x + gap, y + 2, room - gap - (readOnly || Draft.placeField(shape.verb()) < 0 ? 0 : POINT), fields.get(0), !readOnly));
				}
				case "wait" -> {
					parts.add(input("f:" + i + ":0", x, y + 2, 40, fields.get(0), !readOnly));
					parts.add(text("join:" + i, x + 44, y + 7, "ticks", INK));
				}
				case "sort" -> parts.add(text("join:" + i, x, y + 7, "what it holds", FAINT));
				case "repeat" -> {
					parts.add(input("f:" + i + ":0", x, y + 2, 40, fields.get(0), !readOnly));
					parts.add(text("join:" + i, x + 44, y + 7, "times", INK));
				}
				case "else", "end" -> {}
				default -> parts.add(input("f:" + i + ":0", x, y + 2, room - (readOnly || Draft.placeField(shape.verb()) < 0 ? 0 : POINT), fields.get(0), !readOnly));
			}
			int place = Draft.placeField(shape.verb());
			if (place >= 0 && !readOnly) {
				parts.add(button("point:" + i + ":" + place, x + room - POINT + 1, y + 2, POINT - 1, BUTTON, "◎",
					"Point at the block: the screen closes, and you right-click the block this step means. Then choose how to write it, the nearest of its kind or that exact spot. Sneak to keep it as it is"));
			}
		}
		if (!readOnly) controls(parts, i, y);
		return parts;
	}

	private static List<ComponentBuilder> textLine(int i, String line, boolean bad, boolean readOnly) {
		List<ComponentBuilder> parts = new ArrayList<>();
		int y = i * ROW;
		parts.add(mark(i, y, bad));
		parts.add(input("line:" + i, 6, y + 2, (readOnly ? LINE : LINE - 50) - 6, line, !readOnly).prop(ComponentType.PROP_MAX_LENGTH, PASTE_LENGTH));
		if (!readOnly) controls(parts, i, y);
		return parts;
	}

	private static void controls(List<ComponentBuilder> parts, int i, int y) {
		parts.add(button("up:" + i, LINE - 48, y + 2, 15, BUTTON, "↑", "Move up"));
		parts.add(button("down:" + i, LINE - 32, y + 2, 15, BUTTON, "↓", "Move down"));
		parts.add(button("remove:" + i, LINE - 16, y + 2, 15, BUTTON, "✕", "Remove"));
	}

	/** A bar down the left of a line, red while it does not parse. */
	private static ComponentBuilder mark(int i, int y, boolean bad) {
		return new ComponentBuilder("mark:" + i, ComponentType.PANEL).bounds(0, y + 2, 3, BUTTON)
			.prop(ComponentType.PROP_BACKGROUND, bad ? BAD : GOOD).prop(ComponentType.PROP_BORDER, "flat")
			.prop(ComponentType.PROP_BORDER_COLOR, bad ? BAD : GOOD);
	}

	private static String problems(Working working) {
		List<Program.Problem> problems = working.draft.parse().problems();
		if (problems.isEmpty()) return "";
		return problems.getFirst() + (problems.size() > 1 ? " (and " + (problems.size() - 1) + " more)" : "");
	}

	/** On the problem's own line, so only while there is no problem to say. */
	private static String said(Editing editing, Working current, @Nullable CopperGolem golem) {
		if (!problems(current).isEmpty()) return "";
		if (editing.said != null) return editing.said;
		if (current.changed() && !current.fixed()) return "Not saved";
		String failure = golem == null || !current.id.equals(Programs.idOf(golem)) ? null : Programs.lastFailure(golem);
		return failure == null ? "" : "Went wrong: " + failure;
	}

	private static void pressed(ServerPlayer player, Map<String, String> data) {
		Editing editing = EDITING.get(player.getUUID());
		String id = data.get(ScreenApi.FALLBACK_COMPONENT_ID_KEY);
		if (editing == null || id == null) return;
		CopperGolem golem = golem(player, editing);
		if (golem == null) {
			PandoricalApi.screens().close(player, editing.screenId);
			EDITING.remove(player.getUUID());
			return;
		}
		Working current = selected(player, editing);
		String[] parts = id.split(":");
		editing.said = null;
		if (!parts[0].equals("delete")) editing.confirmingDelete = false;
		Captured captured = editing.captured;
		if (!Set.of("rows", "f", "name", "as").contains(parts[0])) editing.captured = null;
		boolean editable = !current.fixed();
		if (!Set.of("rows", "line", "f", "name").contains(parts[0]) && !current.typing.isEmpty()) {
			int line = current.settle(number(parts.length > 1 ? parts[1] : "", -1));
			if (Set.of("up", "down", "remove", "point").contains(parts[0])) parts[1] = String.valueOf(line);
		}
		switch (parts[0]) {
			case "rows" -> editing.scroll = number(data.get(ComponentType.PROP_SCROLL_OFFSET), editing.scroll);
			case "line" -> {
				if (!editable) return;
				boolean pasted = data.getOrDefault("text", "").contains(";");
				if (!current.typed(number(parts[1], -1), data.getOrDefault("text", ""))) return;
				// A line typed whole may open or end a block, and the cursor would no longer be inside one.
				current.cursor = -1;
				if (pasted) {
					current.settle(-1);
					show(player);
				} else {
					typed(player, editing, current);
				}
			}
			case "f" -> {
				if (!editable) return;
				current.draft.setField(number(parts[1], -1), number(parts[2], -1), data.getOrDefault("text", ""));
				typed(player, editing, current);
			}
			case "name" -> {
				if (!editable) return;
				String name = data.getOrDefault("text", "").strip();
				current.name = name.length() > NAME_LENGTH ? name.substring(0, NAME_LENGTH) : name;
				typed(player, editing, current);
			}
			case "pick" -> {
				try {
					if (working(player, editing, UUID.fromString(parts[1])) != null) editing.selected = UUID.fromString(parts[1]);
				} catch (IllegalArgumentException ignored) {
				}
				editing.scroll = 0;
				show(player);
			}
			case "new", "copy" -> {
				if (ownCount(player, editing) >= Library.most(player.level().getServer())) {
					editing.said = "Your programs are full";
				} else {
					String name = parts[0].equals("new") ? "Program" : current.name + " copy";
					Working made = new Working(UUID.randomUUID(), null, freeName(player, editing, name),
						Library.nextColour(player), parts[0].equals("new") ? "" : current.draft.text());
					editing.working.put(made.id, made);
					editing.selected = made.id;
					editing.scroll = 0;
				}
				show(player);
			}
			case "colour" -> {
				if (!editable) return;
				DyeColor[] colours = DyeColor.values();
				current.colour = current.colour == null ? colours[0] : colours[(current.colour.ordinal() + 1) % colours.length];
				show(player);
			}
			case "delete" -> {
				if (current.shared != null && Shelf.mayRemove(player, current.shared)) {
					if (!editing.confirmingDelete) {
						editing.confirmingDelete = true;
					} else {
						editing.confirmingDelete = false;
						Shelf.remove(player.level().getServer(), current.id);
						editing.working.remove(current.id);
						editing.selected = Library.SORT_ID;
						editing.said = "Taken off the server";
					}
					show(player);
					return;
				}
				if (!editable) return;
				if (!editing.confirmingDelete && current.saved != null) {
					editing.confirmingDelete = true;
				} else {
					editing.confirmingDelete = false;
					Library.delete(player, current.id);
					Programs.deleted(player, current.id);
					editing.working.remove(current.id);
					editing.selected = Library.SORT_ID;
					editing.said = "Deleted";
				}
				show(player);
			}
			case "view" -> {
				editing.view = parts[1].equals("text") ? View.TEXT : View.BLOCKS;
				show(player);
			}
			case "add" -> {
				if (!editable) return;
				add(current, parts[1], ahead(golem));
				int shown = current.cursor < 0 ? current.draft.lines().size() : current.cursor;
				editing.scroll = Math.max(0, shown - 3);
				show(player);
			}
			case "up", "down" -> {
				if (!editable) return;
				current.cursor = -1;
				current.draft.move(number(parts[1], -1), parts[0].equals("up") ? -1 : 1);
				show(player);
			}
			case "remove" -> {
				if (!editable) return;
				current.cursor = -1;
				current.draft.remove(number(parts[1], -1));
				show(player);
			}
			case "save" -> {
				if (editable) save(player, editing, current);
				show(player);
			}
			case "run" -> {
				if (current.fixed() || !current.changed() || save(player, editing, current)) {
					Library.Saved program = current.isSort() ? Library.SORT : current.shared != null ? current.shared.program() : current.saved;
					Programs.Assignment before = Programs.of(golem);
					Programs.assign(golem, program, before == null ? golem.blockPosition() : before.home());
					editing.said = "It runs " + program.name();
				}
				show(player);
			}
			case "statue" -> {
				PandoricalApi.screens().close(player, editing.screenId);
				EDITING.remove(player.getUUID());
				if (!Statues.become((net.minecraft.server.level.ServerLevel) golem.level(), golem)) {
					open(player, golem);
					EDITING.get(player.getUUID()).said = golem.entityTags().contains(Statues.STAYS) ? "The room needs this golem: it can't be a statue"
						: "No room here for a statue: not in water, nor in a block";
					show(player);
				}
			}
			case "record" -> {
				// Closed first: becoming the golem moves the player, and the screen would stay open over it.
				PandoricalApi.screens().close(player, editing.screenId);
				EDITING.remove(player.getUUID());
				if (!Possession.start(player, golem)) {
					open(player, golem);
					EDITING.get(player.getUUID()).said = "Not now: busy";
					show(player);
				}
			}
			case "shelf" -> {
				editing.shelf = !editing.shelf;
				List<Working> shown = chips(player, editing);
				editing.selected = shown.isEmpty() ? Library.SORT_ID : shown.getFirst().id;
				if (editing.shelf && shown.isEmpty()) editing.said = "Nothing shared on the server yet";
				editing.scroll = 0;
				show(player);
			}
			case "share" -> {
				editing.sharing = !editing.sharing;
				show(player);
			}
			case "text-out" -> {
				Program.Parsed parsed = current.draft.parse();
				if (!parsed.ok() || parsed.program().steps().isEmpty()) {
					editing.said = "Fix red lines first";
				} else {
					player.sendSystemMessage(Sharing.copyable(new Library.Saved(current.id, current.name, current.colour, parsed.program().print())));
					editing.said = "In chat: click [copy]";
				}
				show(player);
			}
			case "publish" -> {
				if (!current.fixed() && current.saved != null && !current.changed()) {
					String why = Shelf.publish(player, current.saved);
					editing.said = why == null ? "On the server for everyone" : why;
					editing.sharing = false;
				}
				show(player);
			}
			case "give" -> {
				ServerPlayer other = null;
				try {
					other = player.level().getServer().getPlayerList().getPlayer(UUID.fromString(parts[1]));
				} catch (IllegalArgumentException ignored) {
				}
				Program.Parsed parsed = current.draft.parse();
				if (other == null) {
					editing.said = "They are not on any more";
				} else if (!parsed.ok() || parsed.program().steps().isEmpty()) {
					editing.said = "Fix red lines first";
				} else {
					Sharing.offer(player, other, new Library.Saved(current.id, current.name, current.colour, parsed.program().print()));
					editing.said = "Offered to " + other.getGameProfile().name();
					editing.sharing = false;
				}
				show(player);
			}
			case "point" -> {
				if (!editable) return;
				PandoricalApi.screens().close(player, editing.screenId);
				EDITING.remove(player.getUUID());
				POINTING.put(player.getUUID(), new Pointing(editing, current.id, number(parts[1], -1), number(parts[2], -1),
					player.level().getGameTime() + POINT_TICKS));
				player.sendOverlayMessage(Component.literal("Right-click the block for this step. Sneak to keep it as it is."));
			}
			case "leave" -> {
				if (!current.isSort()) return;
				PandoricalApi.screens().close(player, editing.screenId);
				EDITING.remove(player.getUUID());
				Marking.start(player, golem, parts[1].equals("area"), (marker, said) -> {
					// The step rows come first: scrolled past them, what was just added is in sight.
					editing.scroll = current.draft.lines().size();
					reopen(marker, editing, Library.SORT_ID, said, "Go back to the golem and open its programs to see the list.");
				});
			}
			case "unleave" -> {
				ServerLevel level = (ServerLevel) golem.level();
				LeftAlone.Entry entry = null;
				try {
					entry = LeftAlone.find(level, UUID.fromString(parts[1]));
				} catch (IllegalArgumentException ignored) {
				}
				if (entry != null && LeftAlone.mayRemove(player, entry)) {
					LeftAlone.remove(level, entry.id());
					editing.said = "Golems sort there again";
				}
				show(player);
			}
			case "as" -> {
				int at = number(parts[1], -1);
				if (!editable || captured == null || !captured.program().equals(current.id) || at < 0 || at >= captured.choices().size()) return;
				Capture.Choice choice = captured.choices().get(at);
				current.draft.setField(captured.line(), captured.field(), choice.text());
				editing.said = choice.finds() ? "Took " + choice.label() : "From here that is not the one you clicked";
				show(player);
			}
			case "chosen" -> show(player);
			case "close" -> {
				PandoricalApi.screens().close(player, editing.screenId);
				EDITING.remove(player.getUUID());
			}
			default -> {}
		}
	}

	/** Keeps the program in the library and updates the golems running it; false, with why said, if it cannot. */
	private static boolean save(ServerPlayer player, Editing editing, Working current) {
		Program.Parsed parsed = current.draft.parse();
		if (!parsed.ok()) {
			editing.said = "Fix red lines";
			return false;
		}
		if (parsed.program().steps().isEmpty()) {
			editing.said = "Needs a step";
			return false;
		}
		String name = current.name.isBlank() ? freeName(player, editing, "Program") : current.name;
		Library.Saved saved = new Library.Saved(current.id, name, current.colour, parsed.program().print());
		if (!Library.put(player, saved)) {
			editing.said = "Your programs are full";
			return false;
		}
		Programs.saved(player, saved);
		current.saved = saved;
		current.name = name;
		current.draft = new Draft(saved.text());
		editing.said = "Saved";
		return true;
	}

	/** After a keystroke: only what follows from the text changes, so the box being typed in keeps the keyboard. */
	private static void typed(ServerPlayer player, Editing editing, Working current) {
		if (editing.screenId == null) return;
		Set<Integer> bad = current.draft.badLines();
		List<ComponentUpdate> updates = new ArrayList<>();
		for (int i = 0; i < current.draft.lines().size(); i++) {
			String colour = bad.contains(i) ? BAD : GOOD;
			updates.add(new ComponentUpdate("mark:" + i, Map.of(ComponentType.PROP_BACKGROUND, colour, ComponentType.PROP_BORDER_COLOR, colour)));
		}
		updates.add(new ComponentUpdate("problems", Map.of(ComponentType.PROP_TEXT, problems(current))));
		updates.add(new ComponentUpdate("said", Map.of(ComponentType.PROP_TEXT, said(editing, current, golem(player, editing)))));
		PandoricalApi.screens().update(player, editing.screenId, updates);
	}

	/** The player's own programs, saved or new, as the limit counts them. */
	private static int ownCount(ServerPlayer player, Editing editing) {
		int count = Library.own(player).size();
		for (Working working : editing.working.values()) {
			if (working.unsaved()) count++;
		}
		return count;
	}

	/** A name no saved program and no new one on the screen has. */
	private static String freeName(ServerPlayer player, Editing editing, String name) {
		List<String> used = new ArrayList<>(Library.all(player).stream().map(Library.Saved::name).toList());
		for (Working working : editing.working.values()) used.add(working.name);
		if (!used.contains(name)) return name;
		for (int n = 2; ; n++) {
			if (!used.contains(name + " " + n)) return name + " " + n;
		}
	}

	/** The golem the screen was opened from, while it is still there, still the player's, and near enough to talk to. */
	private static @Nullable CopperGolem golem(ServerPlayer player, Editing editing) {
		if (!(((ServerLevel) player.level()).getEntity(editing.golem) instanceof CopperGolem golem)) return null;
		if (!player.getUUID().equals(Owners.of(golem)) || golem.distanceTo(player) > 16) return null;
		return golem;
	}

	/** Where a new step acts until it is told otherwise: the block in front of the golem. */
	private static String ahead(CopperGolem golem) {
		BlockPos pos = golem.blockPosition().relative(golem.getDirection());
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static String initial(String name) {
		return name.isBlank() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
	}

	/** A colour as an accent: a dye's own, or copper for none. */
	private static String hex(@Nullable DyeColor colour) {
		return colour == null ? COPPER : String.format("#%06X", net.minecraft.util.CommonColors.TEXTURE_TINT_COLORS.pick(colour) & 0xFFFFFF);
	}

	private static int number(@Nullable String word, int otherwise) {
		try {
			return word == null ? otherwise : Integer.parseInt(word);
		} catch (NumberFormatException e) {
			return otherwise;
		}
	}

	private static ComponentBuilder text(String id, int x, int y, String words, String colour) {
		return new ComponentBuilder(id, ComponentType.TEXT).pos(x, y).prop(ComponentType.PROP_TEXT, words).prop(ComponentType.PROP_COLOR, colour);
	}

	private static ComponentBuilder input(String id, int x, int y, int w, String value, boolean editable) {
		return new ComponentBuilder(id, ComponentType.TEXT_INPUT).bounds(x, y, w, BUTTON - 2)
			.prop(ComponentType.PROP_VALUE, value).prop(ComponentType.PROP_MAX_LENGTH, "128")
			.prop(ComponentType.PROP_EDITABLE, String.valueOf(editable));
	}

	private static ComponentBuilder button(String id, int x, int y, int w, int h, String label, String tooltip) {
		return new ComponentBuilder(id, ComponentType.BUTTON).bounds(x, y, w, h)
			.prop(ComponentType.PROP_LABEL, label).prop(ComponentType.PROP_TOOLTIP, tooltip);
	}

	private static ComponentBuilder tab(String id, int x, int y, int w, String label, boolean chosen) {
		ComponentBuilder tab = new ComponentBuilder(id, ComponentType.BUTTON).bounds(x, y, w, BUTTON).prop(ComponentType.PROP_LABEL, label);
		return chosen ? tab.prop(ComponentType.PROP_STYLE, "pressed") : tab;
	}
}
