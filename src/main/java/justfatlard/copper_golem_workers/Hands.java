package justfatlard.copper_golem_workers;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What a golem's body can reach and see. Sorting and programs share it, so nothing a program asks of a
 * golem is anything its body could not do on its own.
 */
public final class Hands {
	private Hands() {}

	/** How far round a block a golem can work it: a block across, and down from the third row. */
	private static final double REACH_ACROSS = 1.0;
	private static final double REACH_UP = 1.5;

	public static boolean inReach(ServerLevel level, BlockPos pos, BlockState state, AABB golemBox) {
		VoxelShape collision = state.getCollisionShape(level, pos);
		AABB shape = collision.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : collision.bounds();
		AABB reach = new AABB(shape.minX - REACH_ACROSS, shape.minY - REACH_UP, shape.minZ - REACH_ACROSS,
			shape.maxX + REACH_ACROSS, shape.maxY + 0.5, shape.maxZ + REACH_ACROSS).move(pos);
		return reach.intersects(golemBox);
	}

	/**
	 * Whether the golem's eyes see the block: it does not work one through a wall or floor. Aimed at
	 * the block's own outline, so a lever or a button is looked at where it is, not where a full block
	 * would be. A spot with nothing in it, where a block is to be placed, is seen when nothing stands
	 * between the golem and it.
	 */
	public static boolean seesAnySide(ServerLevel level, CopperGolem golem, BlockPos pos) {
		Vec3 eyes = golem.getEyePosition();
		VoxelShape outline = level.getBlockState(pos).getShape(level, pos);
		if (outline.isEmpty()) {
			HitResult hit = level.clip(new ClipContext(eyes, Vec3.atCenterOf(pos), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, golem));
			return hit.getType() == HitResult.Type.MISS || ((BlockHitResult) hit).getBlockPos().equals(pos);
		}
		AABB box = outline.bounds().move(pos);
		Vec3 center = box.getCenter();
		for (Direction side : Direction.values()) {
			Vec3 face = center.add(side.getStepX() * box.getXsize() / 2, side.getStepY() * box.getYsize() / 2, side.getStepZ() * box.getZsize() / 2);
			HitResult hit = level.clip(new ClipContext(eyes, face, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, golem));
			if (hit.getType() == HitResult.Type.BLOCK && ((BlockHitResult) hit).getBlockPos().equals(pos)) return true;
		}
		return false;
	}

	public static boolean canWork(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		return inReach(level, pos, state, golem.getBoundingBox()) && seesAnySide(level, golem, pos);
	}

	/** Whether a path takes the golem to where the block is in reach. */
	public static boolean canGetTo(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		if (inReach(level, pos, state, golem.getBoundingBox())) return true;
		Path path = golem.getNavigation().createPath(pos, 1);
		if (path == null) return false;
		Node end = path.getEndNode();
		if (end == null) return false;
		Vec3 feet = Vec3.atBottomCenterOf(end.asBlockPos());
		return inReach(level, pos, state, golem.getBoundingBox().move(feet.subtract(golem.position())));
	}

	/** Stops dead where it stands. */
	public static void stand(PathfinderMob body) {
		body.getNavigation().stop();
		body.setXxa(0F);
		body.setYya(0F);
		body.setSpeed(0F);
		body.setDeltaMovement(0.0, body.getDeltaMovement().y, 0.0);
	}

	/** Puts {@code stack} in the golem's hand, as far as it goes with what is already there; returns what is left. */
	public static ItemStack intoHand(CopperGolem golem, ItemStack stack) {
		ItemStack held = golem.getMainHandItem();
		if (held.isEmpty()) {
			golem.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack);
			golem.setGuaranteedDrop(net.minecraft.world.entity.EquipmentSlot.MAINHAND);
			return ItemStack.EMPTY;
		}
		if (!ItemStack.isSameItemSameComponents(held, stack)) return stack;
		int moved = Math.min(stack.getCount(), held.getMaxStackSize() - held.getCount());
		held.grow(moved);
		stack.shrink(moved);
		return stack;
	}
}
