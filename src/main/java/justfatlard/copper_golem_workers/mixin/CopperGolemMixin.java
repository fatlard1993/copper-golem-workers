package justfatlard.copper_golem_workers.mixin;

import justfatlard.copper_golem_workers.Owners;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.WeatheringCopper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A golem built from a pumpkin is its builder's. Vanilla calls this only for a built golem. */
@Mixin(CopperGolem.class)
public abstract class CopperGolemMixin {

	@Inject(method = "spawn", at = @At("HEAD"))
	private void copperGolemWorkers$ownedByItsBuilder(WeatheringCopper.WeatherState weatherState, CallbackInfo ci) {
		Owners.built((CopperGolem) (Object) this);
	}
}
