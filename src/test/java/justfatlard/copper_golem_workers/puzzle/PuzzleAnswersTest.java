package justfatlard.copper_golem_workers.puzzle;

import justfatlard.pandorical.program.Program;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The foreman's last hint for each level is its answer, written so it parses, and the answer the gametest runs. */
class PuzzleAnswersTest {

	@Test
	void everyAnswerParsesAndIsTheLastHint() {
		assertEquals(8, Puzzles.ALL.size());
		for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
			assertEquals(3, puzzle.hints().size(), puzzle.name() + ": the idea, the words, then the answer");
			String last = puzzle.hints().getLast();
			for (String answer : puzzle.answers()) {
				Program.Parsed parsed = Program.parse(answer);
				assertTrue(parsed.ok(), puzzle.name() + "'s answer does not parse: " + parsed.problems());
				assertTrue(last.contains(answer), puzzle.name() + "'s last hint does not show its answer:\n" + answer);
			}
		}
	}

	@Test
	void hintsAreWrittenWithoutDashes() {
		for (Puzzles.Puzzle puzzle : Puzzles.ALL) {
			for (String line : puzzle.hints()) assertTrue(!line.contains(" - ") && !line.contains("\u2014"), puzzle.name() + ": " + line);
			assertTrue(!puzzle.task().contains(" - ") && !puzzle.task().contains("\u2014"), puzzle.name() + ": " + puzzle.task());
		}
	}
}
