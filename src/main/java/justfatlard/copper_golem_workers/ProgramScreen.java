package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.copper_golem_workers.program.Draft;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentDef;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import org.jspecify.annotations.Nullable;

/**
 * A golem's program on a screen, two ways: as blocks, a row a step with its verb and fields, and as
 * text, a line a step. Both edit one {@link Draft}, so a switch between them loses nothing, and the
 * text is what is saved.
 *
 * <p>Typing changes the draft without drawing the screen again, which would take the keyboard away
 * mid-word; only the marks on bad lines and the line of problems follow it. Adding, moving and
 * removing steps draw it again. Nothing reaches the golem until Save, and Save refuses a program
 * that does not parse, so a golem never runs half of what was being typed.
 */
public final class ProgramScreen {
	private ProgramScreen() {}

	static final String TYPE = Main.MOD_ID + ":program";

	private static final int WIDTH = 316;
	private static final int PAD = 6;
	private static final int ROW = 22;
	private static final int ROWS = 5;
	private static final int BUTTON = 18;
	private static final int INNER = WIDTH - 2 * PAD;
	/** The width of a row inside the list, leaving room for its scrollbar. */
	private static final int LINE = INNER - 8;

	private static final String INK = "#FF404040";
	private static final String FAINT = "#FF707070";
	private static final String BAD = "#FFB02020";
	private static final String GOOD = "#00000000";

	/** The colour down the edge of a step, by what kind of thing it does. */
	private static final Map<String, String> ACCENT = Map.ofEntries(
		Map.entry("take", "#4A90D9"), Map.entry("put", "#4A90D9"), Map.entry("sort", "#4A90D9"),
		Map.entry("press", "#D94A4A"), Map.entry("flip", "#D94A4A"),
		Map.entry("break", "#B07A3A"), Map.entry("place", "#B07A3A"),
		Map.entry("walk", "#5AAA5A"), Map.entry("wait", "#8A8A8A"),
		Map.entry("when", "#C8A020"), Map.entry("while", "#C8A020"));

	private enum View { BLOCKS, TEXT }

	private static final class Editing {
		final UUID golem;
		final Draft draft;
		final String saved;
		View view = View.BLOCKS;
		int scroll;
		@Nullable String said;
		@Nullable String screenId;

		Editing(UUID golem, String saved) {
			this.golem = golem;
			this.saved = saved;
			this.draft = new Draft(saved);
		}
	}

	private static final Map<UUID, Editing> EDITING = new ConcurrentHashMap<>();

	static void register() {
		ScreenApi screens = PandoricalApi.screens();
		screens.onActionFallback(TYPE, ProgramScreen::pressed);
		screens.onClose(TYPE, player -> EDITING.remove(player.getUUID()));
	}

	/** Whether this player's client can show the screen; the command is the way in for the rest. */
	public static boolean canShow(ServerPlayer player) {
		return PandoricalApi.isAvailable(player);
	}

	/** Opens the program of {@code golem}, which {@code player} owns, for editing. */
	public static void open(ServerPlayer player, CopperGolem golem) {
		Programs.Assignment assignment = Programs.of(golem);
		EDITING.put(player.getUUID(), new Editing(golem.getUUID(), assignment == null ? "" : assignment.text()));
		show(player);
	}

	private static void show(ServerPlayer player) {
		Editing editing = EDITING.get(player.getUUID());
		if (editing == null) return;
		List<String> lines = editing.draft.lines();
		Set<Integer> bad = editing.draft.badLines();

		ScreenBuilder screen = new ScreenBuilder(TYPE).title("Program").pauseGame(false);
		List<ComponentBuilder> over = new ArrayList<>();
		int y = PAD;
		over.add(text("title", PAD, y + 5, "Program", INK));
		over.add(tab("view:blocks", WIDTH - PAD - 104, y, "Blocks", editing.view == View.BLOCKS));
		over.add(tab("view:text", WIDTH - PAD - 52, y, "Text", editing.view == View.TEXT));
		y += BUTTON + 4;

		List<ComponentDef> rows = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			for (ComponentBuilder part : editing.view == View.BLOCKS ? block(i, lines.get(i), bad.contains(i)) : textLine(i, lines.get(i), bad.contains(i))) {
				rows.add(part.build());
			}
		}
		int listY = y;
		y += ROWS * ROW + 4;

		if (editing.view == View.BLOCKS) {
			// Two rows: eleven verbs in one would be too narrow for their names.
			int perRow = (Draft.VERBS.size() + 1) / 2;
			int w = (INNER - 2 * (perRow - 1)) / perRow;
			for (int i = 0; i < Draft.VERBS.size(); i++) {
				String verb = Draft.VERBS.get(i);
				over.add(button("add:" + verb, PAD + (i % perRow) * (w + 2), y + (i / perRow) * (BUTTON + 2), w, BUTTON, verb,
					verb.equals("when") || verb.equals("while") ? "Say when it runs: " + verb + " a block is powered" : "Add a " + verb + " step at the end")
					.prop(ComponentType.PROP_ACCENT, ACCENT.get(verb)));
			}
			y += BUTTON + 2;
		} else {
			over.add(button("add:line", PAD, y, 60, BUTTON, "+ Line", "Add an empty line at the end"));
		}
		y += BUTTON + 4;

