package justfatlard.copper_golem_workers.program;

import java.util.regex.Pattern;

/** The small vocabulary of a program's text, shared by the parts that read it. */
final class Words {
	private Words() {}

	private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

	static String namespaced(String word) {
		String id = word.contains(":") ? word : "minecraft:" + word;
		if (!ID.matcher(id).matches()) throw new IllegalArgumentException("'" + word + "' is not a block or item id");
		return id;
	}
}
