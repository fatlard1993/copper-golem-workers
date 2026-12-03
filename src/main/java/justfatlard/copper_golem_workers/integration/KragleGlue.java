package justfatlard.copper_golem_workers.integration;

import java.util.UUID;

import justfatlard.kragle.KragleMarks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/** Kragle's glue: a glued block comes apart only for whoever glued it, so a golem breaks it only for them. */
public final class KragleGlue {
	private KragleGlue() {}

	public static boolean refuses(ServerLevel level, @Nullable UUID owner, BlockPos pos) {
		KragleMarks marks = KragleMarks.get(level);
		if (!marks.isGlued(pos)) return false;
		return owner == null || !owner.equals(marks.ownerOf(pos).id());
	}
}
