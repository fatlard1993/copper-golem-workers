package justfatlard.copper_golem_workers.integration;

import java.util.UUID;

import justfatlard.moredoor.DoorBank;
import justfatlard.moredoor.DoorLocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * moredoor's locks, asked for an owner by id. moredoor itself swings a door for any mob that asks, so
 * without this a golem walks through every locked door there is.
 */
public final class MoredoorLocks {
	private MoredoorLocks() {}

	public static boolean refuses(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state) {
		return refuses(level, owner, pos, state, DoorLocks.Use.OPEN);
	}

	/** Whether the lock keeps the owner from breaking it: never public, however open the handle. */
	public static boolean refusesBreaking(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state) {
		return refuses(level, owner, pos, state, DoorLocks.Use.ALTER);
	}

	private static boolean refuses(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state, DoorLocks.Use use) {
		DoorLocks locks = DoorLocks.get(level);
		for (BlockPos leaf : DoorBank.leavesOf(level, pos, state)) {
			DoorLocks.Lock lock = locks.lockAt(leaf);
			if (lock == null) continue;
			if (owner == null ? use != DoorLocks.Use.OPEN || !lock.isPublic() : !lock.permits(owner, use)) return true;
		}
		return false;
	}
}
