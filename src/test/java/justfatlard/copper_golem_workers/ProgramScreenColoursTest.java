package justfatlard.copper_golem_workers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import justfatlard.pandorical.program.Draft;
import org.junit.jupiter.api.Test;

/** Every verb the blocks view can show, the palette's and the ones only typed (say, give), has its colour and ink. */
class ProgramScreenColoursTest {

	@Test
	void everyVerbHasItsColours() {
		List<String> verbs = new ArrayList<>(Draft.VERBS);
		// Lines the palette has no button for but the blocks view still draws, as their shape names them.
		for (String line : List.of("say Hello", "press nearest lever", "give diamond to clicker")) verbs.add(Draft.shape(line).verb());
		assertEquals(Set.of(), ProgramScreen.uncoloured(verbs));
	}
}
