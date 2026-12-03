package justfatlard.copper_golem_workers.program;

import java.util.ArrayList;
import java.util.List;

/**
 * What a golem does, as steps in order. The text form is what is saved and what a player edits: one
 * step a line, or several on a line split by {@code ;}, with {@code //} starting a comment. Printing a
 * parsed program gives the same steps back in one canonical spelling, so the blocks view and the text
 * view of one program never disagree. Minecraft's own ids print bare, as they are read: the text is
 * read in boxes a few words wide, and {@code minecraft:} before every name pushes the name out of them.
 *
 * <p>One line may say when it runs ({@link Trigger}); without one it runs over and over.
 *
 * <pre>
 * when powered 10 65 -3
 * take #logs from nearest chest
 * walk to 10 64 -3
 * put any into nearest barrel
 * use nearest #buttons
 * </pre>
 */
public record Program(Trigger trigger, List<Step> steps) {

	/** Longer than any honest routine; a program past this is a mistake or a bomb. */
	public static final int MOST_STEPS = 64;
	/** A minute, the longest single wait. */
	public static final int LONGEST_WAIT = 1200;

	public Program {
		steps = List.copyOf(steps);
	}

	/** Steps that run over and over. */
	public Program(List<Step> steps) {
		this(new Trigger.Always(), steps);
	}

	/** One line of text that is not a step, and why. Lines count from 1. */
	public record Problem(int line, String message) {
		@Override
		public String toString() {
			return "line " + this.line + ": " + this.message;
		}
	}

	/** A parse: the program, or every problem in the text. Never both. */
	public record Parsed(Program program, List<Problem> problems) {
		public boolean ok() {
			return this.problems.isEmpty();
		}
	}

	public static Parsed parse(String text) {
		List<Step> steps = new ArrayList<>();
		List<Problem> problems = new ArrayList<>();
		Trigger trigger = new Trigger.Always();
		String[] lines = text.split("\\R", -1);
		for (int i = 0; i < lines.length; i++) {
			String line = lines[i];
			int comment = line.indexOf("//");
			if (comment >= 0) line = line.substring(0, comment);
			for (String part : line.split(";")) {
				String words = part.trim().toLowerCase(java.util.Locale.ROOT);
				if (words.isEmpty()) continue;
				try {
					String[] w = words.split("\\s+");
					if (w[0].equals("when") || w[0].equals("while")) {
						if (!(trigger instanceof Trigger.Always)) throw new IllegalArgumentException("only one when or while line");
						trigger = trigger(w);
					} else {
						steps.add(step(w));
					}
				} catch (IllegalArgumentException e) {
					problems.add(new Problem(i + 1, e.getMessage()));
				}
			}
		}
		if (steps.size() > MOST_STEPS) problems.add(new Problem(lines.length, "more than " + MOST_STEPS + " steps"));
		return problems.isEmpty() ? new Parsed(new Program(trigger, steps), List.of()) : new Parsed(new Program(List.of()), List.copyOf(problems));
	}

	/** The canonical text: the trigger first, then one step a line. */
	public String print() {
		StringBuilder out = new StringBuilder();
		if (!(this.trigger instanceof Trigger.Always)) out.append(this.trigger).append('\n');
		for (Step step : this.steps) out.append(step).append('\n');
		return out.toString();
	}

	private static Step step(String[] w) {
		return switch (w[0]) {
			case "take" -> {
				expect(w, 1, "take <item> from <where>");
				int from = keyword(w, "from", "take <item> from <where>");
				yield new Step.Take(ItemMatch.parse(w[1]), target(w, from + 1));
			}
			case "put" -> {
				expect(w, 1, "put <item> into <where>");
				int into = keyword(w, "into", "put <item> into <where>");
				yield new Step.Put(ItemMatch.parse(w[1]), target(w, into + 1));
			}
			// press and flip were the two halves of use before it, and programs saved then still say them.
			case "use", "press", "flip" -> new Step.Use(target(w, 1));
			case "break" -> new Step.Break(target(w, 1));
			case "place" -> new Step.Place(target(w, 1));
			case "throw" -> {
				if (w.length < 2 || !w[1].equals("toward")) throw new IllegalArgumentException("throw toward <where>");
				yield new Step.Throw(target(w, 2));
			}
			case "walk" -> {
				if (w.length < 2 || !w[1].equals("to")) throw new IllegalArgumentException("walk to <where>");
				yield new Step.Walk(target(w, 2));
			}
			case "wait" -> {
				if (w.length != 2) throw new IllegalArgumentException("wait <ticks>");
				int ticks = number(w[1]);
				if (ticks < 1 || ticks > LONGEST_WAIT) throw new IllegalArgumentException("wait 1 to " + LONGEST_WAIT + " ticks");
				yield new Step.Wait(ticks);
			}
			case "sort" -> {
				if (w.length != 1) throw new IllegalArgumentException("sort takes nothing after it");
				yield new Step.Sort();
			}
			default -> throw new IllegalArgumentException("'" + w[0] + "' is not a step: take, put, throw, use, break, place, walk, wait, sort, or when/while powered");
		};
	}

	private static Trigger trigger(String[] w) {
		String usage = w[0] + " powered <where>";
		if (w.length < 2 || !w[1].equals("powered")) throw new IllegalArgumentException(usage);
		Target at = target(w, 2);
		return w[0].equals("when") ? new Trigger.WhenPowered(at) : new Trigger.WhilePowered(at);
	}

	private static Target target(String[] w, int at) {
		int left = w.length - at;
		if (left == 2 && w[at].equals("nearest")) return new Target.Nearest(BlockMatch.parse(w[at + 1]));
		if (left == 3) return new Target.At(number(w[at]), number(w[at + 1]), number(w[at + 2]));
		throw new IllegalArgumentException("where is 'x y z' or 'nearest <block or #tag>'");
	}

	private static int keyword(String[] w, String keyword, String usage) {
		if (w.length < 3 || !w[2].equals(keyword)) throw new IllegalArgumentException(usage);
		return 2;
	}

	private static void expect(String[] w, int at, String usage) {
		if (w.length <= at) throw new IllegalArgumentException(usage);
	}

	private static int number(String word) {
		try {
			return Integer.parseInt(word);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("'" + word + "' is not a whole number");
		}
	}
}
