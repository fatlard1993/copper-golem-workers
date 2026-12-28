package justfatlard.copper_golem_workers.puzzle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Statues;
import justfatlard.pandorical.program.Program;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The room a puzzle is built in: thirteen blocks east to west and nine north to south, walled in
 * copper grate, with a gallery along its south side where the player and the foreman stand. Every
 * spot is measured from its north-west corner at floor height.
 */
record Room(ServerLevel level, BlockPos origin, List<CopperGolem> keeping) {
	static final int WIDTH = 13;
	static final int DEPTH = 9;
	/** Golems and the puzzle's own creatures carry this, and nothing else in an arena does. */
	static final String TAG = "copper-golem-workers.puzzle";
	/** What a level's golems run until the player gives them something better: watching whoever is near. */
	private static final Program IDLE = Program.parse("look at nearest player\nwait 20").program();

	/** The room of an arena whose middle is {@code center}, standing on the ground there. */
	static Room around(ServerLevel level, BlockPos center) {
		return new Room(level, center.offset(-WIDTH / 2, 0, -DEPTH / 2), List.of());
	}

	/** The same room, to be built again round the golems already in it: each goes back to where the level puts it, still running its program. */
	Room keepingGolems() {
		return new Room(level, origin, new ArrayList<>(golems()));
	}

	BlockPos at(int east, int up, int south) {
		return origin.offset(east, up, south);
	}

	/** Whether a block is part of the room: its floor, its walls, or anything in it. */
	boolean holds(BlockPos pos) {
		return pos.getX() >= origin.getX() - 1 && pos.getX() <= origin.getX() + WIDTH
			&& pos.getZ() >= origin.getZ() - 1 && pos.getZ() <= origin.getZ() + DEPTH
			&& pos.getY() >= origin.getY() - 1 && pos.getY() <= origin.getY() + 4;
	}

	AABB box() {
		return new AABB(Vec3.atCenterOf(at(-1, -1, -1)), Vec3.atCenterOf(at(WIDTH, 4, DEPTH))).inflate(0.5);
	}

	/** Swept bare: every block, golem, creature and dropped item of the last level gone, the floor and walls put back. */
	void clear() {
		for (Entity entity : level.getEntitiesOfClass(Entity.class, box().inflate(2),
				entity -> (entity.entityTags().contains(TAG) || entity instanceof ItemEntity) && !keeping.contains(entity))) {
			entity.discard();
		}
		for (int east = -1; east <= WIDTH; east++) {
			for (int south = -1; south <= DEPTH; south++) {
				// Containers first emptied, so breaking them spills nothing.
				for (int up = 4; up >= 0; up--) {
					BlockPos pos = at(east, up, south);
					if (level.getBlockEntity(pos) instanceof Container container) container.clearContent();
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				boolean edge = east == -1 || east == WIDTH || south == -1 || south == DEPTH;
				level.setBlock(at(east, -1, south), Blocks.POLISHED_TUFF.defaultBlockState(), Block.UPDATE_CLIENTS);
				if (edge) {
					for (int up = 0; up < 2; up++) level.setBlock(at(east, up, south), Blocks.COPPER_GRATE.waxed().unaffected().defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/** The animals that live on an arena's ground, come in over the wall: in a golem's way, and its nearest sheep. Nobody's pet. */
	void strays() {
		for (Animal animal : level.getEntitiesOfClass(Animal.class, box(), animal -> !animal.entityTags().contains(TAG) && !animal.hasCustomName()
				&& !animal.isLeashed() && !animal.isVehicle() && !(animal instanceof OwnableEntity pet && pet.getOwnerReference() != null))) {
			animal.discard();
		}
	}

	void set(int east, int up, int south, BlockState state) {
		level.setBlock(at(east, up, south), state, Block.UPDATE_ALL);
	}

	void set(int east, int up, int south, Block block) {
		set(east, up, south, block.defaultBlockState());
	}

	/** A crop put in with nothing asked of it yet: a new arena is still dark when its room is built, and in the dark a crop falls out of the ground. */
	void plant(int east, int south, BlockState crop) {
		level.setBlock(at(east, 0, south), crop, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	/** A container put down facing the gallery, holding these. */
	void container(int east, int south, Block block, ItemStack... items) {
		BlockState state = block.defaultBlockState();
		if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
		if (state.hasProperty(BlockStateProperties.FACING)) state = state.setValue(BlockStateProperties.FACING, Direction.UP);
		set(east, 0, south, state);
		if (level.getBlockEntity(at(east, 0, south)) instanceof Container container) {
			for (int slot = 0; slot < items.length && slot < container.getContainerSize(); slot++) container.setItem(slot, items[slot]);
		}
	}

	/** How many of an item a container on the floor holds. */
	int count(int east, int south, Item item) {
		if (!(level.getBlockEntity(at(east, 0, south)) instanceof Container container)) return 0;
		int total = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.is(item)) total += stack.getCount();
		}
		return total;
	}

	/** A golem of the level, waxed so it never weathers into a statue mid-puzzle, at the owner's service where there is one. */
	CopperGolem golem(int east, int south, @Nullable UUID owner) {
		if (!keeping.isEmpty()) return putBack(at(east, 0, south));
		CopperGolem golem = EntityTypes.COPPER_GOLEM.create(level, EntitySpawnReason.MOB_SUMMONED);
		if (golem == null) throw new IllegalStateException("no copper golem could be made");
		golem.snapTo(Vec3.atBottomCenterOf(at(east, 0, south)), 180F, 0F);
		golem.setPersistenceRequired();
		golem.addTag(TAG);
		golem.addTag(Statues.STAYS);
		Statues.wax(golem);
		if (owner != null) golem.setAttached(Owners.OWNER, owner);
		level.addFreshEntity(golem);
		Programs.assign(golem, IDLE);
		return golem;
	}

	/** The nearest kept golem set down at a spot of the level's, empty handed, its program from the top. */
	private CopperGolem putBack(BlockPos spot) {
		CopperGolem golem = keeping.stream().min(Comparator.comparingDouble(one -> one.distanceToSqr(Vec3.atBottomCenterOf(spot)))).orElseThrow();
		keeping.remove(golem);
		golem.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		golem.snapTo(Vec3.atBottomCenterOf(spot), 180F, 0F);
		Programs.restart(golem, spot);
		return golem;
	}

	/** A creature for the puzzle, kept from wandering off for good and swept up with the room. */
	<T extends Entity> T creature(EntityType<T> type, int east, int south) {
		T made = type.create(level, EntitySpawnReason.MOB_SUMMONED);
		if (made == null) throw new IllegalStateException("no " + type + " could be made");
		made.snapTo(Vec3.atBottomCenterOf(at(east, 0, south)), level.getRandom().nextFloat() * 360F, 0F);
		made.addTag(TAG);
		if (made instanceof net.minecraft.world.entity.Mob mob) mob.setPersistenceRequired();
		level.addFreshEntity(made);
		return made;
	}

	/** The creatures of a kind inside a stretch of the room, its corners included. */
	<T extends Entity> List<T> within(Class<T> type, int east1, int south1, int east2, int south2) {
		AABB area = new AABB(Vec3.atCenterOf(at(east1, 0, south1)), Vec3.atCenterOf(at(east2, 1, south2))).inflate(0.5);
		return level.getEntitiesOfClass(type, area, Entity::isAlive);
	}

	List<CopperGolem> golems() {
		return level.getEntitiesOfClass(CopperGolem.class, box(), golem -> golem.entityTags().contains(TAG));
	}
}
