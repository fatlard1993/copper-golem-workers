package justfatlard.copper_golem_workers;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Breaking and placing the way a golem does, whether a program is running or a player is showing it
 * what to do: both go through here, so what is recorded is exactly what replays.
 */
public final class Tool {
	private Tool() {}

	/** A golem breaks as a copper pickaxe breaks: at its speed, and with drops only where it is the right tool. */
	private static final ItemStack PICKAXE = new ItemStack(Items.COPPER_PICKAXE);

	public static boolean canBreak(BlockState state, ServerLevel level, BlockPos pos) {
		return !state.isAir() && state.getDestroySpeed(level, pos) >= 0F;
	}

	/** How much of the block one tick of work breaks, out of 1: a player's formula, with a copper pickaxe. */
	public static float progressPerTick(ServerLevel level, BlockPos pos, BlockState state) {
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness == 0F) return 1F;
		return PICKAXE.getDestroySpeed(state) / hardness / (rightTool(state) ? 30F : 100F);
	}

	private static boolean rightTool(BlockState state) {
		return !state.requiresCorrectToolForDrops() || PICKAXE.isCorrectToolForDrops(state);
	}

	/** Breaks the block and returns what it drops, nothing where a copper pickaxe is the wrong tool. */
	public static List<ItemStack> breakBlock(ServerLevel level, BlockPos pos, Entity breaker) {
		BlockState state = level.getBlockState(pos);
		BlockEntity blockEntity = level.getBlockEntity(pos);
		List<ItemStack> drops = rightTool(state) ? Block.getDrops(state, level, pos, blockEntity, breaker, PICKAXE) : List.of();
		level.destroyBlockProgress(breaker.getId(), pos, -1);
		level.destroyBlock(pos, false, breaker);
		state.spawnAfterBreak(level, pos, PICKAXE, true);
		return drops;
	}

	/** Where a click on {@code hit} puts a block: into the clicked block if it can be replaced, else against it. */
	public static BlockPos placedAt(ServerLevel level, BlockHitResult hit, ItemStack held) {
		BlockPlaceContext context = new BlockPlaceContext(level, null, InteractionHand.MAIN_HAND, held, hit);
		return context.getClickedPos();
	}

	/** Places the block in {@code held} at {@code pos}, using one up. Not where {@code standing} is, unless nothing could stand in it. */
	public static boolean place(ServerLevel level, ItemStack held, BlockPos pos, AABB standing) {
		if (!(held.getItem() instanceof BlockItem block)) return false;
		if (standing.intersects(new AABB(pos)) && !block.getBlock().defaultBlockState().getCollisionShape(level, pos).isEmpty()) return false;
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		BlockPlaceContext context = new BlockPlaceContext(level, null, InteractionHand.MAIN_HAND, held, hit);
		if (!context.replacingClickedOnBlock()) return false;
		return block.place(context).consumesAction();
	}
}
