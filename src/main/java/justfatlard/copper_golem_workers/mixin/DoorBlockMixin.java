package justfatlard.copper_golem_workers.mixin;

import justfatlard.copper_golem_workers.Access;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A golem opens a locked door only if its owner may. Ahead of moredoor, which swings a door for any
 * mob that asks; closing one is never refused.
 */
@Mixin(value = DoorBlock.class, priority = 900)
public abstract class DoorBlockMixin {

	@Inject(method = "setOpen", at = @At("HEAD"), cancellable = true)
	private void copperGolemWorkers$ownersDoorsOnly(Entity by, Level level, BlockState state, BlockPos pos, boolean open,
			CallbackInfo ci) {
		if (open && by instanceof CopperGolem golem && level instanceof ServerLevel server
				&& !Access.mayOpenDoor(server, golem, pos, state)) {
			ci.cancel();
		}
	}
}
