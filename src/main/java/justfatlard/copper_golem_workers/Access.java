package justfatlard.copper_golem_workers;

import java.util.UUID;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What a golem may open: what its owner may. No operator's pass: an operator's golem must not be a
 * key to every chest on the server, so a golem gets its owner's own and guest rights, nothing more.
 * A golem nobody owns opens only what is open to everyone.
 */
public final class Access {
	private Access() {}

	private static boolean chestLocks;
	private static boolean doorLocks;
	private static boolean glue;

	static void register() {
		// The integrations name those mods' classes, so they are reached only when the mod is there.
		chestLocks = FabricLoader.getInstance().isModLoaded("chest-utils");
		doorLocks = FabricLoader.getInstance().isModLoaded("moredoor-justfatlard");
		glue = FabricLoader.getInstance().isModLoaded("kragle");
	}

	public static boolean mayOpenContainer(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state,
			@Nullable BlockEntity blockEntity) {
		// Vanilla's own lock, a named key, keeps out every golem: vanilla's sorter skips it too.
		if (blockEntity instanceof BaseContainerBlockEntity container && container.isLocked()) return false;
		UUID owner = Owners.of(golem);
		return !chestLocks || !justfatlard.copper_golem_workers.integration.ChestUtilsLocks.refuses(level, owner, pos, state);
	}

	public static boolean mayOpenDoor(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		UUID owner = Owners.of(golem);
		return !doorLocks || !justfatlard.copper_golem_workers.integration.MoredoorLocks.refuses(level, owner, pos, state);
	}

	/**
	 * Whether a golem may break this block: not if glued by anyone but its owner, nor a chest or door
	 * its owner could not break. Breaking is never public, so a golem nobody owns breaks nothing locked.
	 */
	public static boolean mayBreak(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		UUID owner = Owners.of(golem);
		if (glue && justfatlard.copper_golem_workers.integration.KragleGlue.refuses(level, owner, pos)) return false;
		if (chestLocks && justfatlard.copper_golem_workers.integration.ChestUtilsLocks.refusesBreaking(level, owner, pos, state)) return false;
		return !doorLocks || !justfatlard.copper_golem_workers.integration.MoredoorLocks.refusesBreaking(level, owner, pos, state);
	}
}
