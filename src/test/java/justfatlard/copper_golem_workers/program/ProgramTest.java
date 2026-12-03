package justfatlard.copper_golem_workers.program;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ProgramTest {

	@Test
	void everyStepReadsAndPrintsBackTheSame() {
		String text = """
			take #minecraft:logs from nearest minecraft:chest
			put any into 10 64 -3
			press nearest #minecraft:buttons
			flip 1 2 3
			break nearest minecraft:stone
			place -4 70 12
			walk to nearest minecraft:lodestone
			wait 40
			sort
			""";
		Program.Parsed parsed = Program.parse(text);
		assertTrue(parsed.ok(), parsed.problems().toString());
		assertEquals(9, parsed.program().steps().size());
		assertEquals(text, parsed.program().print());
		assertEquals(parsed.program(), Program.parse(parsed.program().print()).program());
	}

	@Test
	void bareNamesAreMinecraftsAndCaseDoesNotMatter() {
		Program program = Program.parse("Take Cobblestone from NEAREST chest").program();
		assertEquals("take minecraft:cobblestone from nearest minecraft:chest\n", program.print());
	}

	@Test
	void semicolonsSplitStepsAndCommentsAreDropped() {
		Program program = Program.parse("wait 5; sort // file it\n// a whole line\n\npress 0 0 0").program();
		assertEquals(List.of(new Step.Wait(5), new Step.Sort(), new Step.Press(new Target.At(0, 0, 0))), program.steps());
	}

	@Test
	void everyBadLineIsReportedWithItsNumber() {
		Program.Parsed parsed = Program.parse("dance\ntake from chest\nwait 0\nput any into 1 2\nbreak nearest Not An Id");
		assertFalse(parsed.ok());
		assertEquals(List.of(1, 2, 3, 4, 5), parsed.problems().stream().map(Program.Problem::line).toList());
		assertTrue(parsed.program().steps().isEmpty());
	}

	@Test
	void tooManyStepsIsAProblem() {
		assertFalse(Program.parse("wait 1;".repeat(Program.MOST_STEPS + 1)).ok());
	}
}
