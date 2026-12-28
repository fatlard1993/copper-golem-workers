package justfatlard.copper_golem_workers.mixin;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Possession;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WeatheringCopper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A golem built from a pumpkin is its builder's, and one a player is being is not shown to that player. */
@Mixin(CopperGolem.class)
public abstract class CopperGolemMixin extends AbstractGolem {

	protected CopperGolemMixin(EntityType<? extends AbstractGolem> type, Level level) {
		super(type, level);
	}

	/** Vanilla calls this only for a built golem. */
	@Inject(method = "spawn", at = @At("HEAD"))
	private void copperGolemWorkers$ownedByItsBuilder(WeatheringCopper.WeatherState weatherState, CallbackInfo ci) {
		Owners.built((CopperGolem) (Object) this);
	}

	@Override
	public boolean broadcastToPlayer(ServerPlayer player) {
		return super.broadcastToPlayer(player) && !Possession.isBeing(player, (CopperGolem) (Object) this);
	}
}
