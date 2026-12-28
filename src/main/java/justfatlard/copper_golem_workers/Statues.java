package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import justfatlard.copper_golem_workers.mixin.CopperGolemAccess;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperGolemStatueBlock;
import net.minecraft.world.level.block.entity.CopperGolemStatueBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jspecify.annotations.Nullable;

/**
 * A golem as a statue, to carry: the game's own copper golem statue, holding the golem's program and
 * what it held. Its owner turns it to one from its programs, or a program does with {@code statue}; it
 * is broken and carried as any statue is, and stacks with others of the same program holding the same.
 * Placed, it wakes at once, its placer's, running its program from the top with where it was placed as
 * home: a guard set down at its post, or a fighter dropped into a fight.
 *
 * <p>Kept on the statue as custom data rather than a component of this mod's own, because a statue is a
 * vanilla item and a client without this mod must still be able to hold one. Only a statue made this
 * way wakes when placed: one a golem weathered into on its own stays a statue, as the game has it.
 */
public final class Statues {
	private Statues() {}

	private static final String KEY = "copper_golem_workers";
	/** On a golem that is not to be carried off: a puzzle's, which nobody in the room could stand up again. */
	public static final String STAYS = "copper-golem-workers.stays";

	public static void register() {
		// The game's statue keeps only its name and pose when broken: the program goes with it too.
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (!(context.getOptional(LootContextParams.BLOCK_ENTITY) instanceof CopperGolemStatueBlockEntity statue)) return;
			CustomData data = statue.components().get(DataComponents.CUSTOM_DATA);
			if (data == null || !data.copyTag().contains(KEY)) return;
			for (ItemStack drop : drops) {
				if (!isStatue(drop)) continue;
				drop.set(DataComponents.CUSTOM_DATA, data);
				ItemLore lore = statue.components().get(DataComponents.LORE);
				if (lore != null) drop.set(DataComponents.LORE, lore);
			}
		});
	}

	/**
	 * Turns the golem into a statue where it stands, facing as it faces: false, and nothing done, where
	 * its block is not free to hold one (in water, or in a block).
	 */
	public static boolean become(ServerLevel level, CopperGolem golem) {
		if (golem.entityTags().contains(STAYS)) return false;
		BlockPos pos = golem.blockPosition();
		BlockState there = level.getBlockState(pos);
		if (!there.canBeReplaced() || !there.getFluidState().isEmpty()) return false;
		boolean waxed = ((CopperGolemAccess) golem).copperGolemWorkers$nextWeatheringTick() == WAXED;
		Block block = (waxed ? Blocks.COPPER_GOLEM_STATUE.waxed() : Blocks.COPPER_GOLEM_STATUE.weathering()).pick(golem.getWeatherState());
		level.setBlockAndUpdate(pos, block.defaultBlockState()
			.setValue(CopperGolemStatueBlock.POSE, CopperGolemStatueBlock.Pose.STANDING)
			.setValue(CopperGolemStatueBlock.FACING, Direction.fromYRot(golem.getYRot())));
		if (!(level.getBlockEntity(pos) instanceof CopperGolemStatueBlockEntity statue)) return false;
		statue.createStatue(golem);

		RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
		CompoundTag mine = new CompoundTag();
		mine.putBoolean("statue", true);
		List<Component> lore = new ArrayList<>();
		Programs.Assignment assignment = Programs.of(golem);
		if (assignment != null) {
			mine.store("program", Library.Saved.CODEC, assignment.program());
			lore.add(Component.literal("Runs " + assignment.program().name()).withStyle(assignment.program().colour() == null
				? ChatFormatting.GOLD : ChatFormatting.WHITE));
		}
		ItemStack held = golem.getMainHandItem();
		if (!held.isEmpty()) {
			mine.store("holding", ItemStack.CODEC, ops, held.copy());
			lore.add(Component.literal("Holding ").append(held.getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		CompoundTag tag = new CompoundTag();
		tag.put(KEY, mine);
		DataComponentMap.Builder components = DataComponentMap.builder().addAll(statue.components())
			.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		if (!lore.isEmpty()) components.set(DataComponents.LORE, new ItemLore(lore));
		statue.setComponents(components.build());
		statue.setChanged();

		golem.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		if (golem.isLeashed()) golem.dropLeash();
		golem.playSound(SoundEvents.COPPER_GOLEM_BECOME_STATUE);
		golem.discard();
		return true;
	}

	/**
	 * A statue placed: one made by {@link #become} wakes at once, its placer's ({@link Owners#building}
	 * holds who placed it), running its program from where it stands. Any other statue stays one.
	 */
	public static void placed(Level level, BlockPos pos) {
		if (!(level instanceof ServerLevel server) || !(server.getBlockEntity(pos) instanceof CopperGolemStatueBlockEntity statue) || !isMine(statue)) return;
		BlockState state = server.getBlockState(pos);
		CopperGolem golem = statue.removeStatue(state);
		if (golem == null) return;
		server.removeBlock(pos, false);
		server.addFreshEntity(golem);
	}

	/**
	 * A golem just out of a statue, by being placed or by an axe scraping it back as the game does: one
	 * made by {@link #become} takes back its copper, wax, program and what it held, homed where it now stands.
	 */
	public static void woke(CopperGolem golem, CopperGolemStatueBlockEntity statue, BlockState state) {
		CustomData data = statue.components().get(DataComponents.CUSTOM_DATA);
		CompoundTag mine = data == null ? null : data.copyTag().getCompound(KEY).orElse(null);
		if (mine == null) return;
		if (state.getBlock() instanceof CopperGolemStatueBlock block) {
			golem.setWeatherState(block.getWeatheringState());
			if (Blocks.COPPER_GOLEM_STATUE.waxed().pick(block.getWeatheringState()) == block) ((CopperGolemAccess) golem).copperGolemWorkers$setNextWeatheringTick(WAXED);
		}
		Owners.built(golem);
		RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, statue.getLevel().registryAccess());
		mine.read("holding", ItemStack.CODEC, ops).ifPresent(held -> {
			golem.setItemSlot(EquipmentSlot.MAINHAND, held);
			golem.setGuaranteedDrop(EquipmentSlot.MAINHAND);
		});
		Optional<Library.Saved> program = mine.read("program", Library.Saved.CODEC);
		program.ifPresent(saved -> Programs.assign(golem, saved, statue.getBlockPos()));
		golem.setPersistenceRequired();
	}

	/** The program a statue made by {@link #become} carries, or null: another item, a statue of a sorter, or one the game made. */
	public static Library.@Nullable Saved programOn(ItemStack stack) {
		if (!isStatue(stack)) return null;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		CompoundTag mine = data == null ? null : data.copyTag().getCompound(KEY).orElse(null);
		return mine == null ? null : mine.read("program", Library.Saved.CODEC).orElse(null);
	}

	private static boolean isMine(CopperGolemStatueBlockEntity statue) {
		CustomData data = statue.components().get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().contains(KEY);
	}

	private static boolean isStatue(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && item.getBlock().defaultBlockState().is(BlockTags.COPPER_GOLEM_STATUES);
	}

	/** The game's mark on a golem that will not weather, which honeycomb puts there. */
	private static final long WAXED = -2L;

	/** Waxed, as honeycomb leaves it: it never weathers into a statue on its own. */
	public static void wax(CopperGolem golem) {
		((CopperGolemAccess) golem).copperGolemWorkers$setNextWeatheringTick(WAXED);
	}
}
