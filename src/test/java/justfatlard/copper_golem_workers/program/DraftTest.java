package justfatlard.copper_golem_workers.program;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DraftTest {

	@Test
	void linesComeApartIntoFieldsAndGoBackTogether() {
		Draft draft = new Draft("take #logs from nearest chest\nwalk to 1 2 3\nwhen powered 4 5 6\nwait 20\nsort\n");
		assertEquals(new Draft.Shape("take", List.of("from"), List.of("#logs", "nearest chest")), Draft.shape(draft.lines().get(0)));
		draft.setField(0, 0, "cobblestone");
		draft.setField(0, 1, "7 8 9");
		draft.setField(1, 0, "nearest lodestone");
		draft.setField(2, 0, "nearest lever");
		draft.setField(3, 0, "40");
		assertEquals("take cobblestone from 7 8 9\nwalk to nearest lodestone\nwhen powered nearest lever\nwait 40\nsort\n", draft.text());
		assertEquals(Set.of(), draft.badLines());
	}

	@Test
	void aHalfTypedLineStaysAsTypedAndIsMarked() {
		Draft draft = new Draft("put any into\nsort\ndance");
		assertEquals(new Draft.Shape("put", List.of("into"), List.of("any", "")), Draft.shape("put any into"));
		assertNull(Draft.shape("dance"));
		assertEquals(Set.of(0, 2), draft.badLines());
		assertEquals("put any into\nsort\ndance\n", draft.text());
	}

	@Test
	void linesMoveAndGo() {
		Draft draft = new Draft("wait 1\nwait 2\nwait 3");
		draft.move(2, -1);
		draft.move(0, -1);
		draft.remove(0);
		assertEquals(List.of("wait 3", "wait 2"), draft.lines());
	}

	@Test
	void everyFreshLineParses() {
		for (String verb : Draft.VERBS) {
			assertEquals(Set.of(), new Draft(Draft.fresh(verb, "1 2 3")).badLines(), verb);
		}
	}
}
