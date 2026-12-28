package justfatlard.copper_golem_workers;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.pandorical.program.Program;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import org.jspecify.annotations.Nullable;

/**
 * The program a golem runs in place of sorting, and home: where it stood when it was given the
 * program, where it goes back to when a run fails. None is Sort.
 *
 * <p>The golem keeps its own copy of the program, by id, so it works on while its owner is away.
 * When its owner saves the program, every golem of theirs that is loaded takes the new text at once;
 * one that was not loaded takes it when it next looks, while its owner is online. A program its owner
 * deleted is left running on a golem that was not loaded to hear of it, rather than taken from a
 * golem that may be mid-job.
 */
public final class Programs {
	private Programs() {}

	public record Assignment(Library.Saved program, BlockPos home) {
		static final Codec<Assignment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Library.Saved.CODEC.fieldOf("program").forGetter(Assignment::program),
			BlockPos.CODEC.fieldOf("home").forGetter(Assignment::home)
		).apply(instance, Assignment::new));

		public String text() {
			return this.program.text();
		}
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
		// Every saved edit is a new text; forgetting them all now and then keeps the cache to the programs in use.
		if (PARSED.size() > 256) PARSED.clear();
		Program program = PARSED.computeIfAbsent(assignment.text(), text -> {
			Program.Parsed parsed = Program.parse(text);
			return parsed.ok() ? parsed.program() : new Program(java.util.List.of());
		});
		return program.steps().isEmpty() ? null : program;
	}

	/** Gives the golem {@code program}, in no library, homed where it stands. */
	public static void assign(CopperGolem golem, Program program) {
		assign(golem, new Library.Saved(java.util.UUID.randomUUID(), "Typed", null, program.print()), golem.blockPosition());
	}

	/** Gives the golem {@code program}, or Sort, homed at {@code home}. */
	public static void assign(CopperGolem golem, Library.Saved program, BlockPos home) {
		if (program.isSort()) {
			golem.removeAttached(PROGRAM);
		} else {
			golem.setAttached(PROGRAM, new Assignment(program, home));
			// Taken up now, not after the rest it may be having: until then it is deaf to a horn. One only just
			// set down has no way anywhere until it stands, and would fail its first step.
			if (golem.onGround()) golem.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.TRANSPORT_ITEMS_COOLDOWN_TICKS);
		}
		FAILURES.remove(golem);
		Rods.show(golem);
	}

	/** The program it already runs, from the top, homed at {@code home}. */
	public static void restart(CopperGolem golem, BlockPos home) {
		Sorting.fromTheTop(golem);
		Assignment assignment = of(golem);
		if (assignment != null) assign(golem, assignment.program(), home);
	}

	public static void clear(CopperGolem golem) {
		assign(golem, Library.SORT, golem.blockPosition());
	}

	/** The id of the program the golem runs, Sort's for none. */
	public static java.util.UUID idOf(CopperGolem golem) {
		Assignment assignment = of(golem);
		return assignment == null ? Library.SORT_ID : assignment.program().id();
	}

	/** Its owner saved {@code program}: every loaded golem of theirs running it takes the new text. */
	static void saved(net.minecraft.server.level.ServerPlayer owner, Library.Saved program) {
		for (CopperGolem golem : golemsOf(owner)) {
			Assignment assignment = of(golem);
			if (assignment != null && assignment.program().id().equals(program.id())) assign(golem, program, assignment.home());
		}
	}

	/** Its owner deleted the program of {@code id}: every loaded golem of theirs running it sorts again. */
	static void deleted(net.minecraft.server.level.ServerPlayer owner, java.util.UUID id) {
		for (CopperGolem golem : golemsOf(owner)) {
			if (idOf(golem).equals(id)) clear(golem);
		}
	}

	/** Takes the owner's latest text of the program it runs, while the owner is online to ask. */
	static void refresh(CopperGolem golem) {
		Assignment assignment = of(golem);
		java.util.UUID owner = Owners.of(golem);
		if (assignment == null || owner == null) return;
		net.minecraft.server.level.ServerPlayer player = golem.level().getServer().getPlayerList().getPlayer(owner);
		if (player == null) return;
		Library.Saved latest = Library.find(player, assignment.program().id());
		if (latest != null && !latest.equals(assignment.program())) assign(golem, latest, assignment.home());
	}

	private static java.util.List<CopperGolem> golemsOf(net.minecraft.server.level.ServerPlayer owner) {
		java.util.List<CopperGolem> golems = new java.util.ArrayList<>();
		for (net.minecraft.server.level.ServerLevel level : owner.level().getServer().getAllLevels()) {
			golems.addAll(level.getEntities(net.minecraft.world.entity.EntityTypes.COPPER_GOLEM,
				golem -> owner.getUUID().equals(Owners.of(golem))));
		}
		return golems;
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
