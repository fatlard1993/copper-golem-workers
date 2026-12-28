package justfatlard.copper_golem_workers;

import justfatlard.pandorical.work.Reach;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.item.ItemEntity;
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

	public static boolean inReach(ServerLevel level, BlockPos pos, BlockState state, AABB golemBox) {
		return Reach.inReach(level, pos, state, golemBox);
	}

	public static boolean canWork(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		return Reach.canWork(level, golem, pos, state);
	}

	/** Whether a path takes the golem to where the block is in reach. */
	public static boolean canGetTo(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		if (inReach(level, pos, state, golem.getBoundingBox())) return true;
		BlockPos end = pathEnd(golem, pos);
		if (end == null) return false;
		Vec3 feet = Vec3.atBottomCenterOf(end);
		return inReach(level, pos, state, golem.getBoundingBox().move(feet.subtract(golem.position())));
	}

	/** Where the golem's navigation would get it, walking toward {@code pos}, or null for nowhere. */
	public static @Nullable BlockPos pathEnd(CopperGolem golem, BlockPos pos) {
		Path path = golem.getNavigation().createPath(pos, 1);
		// Asked again for a place it was just asked for, the navigation answers with the path the golem is
		// walking, which may go somewhere else: stopped, it works the way out afresh.
		if (path != null && !pos.equals(path.getTarget())) {
			golem.getNavigation().stop();
			path = golem.getNavigation().createPath(pos, 1);
		}
		if (path == null) return null;
		Node end = path.getEndNode();
		return end == null ? null : end.asBlockPos();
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

	/** Which items lying about are a golem's alone to pick up; none unless a game says. */
	public static java.util.function.BiPredicate<net.minecraft.server.level.ServerPlayer, net.minecraft.world.entity.item.ItemEntity> golemsOnly = (player, item) -> false;

	public static void toss(ServerLevel level, LivingEntity thrower, ItemStack stack, BlockPos toward) {
		Reach.toss(level, thrower, stack, toward);
	}
}
