package justfatlard.copper_golem_workers.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import justfatlard.copper_golem_workers.Owners;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WeatheringCopperGolemStatueBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

/** Whoever scrapes a statue back to life is whoever it wakes for, as whoever builds a golem owns it. */
@Mixin(WeatheringCopperGolemStatueBlock.class)
public abstract class WeatheringCopperGolemStatueBlockMixin {

	@WrapMethod(method = "useItemOn")
	private InteractionResult copperGolemWorkers$scrapedBy(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
		return Owners.building(player instanceof ServerPlayer server ? server : null, () -> original.call(stack, state, level, pos, player, hand, hit));
	}
}
