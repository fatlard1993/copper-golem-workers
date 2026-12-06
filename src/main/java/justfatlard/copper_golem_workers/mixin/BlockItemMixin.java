package justfatlard.copper_golem_workers.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import justfatlard.copper_golem_workers.Owners;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Whoever places a block is whoever builds the golem it completes. The pumpkin builds the golem
 * inside its own placing, before the placer is told of anything, so the placer is held for the
 * length of it. A statue a golem was turned into is woken there too, for its placer.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {

	@WrapMethod(method = "place")
	private InteractionResult copperGolemWorkers$builtBy(BlockPlaceContext context, Operation<InteractionResult> original) {
		ServerPlayer player = context.getPlayer() instanceof ServerPlayer server ? server : null;
		return Owners.building(player, () -> {
			InteractionResult result = original.call(context);
			// A statue a golem was turned into wakes as it is set down, for whoever set it down.
			if (result.consumesAction()) justfatlard.copper_golem_workers.Statues.placed(context.getLevel(), context.getClickedPos());
			return result;
		});
	}
}
