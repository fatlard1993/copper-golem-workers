package justfatlard.copper_golem_workers;

import java.util.UUID;

import justfatlard.pandorical.api.PandoricalApi;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What a golem may open: what its owner may, as Pandorical's work rights answer for every worker.
 * Chest Utils, More Doors and Kragle each register their own locks there.
 */
public final class Access {
	private Access() {}

	public static boolean mayOpenContainer(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state,
			@Nullable BlockEntity blockEntity) {
		return PandoricalApi.workRights().mayOpenContainer(level, Owners.of(golem), pos, state, blockEntity);
	}

	public static boolean mayOpenDoor(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		return PandoricalApi.workRights().mayOpenDoor(level, Owners.of(golem), pos, state);
	}

	/**
	 * Whether a golem may break this block: not if glued by anyone but its owner, nor a chest or door
	 * its owner could not break. Breaking is never public, so a golem nobody owns breaks nothing locked.
	 */
	public static boolean mayBreak(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		return PandoricalApi.workRights().mayBreak(level, Owners.of(golem), pos, state);
	}
}
