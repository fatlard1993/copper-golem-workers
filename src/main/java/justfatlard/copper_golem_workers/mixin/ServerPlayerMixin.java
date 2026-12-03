package justfatlard.copper_golem_workers.mixin;

import justfatlard.copper_golem_workers.Possession;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The drop key, while a player is a golem, is the golem throwing what it holds: recorded, and thrown its way. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

	@Inject(method = "drop(Z)V", at = @At("HEAD"), cancellable = true)
	private void copperGolemWorkers$throwAsGolem(boolean wholeStack, CallbackInfo ci) {
		if (Possession.threw((ServerPlayer) (Object) this)) ci.cancel();
	}
}
