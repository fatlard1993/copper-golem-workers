package justfatlard.copper_golem_workers.mixin;

import java.util.Set;
import java.util.function.Predicate;
import justfatlard.copper_golem_workers.Possession;
import justfatlard.pandorical.api.Pack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every door that puts a player's things aside, or gives them back, finds the player's own things on them, never the golem's. */
@Mixin(Pack.class)
public abstract class PackMixin {

	@Inject(method = "take(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/Set;)Ljustfatlard/pandorical/api/Pack;", at = @At("HEAD"))
	private static void copperGolemWorkers$ownThingsIn(ServerPlayer player, Set<Pack.Part> parts, CallbackInfoReturnable<Pack> cir) {
		Possession.endFor(player);
	}

	@Inject(method = "restore(Lnet/minecraft/server/level/ServerPlayer;ZLjava/util/function/Predicate;)V", at = @At("HEAD"))
	private void copperGolemWorkers$ownThingsOut(ServerPlayer player, boolean replace, Predicate<ItemStack> keep, CallbackInfo ci) {
		Possession.endFor(player);
	}
}
