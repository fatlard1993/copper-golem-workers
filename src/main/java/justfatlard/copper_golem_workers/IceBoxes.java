package justfatlard.copper_golem_workers;

import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import justfatlard.pandorical.work.Containers;

/**
 * An ice box as a sorting golem keeps one: food in it, and ice enough to keep the food. Lets Cook's, by a
 * block tag and by asking the box itself what goes in which slot, so nothing here names that mod's classes.
 */
final class IceBoxes {
	private IceBoxes() {}

	static final TagKey<Block> BLOCKS = TagKey.create(Registries.BLOCK, Main.id("ice_boxes"));
	/** Eaten, but not put by cold unless it is already kept there. */
	private static final TagKey<Item> NOT_FOR_THEM = TagKey.create(Registries.ITEM, Main.id("not_for_ice_boxes"));
	/** What Lets Cook keeps cold that is eaten as a block, or drunk. */
	private static final TagKey<Item> ALSO_FOOD = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("lets-cook-justfatlard", "ice_box_food"));

	/**
	 * How much of each a golem keeps in a box, and no more: with stackz an ice slot would swallow every block
	 * of ice there is. Fewer of what lasts longer.
	 */
	private static final Map<Item, Integer> KEPT = Map.of(
		Items.ICE, 16,
		Items.PACKED_ICE, 4,
		Items.BLUE_ICE, 1,
		Items.SNOW_BLOCK, 64,
		Items.SNOWBALL, 16);

	static boolean isIce(ItemStack stack) {
		return KEPT.containsKey(stack.getItem());
	}

	/** Food, to go to an ice box before anywhere else. */
	static boolean isFood(ItemStack stack) {
		return (stack.has(DataComponents.FOOD) || stack.is(ALSO_FOOD)) && !stack.is(NOT_FOR_THEM);
	}

	private static int iceSlot(Container box) {
		ItemStack ice = new ItemStack(Items.ICE);
		for (int slot = box.getContainerSize() - 1; slot >= 0; slot--) if (box.canPlaceItem(slot, ice)) return slot;
		return -1;
	}

	/** Down to a quarter of what is kept in it, or out. */
	static boolean isLow(Container box) {
		int slot = iceSlot(box);
		if (slot < 0) return false;
		ItemStack there = box.getItem(slot);
		return there.isEmpty() || isIce(there) && there.getCount() <= KEPT.get(there.getItem()) / 4;
	}

	/** How many of this ice the box is short of. */
	static int wants(Container box, ItemStack ice) {
		int slot = iceSlot(box);
		if (slot < 0 || !isIce(ice) || !box.canPlaceItem(slot, ice)) return 0;
		ItemStack there = box.getItem(slot);
		if (!there.isEmpty() && !ItemStack.isSameItemSameComponents(there, ice)) return 0;
		return Math.max(0, Math.min(KEPT.get(ice.getItem()), Containers.limit(box, ice)) - there.getCount());
	}

	/** Puts in what the box is short of, and returns the rest. */
	static ItemStack stock(Container box, ItemStack ice) {
		ItemStack left = ice.copy();
		int moved = Math.min(wants(box, ice), ice.getCount());
		if (moved == 0) return left;
		int slot = iceSlot(box);
		ItemStack in = left.split(moved);
		in.grow(box.getItem(slot).getCount());
		box.setItem(slot, in);
		box.setChanged();
		return left;
	}

	/** Whether any of this, not ice, would go in. */
	static boolean hasRoomFor(Container box, ItemStack stack) {
		if (isIce(stack)) return false;
		for (int slot = 0; slot < box.getContainerSize(); slot++) {
			ItemStack there = box.getItem(slot);
			if (!box.canPlaceItem(slot, stack)) continue;
			if (there.isEmpty() || ItemStack.isSameItemSameComponents(there, stack) && there.getCount() < Containers.limit(box, there)) return true;
		}
		return false;
	}
}
