package justfatlard.copper_golem_workers;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import justfatlard.pandorical.api.Worker;
import justfatlard.pandorical.program.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers.ContainerInteractionState;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers.OnTargetReachedInteraction;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers.TransportItemTarget;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.WeatheringCopper;
import org.jspecify.annotations.Nullable;

/**
 * A copper golem as Pandorical's program runner drives it: walking by its brain, sorting by
 * {@link Sorting}, resting by the brain's cooldown, and opening chests with vanilla's animations.
 */
final class GolemWorker implements Worker {
	private final CopperGolem golem;
	private final float speed;
	private final Map<ContainerInteractionState, OnTargetReachedInteraction> animations;
	private final Sorting sorting;

	GolemWorker(CopperGolem golem, float speed, Map<ContainerInteractionState, OnTargetReachedInteraction> animations, Sorting sorting) {
		this.golem = golem;
		this.speed = speed;
		this.animations = animations;
		this.sorting = sorting;
	}

	@Override
	public LivingEntity body() {
		return golem;
	}

	@Override
	public @Nullable UUID owner() {
		return Owners.of(golem);
	}

	@Override
	public BlockPos home() {
		Programs.Assignment assignment = Programs.of(golem);
		return assignment == null ? golem.blockPosition() : assignment.home();
	}

	@Override
	public void walkToward(BlockPos pos) {
		BehaviorUtils.setWalkAndLookTargetMemories(golem, pos, speed, 0);
	}

	@Override
	public void walkToward(Entity target) {
		BehaviorUtils.setWalkAndLookTargetMemories(golem, target, speed, 0);
	}

	@Override
	public void lookAt(BlockPos pos) {
		golem.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(pos));
	}

	@Override
	public void lookAt(Entity target) {
		golem.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(target, true));
	}

	@Override
	public void stand() {
		Hands.stand(golem);
	}

	@Override
	public @Nullable BlockPos pathEnd(BlockPos pos) {
		return Hands.pathEnd(golem, pos);
	}

	@Override
	public void failed(String why) {
		Programs.failed(golem, why);
		golem.playSound(SoundEvents.COPPER_GOLEM_ITEM_NO_GET);
		sorting.forgetTarget(golem);
	}

	@Override
	public void hold(ItemStack stack) {
		golem.setItemSlot(EquipmentSlot.MAINHAND, stack);
		golem.setGuaranteedDrop(EquipmentSlot.MAINHAND);
	}

	@Override
	public boolean rest(int ticks) {
		golem.getBrain().setMemory(MemoryModuleType.TRANSPORT_ITEMS_COOLDOWN_TICKS, ticks);
		return true;
	}

	/** {@code exposed}, {@code weathered}, {@code oxidized}: its copper has weathered that far, or further. */
	@Override
	public boolean is(String word) {
		WeatheringCopper.WeatherState state;
		try {
			state = WeatheringCopper.WeatherState.valueOf(word.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return false;
		}
		return golem.getWeatherState().ordinal() >= state.ordinal();
	}

	@Override
	public boolean handles(Step step) {
		return step instanceof Step.Sort || step instanceof Step.Statue;
	}

	@Override
	public void showOpen(TransportItemTarget opened, ContainerInteractionState state, int ticks) {
		OnTargetReachedInteraction animation = animations.get(state);
		if (animation != null) animation.accept(golem, opened, ticks);
	}

	@Override
	public void closed() {
		golem.clearOpenedChestPos();
	}
}
