package justfatlard.copper_golem_workers.mixin;

import justfatlard.copper_golem_workers.Statues;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The one way out of a statue, scraped or placed: a statue a golem was turned into gives back its program. */
@Mixin(CopperGolemStatueBlockEntity.class)
public abstract class CopperGolemStatueBlockEntityMixin {

	@Inject(method = "removeStatue", at = @At("RETURN"))
	private void copperGolemWorkers$woke(BlockState state, CallbackInfoReturnable<CopperGolem> cir) {
		CopperGolem golem = cir.getReturnValue();
		if (golem != null) Statues.woke(golem, (CopperGolemStatueBlockEntity) (Object) this, state);
	}
}
