package justfatlard.copper_golem_workers.program;

import justfatlard.pandorical.program.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The example programs in docs/examples.md are the files the gametests run, readable and on one line to paste. */
class ExamplesTest {

	private static final Path PROJECT = Path.of(System.getProperty("copperGolemWorkers.projectDir", "."));
	private static final Path EXAMPLES = PROJECT.resolve("src/gametest/resources/examples");

	@Test
	void everyExampleParsesAndTheDocsShowIt() throws IOException {
		String page = Files.readString(PROJECT.resolve("docs/examples.md"));
		List<Path> files;
		try (Stream<Path> listed = Files.list(EXAMPLES)) {
			files = listed.filter(file -> file.toString().endsWith(".golem")).sorted().toList();
		}
		assertEquals(14, files.size(), "examples: " + files);
		for (Path file : files) {
			String text = Files.readString(file);
			Program.Parsed parsed = Program.parse(text);
			assertTrue(parsed.ok(), file + " does not parse: " + parsed.problems());
			assertTrue(page.contains("```\n" + text + "```\n"), "docs/examples.md does not show " + file + " as written");
			String oneLine = Draft.oneLine(text);
			assertTrue(page.contains("```\n" + oneLine + "\n```\n"), "docs/examples.md does not give " + file + " on one line");
			Program.Parsed pasted = Program.parse(String.join("\n", new Draft(oneLine).lines()));
			assertTrue(pasted.ok() && pasted.program().steps().equals(parsed.program().steps()) && pasted.program().trigger().equals(parsed.program().trigger()),
				"the one-line " + file + " pastes back as another program");
		}
	}
}
