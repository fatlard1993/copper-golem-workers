package justfatlard.copper_golem_workers.integration;

import java.util.UUID;

import justfatlard.chest_utils.block.ChestLocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** chest-utils' locks, asked for an owner by id: the owner may be offline while their golem works. */
public final class ChestUtilsLocks {
	private ChestUtilsLocks() {}

	public static boolean refuses(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state) {
		return refuses(level, owner, pos, state, ChestLocks.Use.OPEN);
	}

	/** Whether the lock keeps the owner from breaking it: never public, whatever the lid. */
	public static boolean refusesBreaking(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state) {
		return refuses(level, owner, pos, state, ChestLocks.Use.ALTER);
	}

	private static boolean refuses(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state, ChestLocks.Use use) {
		ChestLocks locks = ChestLocks.get(level);
		for (BlockPos half : ChestLocks.halvesOf(state, pos)) {
			ChestLocks.Lock lock = locks.lockAt(half);
			if (lock == null) continue;
			if (owner == null ? use != ChestLocks.Use.OPEN || !lock.isPublic() : !lock.permits(owner, use)) return true;
		}
		return false;
	}
}
