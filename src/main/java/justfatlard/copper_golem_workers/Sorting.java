package justfatlard.copper_golem_workers;

import justfatlard.copper_golem_workers.mixin.ItemEntityAccess;
import justfatlard.pandorical.program.Runner;
import justfatlard.pandorical.work.Containers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import justfatlard.pandorical.program.Program;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The copper golem's sorting, in place of vanilla's: take a whole stack from a copper chest and
 * walk it to where it belongs.
 *
 * <p>Where it belongs, in order: a chest the golem's {@link Ledger} says holds that item, then a
 * chest it has not looked in yet, then the chest whose items are most {@link Likeness like} it, then
 * an empty chest, which starts a category of its own. With none of those, the stack goes back to a
 * copper chest and is left there for a while, so one item with no home never stops the rest being
 * sorted.
 *
 * <p>Food goes to an {@link IceBoxes ice box} before any of those. With its hand empty, before it goes to
 * a copper chest, a golem sees to ice boxes low on ice and then to what lies about on the floor.
 *
 * <p>What is {@link LeftAlone left alone} it neither takes from, puts in nor picks up: such a container is
 * never in {@link #scan}, which everything it chooses comes from.
 *
 * <p>Extends vanilla's behaviour only to stand where it stood: the golem's brain is built with one,
 * and its animations and sounds are the callbacks vanilla hands it, used here unchanged.
 */
public final class Sorting extends TransportItemsBetweenContainers {
	private static final int HORIZONTAL_REACH = 32;
	private static final int VERTICAL_REACH = 8;
	/** How long a chest is held open, as vanilla does: its animations are timed to it. */
	static final int OPEN_TICKS = TARGET_INTERACTION_TIME;
	private static final int COOLDOWN = 140;
	/** Within this, a golem waits its turn at a chest somebody else has open. */
	private static final double QUEUE_DISTANCE = 3.0;
	/** Long enough to walk anywhere in reach; past it, the chest is out of reach for now. */
	private static final int WALK_GIVE_UP = 400;
	/** How long an item with no home is left where it was put back. */
	private static final long HOMELESS_FOR = 6000L;
	/** How long a chest out of reach, or a copper chest found empty, is passed over. */
	private static final long PASS_OVER_FOR = 200L;
	/** Paths tried for one choice before the rest wait for the next tick. */
	private static final int PATHS_PER_TICK = 4;
	/** Chests visited with one stack before it is taken to have no home. */
	private static final int MOST_VISITS = 24;
	/** How long a thing has lain on the floor before it is taken for left there: whoever dropped it may want it back. */
	private static final int LEFT_LYING = 200;
	/** A mob's own reach for items, out from its body. */
	private static final double PICK_UP_ACROSS = 1.0, PICK_UP_UP = 0.5;

	private enum Job { TAKE, PUT, RETURN, FETCH_ICE }

	/**
	 * The target's container as it stands now, a double chest whole. A target whose block has
	 * gone since it was chosen is an empty container: nothing to take, nowhere to put.
	 */
	private static Container containerOf(PathfinderMob body, Target at) {
		Container container = at.at().getBlockEntityContainer(body.level());
		return container != null ? container : new SimpleContainer(0);
	}

	private record Target(GlobalPos key, TransportItemTarget at, Job job) {
		BlockPos pos() {
			return this.at.pos();
		}
	}

	private final float speed;
	private final Map<ContainerInteractionState, OnTargetReachedInteraction> animations;
	private final Consumer<PathfinderMob> onTravelling;
	private final Predicate<TransportItemTarget> othersAtIt;

	/** Made on the first tick, which is when the golem it drives is known. */
	private @Nullable Runner runner;

	/** Each programmed golem's behaviour, so a click on it reaches the runner its program runs on. */
	private static final java.util.Map<CopperGolem, Sorting> RUNNING = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

	/**
	 * A player right-clicked the golem: true when its program has an {@code on click} for what their hand
	 * holds, which then runs; false, and the click is the game's, otherwise.
	 */
	static boolean clicked(CopperGolem golem, net.minecraft.server.level.ServerPlayer player) {
		Program program = Programs.programOf(golem);
		if (program == null || Runner.clickFor(program, player.getMainHandItem()) < 0) return false;
		Sorting sorting = RUNNING.get(golem);
		if (sorting != null && sorting.runner != null) return sorting.runner.clicked(program, player);
		// Not running yet, a golem only just made or resting between jobs: the click waits for it, and it is woken to take it.
		WAITING.put(golem, player);
		golem.getBrain().eraseMemory(MemoryModuleType.TRANSPORT_ITEMS_COOLDOWN_TICKS);
		return true;
	}

	/** A click on a golem whose behaviour had not yet run, kept for it to take up when it does. */
	private static final java.util.Map<CopperGolem, net.minecraft.server.level.ServerPlayer> WAITING =
		java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
	private @Nullable Target target;
	private @Nullable ContainerInteractionState showing;
	private int openTicks;
	private int walkTicks;
	private int visits;
	/** It got to none of those it looked for a way to this tick, and there are others. */
	private boolean moreToTry;
	private @Nullable GlobalPos takenFrom;
	private final Map<GlobalPos, Long> passOver = new HashMap<>();
	private final Set<GlobalPos> tookNone = new HashSet<>();
	private final Map<Item, Long> homeless = new HashMap<>();
	/** The item on the floor it is walking to. */
	private @Nullable ItemEntity goingFor;
	private final Map<ItemEntity, Long> outOfReach = new java.util.WeakHashMap<>();

	public Sorting(float speed, Map<ContainerInteractionState, OnTargetReachedInteraction> animations,
			Consumer<PathfinderMob> onTravelling, Predicate<TransportItemTarget> othersAtIt) {
		super(speed, state -> false, state -> false, HORIZONTAL_REACH, VERTICAL_REACH, animations, onTravelling, othersAtIt);
		this.speed = speed;
		this.animations = animations;
		this.onTravelling = onTravelling;
		this.othersAtIt = othersAtIt;
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, PathfinderMob body) {
		return body instanceof CopperGolem && !body.isLeashed();
	}

	@Override
	protected boolean canStillUse(ServerLevel level, PathfinderMob body, long timestamp) {
		return body.getBrain().getMemory(MemoryModuleType.TRANSPORT_ITEMS_COOLDOWN_TICKS).isEmpty()
			&& !body.isPanicking() && !body.isLeashed();
	}

	@Override
	protected void start(ServerLevel level, PathfinderMob body, long timestamp) {
		if (body.getNavigation() instanceof GroundPathNavigation navigation) navigation.setCanPathToTargetsBelowSurface(true);
	}

	@Override
	protected void stop(ServerLevel level, PathfinderMob body, long timestamp) {
		this.letGo(body);
		if (this.runner != null) this.runner.stop();
		if (body.getNavigation() instanceof GroundPathNavigation navigation) navigation.setCanPathToTargetsBelowSurface(false);
	}

	@Override
	protected void tick(ServerLevel level, PathfinderMob body, long timestamp) {
		CopperGolem golem = (CopperGolem) body;
		long now = level.getGameTime();
		// While a player is being it, it does nothing of its own.
		if (Possession.isPossessed(golem)) {
			if (this.target != null || this.goingFor != null) this.letGo(body);
			return;
		}
		// A golem with a program runs it, and sorts only when a step says to: then only what it holds.
		if (golem.tickCount % 100 == 0) Programs.refresh(golem);
		Program program = Programs.programOf(golem);
		if (program != null) {
			if (this.goingFor != null) this.letGo(body);
			if (this.runner == null) {
				this.runner = new Runner(new GolemWorker(golem, this.speed, this.animations, this));
				RUNNING.put(golem, this);
			}
			net.minecraft.server.level.ServerPlayer waiting = WAITING.remove(golem);
			if (waiting != null && !waiting.isRemoved()) this.runner.clicked(program, waiting);
			if (!this.runner.awaitsWorker()) {
				if (this.target != null) this.letGo(body);
				this.runner.tick(level, program);
				return;
			}
			if (this.runner.current() instanceof justfatlard.pandorical.program.Step.Statue) {
				this.letGo(body);
				if (!Statues.become(level, golem)) this.runner.stepFailed(level, "there was no room for it to stand as a statue");
				return;
			}
			if (golem.getMainHandItem().isEmpty()) {
				this.letGo(body);
				this.runner.stepDone();
				return;
			}
		}
		if (program == null) this.dropRunner(golem);
		if (this.target != null && !this.stillThere(level, golem, this.target)) this.letGo(body);
		if (program == null && this.target == null && golem.getMainHandItem().isEmpty()) {
			if (this.goingFor == null) {
				this.target = this.fetchIce(level, golem, now);
				if (this.target == null) this.goingFor = this.leftLying(level, golem, now);
				if (this.target != null || this.goingFor != null) this.onTravelling.accept(body);
			}
			if (this.goingFor != null) {
				this.pickUp(level, golem, this.goingFor, now);
				return;
			}
		}
		if (this.target == null) {
			this.moreToTry = false;
			this.target = this.choose(level, golem, now);
			if (this.target == null) {
				if (this.moreToTry) return;
				if (program != null && this.runner != null) this.runner.stepFailed(level, "there was nowhere to sort what it held");
				else body.getBrain().setMemory(MemoryModuleType.TRANSPORT_ITEMS_COOLDOWN_TICKS, COOLDOWN);
				return;
			}
			this.onTravelling.accept(body);
		}

		Target at = this.target;
		if (this.openTicks > 0) {
			this.keepOpen(level, golem, at, now);
			return;
		}
		boolean othersAtIt = this.othersAtIt.test(at.at());
		if (Hands.canWork(level, golem, at.pos(), at.at().state())) {
			if (othersAtIt) {
				Hands.stand(body);
				return;
			}
			this.openTicks = 1;
			this.showing = this.whatWillHappen(level, golem, at, now);
			this.keepOpen(level, golem, at, now);
			return;
		}
		if (othersAtIt && body.position().closerThan(Vec3.atCenterOf(at.pos()), QUEUE_DISTANCE)) {
			Hands.stand(body);
			return;
		}
		BehaviorUtils.setWalkAndLookTargetMemories(body, at.pos(), this.speed, 0);
		if (++this.walkTicks > WALK_GIVE_UP) {
			this.passOver.put(at.key(), now + PASS_OVER_FOR);
			this.letGo(body);
		}
	}

	/** Drops whatever the golem's program was in the middle of: it starts again from its top. */
	static void fromTheTop(CopperGolem golem) {
		Sorting sorting = RUNNING.get(golem);
		if (sorting != null) sorting.dropRunner(golem);
	}

	/** Copper chests, chests and ice boxes in reach that are not being passed over. */
	private List<Candidate> about(ServerLevel level, CopperGolem golem, net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag) {
		List<Candidate> found = new ArrayList<>(this.scan(level, golem, tag));
		found.removeIf(c -> this.tookNone.contains(c.key) || this.passOver.containsKey(c.key));
		found.sort(Comparator.comparingDouble(c -> c.distance));
		return found;
	}

	/** @param boxes those in range, the first of them low on ice and known to have a way to it; or none
	 *  @param looked how many ways it looked for to find that one */
	private record Thirsty(List<Container> boxes, int looked) {
		static final Thirsty NONE = new Thirsty(List.of(), 0);
	}

	private Thirsty thirsty(ServerLevel level, CopperGolem golem, long now) {
		List<Candidate> boxes = this.about(level, golem, IceBoxes.BLOCKS);
		if (boxes.stream().noneMatch(c -> IceBoxes.isLow((Container) c.blockEntity))) return Thirsty.NONE;
		int tried = 0;
		for (Candidate c : boxes) {
			if (!IceBoxes.isLow((Container) c.blockEntity)) continue;
			if (tried++ >= PATHS_PER_TICK) break;
			if (Hands.canGetTo(level, golem, c.blockEntity.getBlockPos(), c.blockEntity.getBlockState())) {
				boxes.remove(c);
				boxes.addFirst(c);
				return new Thirsty(boxes.stream().filter(each -> !this.passOver.containsKey(each.key)).map(each -> (Container) each.blockEntity).toList(), tried);
			}
			this.passOver.put(c.key, now + PASS_OVER_FOR);
		}
		return Thirsty.NONE;
	}

	private static boolean helps(List<Container> boxes, ItemStack ice) {
		return boxes.stream().anyMatch(box -> IceBoxes.isLow(box) && IceBoxes.wants(box, ice) > 0);
	}

	/** Where to get ice for a box low on it: a chest it remembers ice in, or one it has not looked in. */
	private @Nullable Target fetchIce(ServerLevel level, CopperGolem golem, long now) {
		this.passOver.values().removeIf(until -> until <= now);
		List<Container> boxes = this.thirsty(level, golem, now).boxes;
		if (boxes.isEmpty()) return null;
		List<Candidate> chests = new ArrayList<>(this.about(level, golem, Main.DESTINATIONS));
		chests.addAll(this.about(level, golem, Main.SOURCES));
		List<Candidate> known = new ArrayList<>(), unseen = new ArrayList<>();
		for (Candidate c : chests) {
			Ledger.Seen seen = Ledger.seen(golem, c.key, now);
			if (seen == null) unseen.add(c);
			else if (seen.items().stream().anyMatch(item -> helps(boxes, new ItemStack(item)))) known.add(c);
		}
		known.addAll(unseen);
		return this.firstReachable(level, golem, known, Job.FETCH_ICE, now);
	}

	/**
	 * As much ice as the boxes it can get to are short of, and no more. It looks for a way to few enough of
	 * them that it may take too little, and come back.
	 */
	private void takeIce(ServerLevel level, CopperGolem golem, Target at, long now) {
		Container container = containerOf(golem, at);
		Thirsty thirsty = this.thirsty(level, golem, now);
		List<Container> boxes = thirsty.boxes;
		// For the box it is sure of, before one it may have no way to.
		int slot = boxes.isEmpty() ? -1 : Containers.firstSlot(container, stack -> IceBoxes.wants(boxes.getFirst(), stack) > 0);
		if (slot < 0) slot = Containers.firstSlot(container, stack -> helps(boxes, stack));
		if (slot >= 0) {
			ItemStack ice = container.getItem(slot);
			int needed = IceBoxes.wants(boxes.getFirst(), ice);
			int looked = thirsty.looked;
			for (Container box : boxes.subList(1, boxes.size())) {
				if (needed >= ice.getCount() || looked >= PATHS_PER_TICK) break;
				int wants = IceBoxes.wants(box, ice);
				if (wants == 0) continue;
				looked++;
				BlockEntity there = (BlockEntity) box;
				if (Hands.canGetTo(level, golem, there.getBlockPos(), there.getBlockState())) needed += wants;
			}
			if (needed > 0) {
				this.nowHolds(golem, container.removeItem(slot, Math.min(needed, ice.getCount())), at.key());
				container.setChanged();
			} else {
				this.passOver.put(at.key(), now + PASS_OVER_FOR);
			}
		}
		Ledger.look(golem, at.key(), container, now);
	}

	private void nowHolds(CopperGolem golem, ItemStack stack, @Nullable GlobalPos from) {
		golem.setItemSlot(EquipmentSlot.MAINHAND, stack);
		golem.setGuaranteedDrop(EquipmentSlot.MAINHAND);
		this.takenFrom = from;
		this.tookNone.clear();
		this.passOver.clear();
		this.visits = 0;
	}

	/** The nearest thing left on the floor that it can get to, for a golem with a copper chest to put it in should it have no home. */
	private @Nullable ItemEntity leftLying(ServerLevel level, CopperGolem golem, long now) {
		this.outOfReach.values().removeIf(until -> until <= now);
		AABB area = new AABB(golem.blockPosition()).inflate(HORIZONTAL_REACH, VERTICAL_REACH, HORIZONTAL_REACH);
		List<ItemEntity> lying = new ArrayList<>(level.getEntitiesOfClass(ItemEntity.class, area,
			item -> isLeftLying(level, golem, item) && !this.outOfReach.containsKey(item)));
		if (lying.isEmpty()) return null;
		List<Candidate> chests = this.scan(level, golem, Main.SOURCES);
		lying.removeIf(item -> chests.stream().noneMatch(c -> hasRoomFor(c.blockEntity, item.getItem())));
		lying.sort(Comparator.comparingDouble(golem::distanceToSqr));
		for (ItemEntity item : lying.subList(0, Math.min(PATHS_PER_TICK, lying.size()))) {
			BlockPos pos = item.blockPosition();
			if (Hands.canGetTo(level, golem, pos, level.getBlockState(pos))) {
				this.walkTicks = 0;
				return item;
			}
			this.outOfReach.put(item, now + PASS_OVER_FOR);
		}
		return null;
	}

	/** Not one still floating, just dropped, kept for somebody, put there never to be picked up, or in an area left alone. */
	private static boolean isLeftLying(ServerLevel level, CopperGolem golem, ItemEntity item) {
		return item.isAlive() && item.onGround() && !item.isInWater() && !item.isPassenger() && item.tickCount >= LEFT_LYING
			&& !item.hasPickUpDelay() && item.getAge() >= 0 && ((ItemEntityAccess) item).copperGolemWorkers$keptFor() == null
			&& !LeftAlone.covers(level, golem, item.blockPosition());
	}

	private static boolean hasRoomFor(BlockEntity chest, ItemStack stack) {
		if (!(chest instanceof Container container)) return false;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack there = container.getItem(slot);
			if (there.isEmpty() || ItemStack.isSameItemSameComponents(there, stack)
				&& there.getCount() + stack.getCount() <= Containers.limit(container, there)) return true;
		}
		return false;
	}

	private void pickUp(ServerLevel level, CopperGolem golem, ItemEntity item, long now) {
		if (!isLeftLying(level, golem, item)) {
			this.letGo(golem);
			return;
		}
		if (golem.getBoundingBox().inflate(PICK_UP_ACROSS, PICK_UP_UP, PICK_UP_ACROSS).intersects(item.getBoundingBox())) {
			ItemStack stack = item.getItem().copy();
			golem.take(item, stack.getCount());
			item.discard();
			this.letGo(golem);
			this.nowHolds(golem, stack, null);
			return;
		}
		BehaviorUtils.setWalkAndLookTargetMemories(golem, item.blockPosition(), this.speed, 0);
		if (++this.walkTicks > WALK_GIVE_UP) {
			this.outOfReach.put(item, now + PASS_OVER_FOR);
			this.letGo(golem);
		}
	}

	/** Its program was taken away: a voyage it was on ends, and it hears no more horns. */
	private void dropRunner(CopperGolem golem) {
		if (this.runner == null) return;
		// quit came to Pandorical with sail; before it there was neither a voyage nor a horn to leave off.
		if (justfatlard.pandorical.program.Draft.VERBS.contains("sail")) this.runner.quit();
		else this.runner.stop();
		this.runner = null;
		RUNNING.remove(golem);
	}

	/** One tick at an open chest: look at it, stand still, play vanilla's animation, and at the end do it. */
	private void keepOpen(ServerLevel level, CopperGolem golem, Target at, long now) {
		if (!Hands.inReach(level, at.pos(), at.at().state(), golem.getBoundingBox().inflate(1.0))) {
			this.letGo(golem);
			return;
		}
		golem.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(at.pos()));
		Hands.stand(golem);
		OnTargetReachedInteraction animation = this.showing == null ? null : this.animations.get(this.showing);
		if (animation != null) animation.accept(golem, at.at(), this.openTicks);
		if (this.openTicks++ < OPEN_TICKS) return;

		switch (at.job()) {
			case TAKE -> this.take(golem, at, now);
			case PUT -> this.put(level, golem, at, now);
			case RETURN -> this.putBack(golem, at, now);
			case FETCH_ICE -> this.takeIce(level, golem, at, now);
		}
		this.letGo(golem);
	}

	/** Which of vanilla's animations to play, decided as the lid opens. */
	private ContainerInteractionState whatWillHappen(ServerLevel level, CopperGolem golem, Target at, long now) {
		Container container = containerOf(golem, at);
		return switch (at.job()) {
			case TAKE -> Containers.firstSlot(container, stack -> !this.isHomeless(stack.getItem(), now)) >= 0
				? ContainerInteractionState.PICKUP_ITEM : ContainerInteractionState.PICKUP_NO_ITEM;
			case PUT -> {
				// It sees what is in the chest as it opens it, which may be news.
				if (!isIceBox(at)) Ledger.look(golem, at.key(), container, now);
				List<Candidate> plan = this.plan(level, golem, golem.getMainHandItem(), now);
				yield !plan.isEmpty() && plan.getFirst().key.equals(at.key())
					? ContainerInteractionState.PLACE_ITEM : ContainerInteractionState.PLACE_NO_ITEM;
			}
			case RETURN -> ContainerInteractionState.PLACE_ITEM;
			case FETCH_ICE -> {
				List<Container> boxes = this.thirsty(level, golem, now).boxes;
				yield Containers.firstSlot(container, stack -> helps(boxes, stack)) >= 0
					? ContainerInteractionState.PICKUP_ITEM : ContainerInteractionState.PICKUP_NO_ITEM;
			}
		};
	}

	private void take(CopperGolem golem, Target at, long now) {
		Container container = containerOf(golem, at);
		int slot = Containers.firstSlot(container, stack -> !this.isHomeless(stack.getItem(), now));
		if (slot < 0) {
			this.passOver.put(at.key(), now + PASS_OVER_FOR);
		} else {
			this.nowHolds(golem, Containers.takeWhole(container, slot), at.key());
		}
		Ledger.look(golem, at.key(), container, now);
	}

	private void put(ServerLevel level, CopperGolem golem, Target at, long now) {
		if (this.showing != ContainerInteractionState.PLACE_ITEM) return;
		Container container = containerOf(golem, at);
		ItemStack held = golem.getMainHandItem();
		boolean stocking = isIceBox(at) && IceBoxes.isIce(held);
		ItemStack left = stocking ? IceBoxes.stock(container, held) : Containers.insert(container, held);
		golem.setItemSlot(EquipmentSlot.MAINHAND, left);
		if (!isIceBox(at)) Ledger.look(golem, at.key(), container, now);
		if (left.isEmpty()) this.delivered();
		else this.tookNone.add(at.key());
	}

	private static boolean isIceBox(Target at) {
		return at.at().state().is(IceBoxes.BLOCKS);
	}

	private void putBack(CopperGolem golem, Target at, long now) {
		Container container = containerOf(golem, at);
		ItemStack held = golem.getMainHandItem();
		this.homeless.put(held.getItem(), now + HOMELESS_FOR);
		ItemStack left = Containers.insert(container, held);
		golem.setItemSlot(EquipmentSlot.MAINHAND, left);
		Ledger.look(golem, at.key(), container, now);
		if (left.isEmpty()) this.delivered();
		else this.tookNone.add(at.key());
	}

	private void delivered() {
		this.tookNone.clear();
		this.passOver.clear();
		this.takenFrom = null;
		this.visits = 0;
	}

	private @Nullable Target choose(ServerLevel level, CopperGolem golem, long now) {
		this.passOver.values().removeIf(until -> until <= now);
		this.homeless.values().removeIf(until -> until <= now);

		ItemStack held = golem.getMainHandItem();
		if (held.isEmpty()) return this.firstReachable(level, golem, this.sources(level, golem, now), Job.TAKE, now);

		if (this.visits < MOST_VISITS) {
			Target put = this.firstReachable(level, golem, this.plan(level, golem, held, now), Job.PUT, now);
			if (put != null) {
				this.visits++;
				return put;
			}
			if (this.moreToTry) return null;
		}
		// Nowhere for it: back where it came from first, or any copper chest with room.
		List<Candidate> back = new ArrayList<>(this.scan(level, golem, Main.SOURCES));
		back.removeIf(c -> this.tookNone.contains(c.key) || this.passOver.containsKey(c.key));
		back.sort(Comparator.comparing((Candidate c) -> !c.key.equals(this.takenFrom)).thenComparingDouble(c -> c.distance));
		return this.firstReachable(level, golem, back, Job.RETURN, now);
	}

	/** Copper chests to take from, nearest first, leaving out any it saw holding only homeless items. */
	private List<Candidate> sources(ServerLevel level, CopperGolem golem, long now) {
		List<Candidate> found = new ArrayList<>(this.scan(level, golem, Main.SOURCES));
		found.removeIf(c -> {
			if (this.passOver.containsKey(c.key)) return true;
			Ledger.Seen seen = Ledger.seen(golem, c.key, now);
			return seen != null && !seen.isEmpty() && seen.items().stream().allMatch(item -> this.isHomeless(item, now));
		});
		found.sort(Comparator.comparingDouble(c -> c.distance));
		return found;
	}

	/**
	 * Where what it holds should go, best first: an ice box, if it is food or the ice one is short of;
	 * chests known to hold it, then chests not looked in, then the chests most like it, then empty ones.
	 * What only goes into food, as wheat does, is kept cold where some already is, or for want of a chest.
	 */
	private List<Candidate> plan(ServerLevel level, CopperGolem golem, ItemStack held, long now) {
		Item item = held.getItem();
		List<Candidate> cold = new ArrayList<>(), coldForWant = new ArrayList<>();
		for (Candidate c : this.about(level, golem, IceBoxes.BLOCKS)) {
			Container box = (Container) c.blockEntity;
			if (IceBoxes.isIce(held)) {
				if (IceBoxes.wants(box, held) > 0) cold.add(c);
			} else if (IceBoxes.hasRoomFor(box, held)) {
				(IceBoxes.isFood(held) || Containers.holds(box, held) ? cold : coldForWant).add(c);
			}
		}
		// The driest first, or the one with some of it already; each nearest first, as they came.
		cold.sort(Comparator.comparing(c -> IceBoxes.isIce(held) ? !IceBoxes.isLow((Container) c.blockEntity) : !Containers.holds((Container) c.blockEntity, held)));

		List<Candidate> holding = new ArrayList<>();
		List<Candidate> unseen = new ArrayList<>();
		List<Candidate> alike = new ArrayList<>();
		Map<Candidate, Likeness.Match> likeness = new HashMap<>();
		List<Candidate> empty = new ArrayList<>();

		for (Candidate c : this.scan(level, golem, Main.DESTINATIONS)) {
			if (this.tookNone.contains(c.key) || this.passOver.containsKey(c.key)) continue;
			Ledger.Seen seen = Ledger.seen(golem, c.key, now);
			if (seen == null) {
				unseen.add(c);
			} else if (seen.items().contains(item)) {
				if (seen.hadRoomFor(item)) holding.add(c);
			} else if (seen.isEmpty()) {
				empty.add(c);
			} else if (seen.freeSlot()) {
				Likeness.Match match = Likeness.of(item, seen.items());
				if (match.tier() != Likeness.Tier.NONE) {
					alike.add(c);
					likeness.put(c, match);
				}
			}
		}

		Comparator<Candidate> nearest = Comparator.comparingDouble(c -> c.distance);
		holding.sort(nearest);
		unseen.sort(nearest);
		alike.sort(Comparator.comparing((Candidate c) -> likeness.get(c)).reversed().thenComparing(nearest));
		empty.sort(nearest);

		List<Candidate> plan = new ArrayList<>(cold);
		plan.addAll(holding);
		plan.addAll(unseen);
		plan.addAll(alike);
		plan.addAll(coldForWant);
		plan.addAll(empty);
		return plan;
	}

	private @Nullable Target firstReachable(ServerLevel level, CopperGolem golem, List<Candidate> candidates, Job job, long now) {
		int tried = 0;
		for (Candidate c : candidates) {
			if (tried++ >= PATHS_PER_TICK) {
				this.moreToTry = true;
				break;
			}
			TransportItemTarget at = TransportItemTarget.tryCreatePossibleTarget(c.blockEntity, level);
			if (at != null && Hands.canGetTo(level, golem, at.pos(), at.state())) {
				this.walkTicks = 0;
				return new Target(c.key, at, job);
			}
			this.passOver.put(c.key, now + PASS_OVER_FOR);
		}
		return null;
	}

	private boolean stillThere(ServerLevel level, CopperGolem golem, Target target) {
		// A chest whose chunk has unloaded is let go rather than loaded again to look at.
		if (!level.hasChunkAt(target.pos())) return false;
		BlockEntity there = level.getBlockEntity(target.pos());
		if (there != target.at().blockEntity()) return false;
		BlockState state = there.getBlockState();
		boolean wanted = switch (target.job()) {
			case PUT -> state.is(Main.DESTINATIONS) || state.is(IceBoxes.BLOCKS);
			case FETCH_ICE -> state.is(Main.DESTINATIONS) || state.is(Main.SOURCES);
			case TAKE, RETURN -> state.is(Main.SOURCES);
		};
		if (!wanted) Ledger.forget(golem, target.key());
		return wanted && !LeftAlone.covers(level, golem, target.pos(), state) && Access.mayOpenContainer(level, golem, target.pos(), state, there);
	}

	private boolean isHomeless(Item item, long now) {
		Long until = this.homeless.get(item);
		return until != null && until > now;
	}

	/** One container in reach: the double chest's two halves are one, kept under its lower position. */
	private record Candidate(GlobalPos key, BlockEntity blockEntity, double distance) {}

	private List<Candidate> scan(ServerLevel level, CopperGolem golem, net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag) {
		BlockPos center = golem.blockPosition();
		AABB area = new AABB(center).inflate(HORIZONTAL_REACH, VERTICAL_REACH, HORIZONTAL_REACH);
		Map<GlobalPos, Candidate> found = new HashMap<>();
		int chunks = Math.floorDiv(HORIZONTAL_REACH, 16) + 1;
		for (ChunkPos chunkPos : ChunkPos.rangeClosed(ChunkPos.containing(center), chunks).toList()) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(chunkPos.x(), chunkPos.z());
			if (chunk == null) continue;
			for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
				BlockPos pos = blockEntity.getBlockPos();
				BlockState state = blockEntity.getBlockState();
				if (!state.is(tag) || !(blockEntity instanceof Container) || !area.contains(pos.getX(), pos.getY(), pos.getZ())) continue;
				if (LeftAlone.covers(level, golem, pos, state) || !Access.mayOpenContainer(level, golem, pos, state, blockEntity)) continue;
				GlobalPos key = new GlobalPos(level.dimension(), keyOf(pos, state));
				double distance = pos.distToCenterSqr(golem.position());
				Candidate already = found.get(key);
				if (already == null || distance < already.distance) found.put(key, new Candidate(key, blockEntity, distance));
			}
		}
		return List.copyOf(found.values());
	}

	static BlockPos keyOf(BlockPos pos, BlockState state) {
		BlockPos other = otherHalf(pos, state);
		return other.asLong() < pos.asLong() ? other : pos;
	}

	/** Where a double chest's other half is; {@code pos} itself for anything else. */
	static BlockPos otherHalf(BlockPos pos, BlockState state) {
		if (!(state.getBlock() instanceof ChestBlock) || state.getValueOrElse(ChestBlock.TYPE, ChestType.SINGLE) == ChestType.SINGLE) {
			return pos;
		}
		return ChestBlock.getConnectedBlockPos(pos, state);
	}

	/** Drops whatever it was walking to or had open, for the runner when a run fails. */
	void forgetTarget(CopperGolem golem) {
		this.letGo(golem);
	}

	private void letGo(PathfinderMob body) {
		Target at = this.target;
		if (at != null && body instanceof CopperGolem golem) {
			Container container = containerOf(golem, at);
			if (container.getEntitiesWithContainerOpen().contains(golem)) container.stopOpen(golem);
		}
		this.target = null;
		this.goingFor = null;
		this.showing = null;
		this.openTicks = 0;
		this.walkTicks = 0;
		this.onTravelling.accept(body);
		body.getNavigation().stop();
		body.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
	}


}
