package justfatlard.copper_golem_workers;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.copper_golem_workers.program.Program;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import org.jspecify.annotations.Nullable;

/**
 * The program a golem runs in place of sorting, and home: where it stood when it was given the
 * program, where it goes back to when a run fails. Saved as the program's text, the form a player
 * reads and edits; parsed when first run.
 */
public final class Programs {
	private Programs() {}

	public record Assignment(String text, BlockPos home) {
		static final Codec<Assignment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("text").forGetter(Assignment::text),
			BlockPos.CODEC.fieldOf("home").forGetter(Assignment::home)
		).apply(instance, Assignment::new));
	}

	public static final AttachmentType<Assignment> PROGRAM = AttachmentRegistry.createPersistent(Main.id("program"), Assignment.CODEC);

	/** Parsed programs by text: golems given one program share one parse. */
	private static final Map<String, Program> PARSED = new ConcurrentHashMap<>();

	public static @Nullable Assignment of(CopperGolem golem) {
		return golem.getAttached(PROGRAM);
	}

	/** The program to run, or null for none, or for saved text that no longer parses. */
	public static @Nullable Program programOf(CopperGolem golem) {
		Assignment assignment = of(golem);
		if (assignment == null) return null;
		Program program = PARSED.computeIfAbsent(assignment.text(), text -> {
			Program.Parsed parsed = Program.parse(text);
			return parsed.ok() ? parsed.program() : new Program(java.util.List.of());
		});
		return program.steps().isEmpty() ? null : program;
	}

	/** Gives the golem {@code program}, homed where it stands. */
	public static void assign(CopperGolem golem, Program program) {
		assign(golem, program, golem.blockPosition());
	}

	public static void assign(CopperGolem golem, Program program, BlockPos home) {
		golem.setAttached(PROGRAM, new Assignment(program.print(), home));
		FAILURES.remove(golem);
	}

	public static void clear(CopperGolem golem) {
		golem.removeAttached(PROGRAM);
		FAILURES.remove(golem);
	}

	/** Why each golem's last run failed, while it is loaded: told to its owner, not saved. */
	private static final Map<CopperGolem, String> FAILURES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	static void failed(CopperGolem golem, String why) {
		FAILURES.put(golem, why);
	}

	public static @Nullable String lastFailure(CopperGolem golem) {
		return FAILURES.get(golem);
	}
}