		over.add(text("problems", PAD, y, problems(editing), BAD).prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(INNER)).prop(ComponentType.PROP_MAX_LINES, "1"));
		y += 12;

		over.add(button("save", PAD, y, 60, BUTTON, "Save", "Give the golem this program").prop(ComponentType.PROP_STYLE, "accepted"));
		over.add(button("sort", PAD + 64, y, 80, BUTTON, "Sort instead", "Forget the program: the golem sorts again"));
		over.add(button("close", WIDTH - PAD - 60, y, 60, BUTTON, "Close", "Close without saving"));
		over.add(text("said", PAD + 150, y + 5, said(editing), FAINT));
		y += BUTTON + PAD;

		screen.size(WIDTH, y);
		screen.panel("dialog", 0, 0, WIDTH, y, Map.of(ComponentType.PROP_BORDER, "beveled"));
		for (ComponentBuilder component : over) screen.component(component);
		int total = Math.max(lines.size(), 1);
		screen.scrollPanel("rows", PAD, listY, INNER, ROWS * ROW, Map.of(
			ComponentType.PROP_ITEM_HEIGHT, String.valueOf(ROW),
			ComponentType.PROP_VISIBLE_ITEMS, String.valueOf(ROWS),
			ComponentType.PROP_TOTAL_ITEMS, String.valueOf(total),
			ComponentType.PROP_SHOW_SCROLLBAR, String.valueOf(total > ROWS),
			ComponentType.PROP_SCROLL_OFFSET, String.valueOf(Math.max(0, Math.min(editing.scroll, total - ROWS))),
			ComponentType.PROP_BACKGROUND, "#30000000"), rows);
		editing.screenId = screen.screenId();
		PandoricalApi.screens().open(player, screen.build());
	}

	/** A step as a block: its verb in its colour, a box per field, and the words between them. */
	private static List<ComponentBuilder> block(int i, String line, boolean bad) {
		List<ComponentBuilder> parts = new ArrayList<>();
		int y = i * ROW;
		Draft.Shape shape = Draft.shape(line);
		parts.add(mark(i, y, bad));
		if (shape == null) {
			parts.add(input("line:" + i, 6, y + 2, LINE - 6 - 50, line));
		} else {
			parts.add(new ComponentBuilder("verb:" + i, ComponentType.TEXT).bounds(6, y + 7, 34, 9)
				.prop(ComponentType.PROP_TEXT, shape.verb()).prop(ComponentType.PROP_COLOR, "#FF" + ACCENT.get(shape.verb()).substring(1))
				.prop(ComponentType.PROP_SHADOW, "true"));
			int x = 42;
			int room = LINE - 50 - x;
			List<String> fields = shape.fields();
			switch (shape.verb()) {
				case "take", "put" -> {
					parts.add(input("f:" + i + ":0", x, y + 2, 74, fields.get(0)));
					parts.add(text("join:" + i, x + 78, y + 7, shape.joins().get(0), INK));
					parts.add(input("f:" + i + ":1", x + 104, y + 2, room - 104, fields.get(1)));
				}
				case "walk", "when", "while" -> {
					parts.add(text("join:" + i, x, y + 7, shape.joins().get(0), INK));
					int gap = shape.verb().equals("walk") ? 16 : 46;
					parts.add(input("f:" + i + ":0", x + gap, y + 2, room - gap, fields.get(0)));
				}
				case "wait" -> {
					parts.add(input("f:" + i + ":0", x, y + 2, 40, fields.get(0)));
					parts.add(text("join:" + i, x + 44, y + 7, "ticks", INK));
				}
				case "sort" -> parts.add(text("join:" + i, x, y + 7, "what it holds", FAINT));
				default -> parts.add(input("f:" + i + ":0", x, y + 2, room, fields.get(0)));
			}
		}
		controls(parts, i, y);
		return parts;
	}

	private static List<ComponentBuilder> textLine(int i, String line, boolean bad) {
		List<ComponentBuilder> parts = new ArrayList<>();
		int y = i * ROW;
		parts.add(mark(i, y, bad));
		parts.add(input("line:" + i, 6, y + 2, LINE - 6 - 50, line));
		controls(parts, i, y);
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

	private static String problems(Editing editing) {
		List<Program.Problem> problems = editing.draft.parse().problems();
		if (problems.isEmpty()) return "";
		return problems.getFirst() + (problems.size() > 1 ? " (and " + (problems.size() - 1) + " more)" : "");
	}

	private static String said(Editing editing) {
		if (editing.said != null) return editing.said;
		return editing.draft.text().equals(new Draft(editing.saved).text()) ? "" : "Not saved";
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
		String[] parts = id.split(":");
		editing.said = null;
		switch (parts[0]) {
			case "rows" -> editing.scroll = number(data.get(ComponentType.PROP_SCROLL_OFFSET), editing.scroll);
			case "line" -> {
				editing.draft.set(number(parts[1], -1), data.getOrDefault("text", ""));
				typed(player, editing);
			}
			case "f" -> {
				editing.draft.setField(number(parts[1], -1), number(parts[2], -1), data.getOrDefault("text", ""));
				typed(player, editing);
			}
			case "view" -> {
				editing.view = parts[1].equals("text") ? View.TEXT : View.BLOCKS;
				show(player);
			}
			case "add" -> {
				String line = parts[1].equals("line") ? "" : Draft.fresh(parts[1], ahead(golem));
				// A trigger reads first, as it prints first.
				if (line.startsWith("when ") || line.startsWith("while ")) editing.draft.insert(0, line);
				else editing.draft.add(line);
				editing.scroll = Math.max(0, editing.draft.lines().size() - ROWS);
				show(player);
			}
			case "up", "down" -> {
				editing.draft.move(number(parts[1], -1), parts[0].equals("up") ? -1 : 1);
				show(player);
			}
			case "remove" -> {
				editing.draft.remove(number(parts[1], -1));
				show(player);
			}
			case "save" -> save(player, editing, golem);
			case "sort" -> {
				Programs.clear(golem);
				PandoricalApi.screens().close(player, editing.screenId);
				EDITING.remove(player.getUUID());
				player.sendOverlayMessage(net.minecraft.network.chat.Component.translatableWithFallback(
					"message.copper-golem-workers-justfatlard.sorting", "It sorts again"));
			}
			case "close" -> {
				PandoricalApi.screens().close(player, editing.screenId);
				EDITING.remove(player.getUUID());
			}
			default -> {}
		}
	}

	private static void save(ServerPlayer player, Editing editing, CopperGolem golem) {
		Program.Parsed parsed = editing.draft.parse();
		if (!parsed.ok()) {
			editing.said = "Fix the red lines first";
			show(player);
			return;
		}
		if (parsed.program().steps().isEmpty()) {
			editing.said = "It needs a step";
			show(player);
			return;
		}
		Programs.Assignment before = Programs.of(golem);
		Programs.assign(golem, parsed.program(), before == null ? golem.blockPosition() : before.home());
		EDITING.put(player.getUUID(), new Editing(golem.getUUID(), Programs.of(golem).text()));
		Editing after = EDITING.get(player.getUUID());
		after.view = editing.view;
		after.scroll = editing.scroll;
		after.said = "Saved";
		show(player);
	}

	/** After a keystroke: only what follows from the text changes, so the box being typed in keeps the keyboard. */
	private static void typed(ServerPlayer player, Editing editing) {
		if (editing.screenId == null) return;
		Set<Integer> bad = editing.draft.badLines();
		List<ComponentUpdate> updates = new ArrayList<>();
		for (int i = 0; i < editing.draft.lines().size(); i++) {
			String colour = bad.contains(i) ? BAD : GOOD;
			updates.add(new ComponentUpdate("mark:" + i, Map.of(ComponentType.PROP_BACKGROUND, colour, ComponentType.PROP_BORDER_COLOR, colour)));
		}
		updates.add(new ComponentUpdate("problems", Map.of(ComponentType.PROP_TEXT, problems(editing))));
		updates.add(new ComponentUpdate("said", Map.of(ComponentType.PROP_TEXT, said(editing))));
		PandoricalApi.screens().update(player, editing.screenId, updates);
	}

	/** The golem being edited, while it is still there, still the player's, and near enough to talk to. */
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

	private static ComponentBuilder input(String id, int x, int y, int w, String value) {
		return new ComponentBuilder(id, ComponentType.TEXT_INPUT).bounds(x, y, w, BUTTON - 2)
			.prop(ComponentType.PROP_VALUE, value).prop(ComponentType.PROP_MAX_LENGTH, "128");
	}

	private static ComponentBuilder button(String id, int x, int y, int w, int h, String label, String tooltip) {
		return new ComponentBuilder(id, ComponentType.BUTTON).bounds(x, y, w, h)
			.prop(ComponentType.PROP_LABEL, label).prop(ComponentType.PROP_TOOLTIP, tooltip);
	}

	private static ComponentBuilder tab(String id, int x, int y, String label, boolean chosen) {
		ComponentBuilder tab = new ComponentBuilder(id, ComponentType.BUTTON).bounds(x, y, 50, BUTTON).prop(ComponentType.PROP_LABEL, label);
		return chosen ? tab.prop(ComponentType.PROP_STYLE, "pressed") : tab;
	}
}
