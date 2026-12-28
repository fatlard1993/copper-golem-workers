package justfatlard.copper_golem_workers.mixin;

import justfatlard.copper_golem_workers.Hands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What lies on the floor of a golem's room is the golem's to pick up. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {

	@Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
	private void copperGolemWorkers$leaveItToTheGolem(Player player, CallbackInfo ci) {
		if (player instanceof ServerPlayer server && Hands.golemsOnly.test(server, (ItemEntity) (Object) this)) ci.cancel();
	}
}
