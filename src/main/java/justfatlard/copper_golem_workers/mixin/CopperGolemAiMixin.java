package justfatlard.copper_golem_workers.mixin;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import justfatlard.copper_golem_workers.Sorting;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;
import net.minecraft.world.entity.animal.golem.CopperGolemAi;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Every copper golem's brain is built with {@link Sorting} where vanilla's sorter was, keeping vanilla's animations. */
@Mixin(CopperGolemAi.class)
public abstract class CopperGolemAiMixin {

	@WrapOperation(method = "initIdleActivity",
		at = @At(value = "NEW", target = "net/minecraft/world/entity/ai/behavior/TransportItemsBetweenContainers"))
	private static TransportItemsBetweenContainers copperGolemWorkers$sortProperly(float speed,
			Predicate<BlockState> sources, Predicate<BlockState> destinations, int horizontal, int vertical,
			Map<TransportItemsBetweenContainers.ContainerInteractionState, TransportItemsBetweenContainers.OnTargetReachedInteraction> animations,
			Consumer<PathfinderMob> onTravelling, Predicate<TransportItemsBetweenContainers.TransportItemTarget> othersAtIt,
			Operation<TransportItemsBetweenContainers> original) {
		return new Sorting(speed, animations, onTravelling, othersAtIt);
	}
}
