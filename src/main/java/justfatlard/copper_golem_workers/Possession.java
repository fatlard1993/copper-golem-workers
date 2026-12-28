package justfatlard.copper_golem_workers;

import justfatlard.pandorical.work.Containers;
import justfatlard.pandorical.work.Tool;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.program.ItemMatch;
import justfatlard.pandorical.program.Program;
import justfatlard.pandorical.program.Step;
import justfatlard.pandorical.program.Target;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers.TransportItemTarget;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Showing a golem what to do by being it for a minute.
 *
 * <p>Its owner presses Record on its program screen (or, on a client without one, sneak-uses it with an
 * empty hand) and becomes it: shrunk to its height so they see from
 * its eyes, with its reach, holding what it holds, and nothing else. The golem follows them, so
 * everyone else sees the golem at work. Everything they do goes through the golem's own hands: a
 * container gives a whole stack or takes what is held, with no screen; a block in hand is placed the
 * golem's way; left click breaks as a copper pickaxe does; the drop key throws the whole stack at what
 * they look at. Each is written down as a step, by
 * position. Holding sneak, or the minute running out, ends it: the player is put back where they
 * were with everything they had, the golem is given what was recorded, and the screen opens on it.
 *
 * <p>The player's own things are set aside on the player, saved: a crash or a disconnect in the
 * middle gives every item back the next time they are in the world.
 */
public final class Possession {
	private Possession() {}

	/** A minute: long enough for a routine, short enough to keep routines short enough to read. */
	private static final int LENGTH = 1200;
	/** Holding sneak this long ends it. */
	private static final int HOLD_TO_FINISH = 30;
	/** A golem's reach from its eyes, as near as a player's reach can say it. */
	private static final double REACH = 2.5;
	/** The id of every modifier this puts on a player. */
	private static final Identifier MODIFIER = Main.id("possessing");

	/** What the player had, and where they stood, kept while they are the golem; the game mode only where it was changed. */
	public record Stash(UUID golem, ResourceKey<Level> dimension, Vec3 returnTo, List<ItemStack> items, int selected, Optional<GameType> mode) {
		static final Codec<Stash> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			net.minecraft.core.UUIDUtil.CODEC.fieldOf("golem").forGetter(Stash::golem),
			ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(Stash::dimension),
			Vec3.CODEC.fieldOf("return_to").forGetter(Stash::returnTo),
			ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(Stash::items),
			Codec.INT.fieldOf("selected").forGetter(Stash::selected),
			GameType.CODEC.optionalFieldOf("mode").forGetter(Stash::mode)
		).apply(instance, Stash::new));
	}

	public static final AttachmentType<Stash> STASH = AttachmentRegistry.createPersistent(Main.id("stash"), Stash.CODEC);

	/** One recording under way: its golem, what has been done, and what it is in the middle of. */
	private static final class Live {
		final CopperGolem golem;
		final BlockPos home;
		final List<Step> steps = new ArrayList<>();
		final long endsAt;
		int held;
		@Nullable BlockPos breaking;
		float broken;
		@Nullable BlockPos onPlate;
		/** Until when something just said to them stays up, before the count goes over it. */
		long saidUntil;

		Live(CopperGolem golem, long endsAt) {
			this.golem = golem;
			this.home = golem.blockPosition();
			this.endsAt = endsAt;
		}
	}

	private static final Map<UUID, Live> LIVE = new HashMap<>();

	public static boolean isPossessed(CopperGolem golem) {
		for (Live live : LIVE.values()) {
			if (live.golem == golem) return true;
		}
		return false;
	}

	/** Told when a recording ends, however it ends, with the golem already given what was recorded and the player back as they were. */
	public interface Ended {
		void ended(ServerPlayer player, CopperGolem golem);
	}

	public static final Event<Ended> ENDED = EventFactory.createArrayBacked(Ended.class, all -> (player, golem) -> {
		for (Ended one : all) one.ended(player, golem);
	});

	/** Whether {@code golem} is the one {@code player} is being: they see out of it, so it is never drawn to them. */
	public static boolean isBeing(ServerPlayer player, CopperGolem golem) {
		Live live = LIVE.get(player.getUUID());
		return live != null && live.golem == golem;
	}

	public static boolean isPossessing(Player player) {
		return LIVE.containsKey(player.getUUID());
	}

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Possession::tick);
		// Not the networking DISCONNECT event, which can come on the network's thread. By now a gate may have
		// let go of whoever it held, so only a recording is ended: a stash still waiting stays on them.
		ServerPlayerEvents.LEAVE.register(player -> {
			if (isPossessing(player)) finish(player, true, false);
			ARRIVING.remove(player.getUUID());
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> arrived(handler.getPlayer()));
		ServerTickEvents.END_SERVER_TICK.register(Possession::letIn);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) finish(player, true, false);
		});
		// A singleplayer world opened after this one has none of this one's arrivals.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ARRIVING.clear());
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
			!(entity instanceof ServerPlayer player && isPossessing(player)) && !(entity instanceof CopperGolem golem && isPossessed(golem)));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player && isPossessing(player)) {
				finish(player, true);
				return false;
			}
			return true;
		});

		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
			player instanceof ServerPlayer server && isPossessing(server) ? useBlock(server, hand, hit) : InteractionResult.PASS);
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
			player instanceof ServerPlayer server && isPossessing(server) ? startBreaking(server, pos) : InteractionResult.PASS);
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !isPossessing(player));
		UseItemCallback.EVENT.register((player, level, hand) -> isPossessing(player) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> onEntity(player));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> onEntity(player));
	}

	/** Becomes the golem. Its owner only, one at a time, and only from beside it. */
	public static boolean start(ServerPlayer player, CopperGolem golem) {
		if (isPossessing(player) || isPossessed(golem) || player.hasAttached(STASH) || player.isPassenger() || player.isSleeping()) return false;
		if (player.level() != golem.level()) return false;

		Inventory inventory = player.getInventory();
		List<ItemStack> items = new ArrayList<>();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) items.add(inventory.getItem(slot).copy());
		boolean mayNotBreak = player.gameMode() == GameType.ADVENTURE;
		player.setAttached(STASH, new Stash(golem.getUUID(), player.level().dimension(), player.position(), items, inventory.getSelectedSlot(),
			mayNotBreak ? Optional.of(GameType.ADVENTURE) : Optional.empty()));
		// In adventure mode a client never says it is breaking anything. What may be broken is still the golem's to say.
		if (mayNotBreak) player.setGameMode(GameType.SURVIVAL);
		inventory.clearContent();
		inventory.setItem(inventory.getSelectedSlot(), golem.getMainHandItem().copy());
		golem.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);

		becomeSmall(player, golem);
		player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, LENGTH + 40, 0, false, false, false));
		player.teleportTo(golem.level() instanceof ServerLevel level ? level : (ServerLevel) player.level(),
			golem.getX(), golem.getY(), golem.getZ(), Set.of(), golem.getYRot(), player.getXRot(), true);

		Live live = new Live(golem, player.level().getGameTime() + LENGTH);
		LIVE.put(player.getUUID(), live);
		showOrHide(player);
		player.sendOverlayMessage(Component.translatableWithFallback(
			"message.copper-golem-workers-justfatlard.possessing", "You are the golem: show it what to do. Hold sneak to finish."));
		return true;
	}

	/** Asks afresh which entities the player is sent, for the golem to go from their view or come back to it. */
	private static void showOrHide(ServerPlayer player) {
		ServerLevel level = (ServerLevel) player.level();
		if (level.players().contains(player)) level.getChunkSource().move(player);
	}

	/** Said over the count of steps, long enough to read. */
	private static void tell(ServerPlayer player, String key, String words) {
		Live live = LIVE.get(player.getUUID());
		if (live != null) live.saidUntil = player.level().getGameTime() + 50;
		player.sendOverlayMessage(Component.translatableWithFallback("message.copper-golem-workers-justfatlard." + key, words));
	}

	private static InteractionResult onEntity(Player player) {
		if (!isPossessing(player)) return InteractionResult.PASS;
		if (player instanceof ServerPlayer server) {
			tell(server, "cannot_show", "This can't be shown: write it as a step after");
		}
		return InteractionResult.FAIL;
	}

	private static void becomeSmall(ServerPlayer player, CopperGolem golem) {
		double scale = golem.getBbHeight() / player.getBbHeight();
		modify(player, Attributes.SCALE, scale - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		AttributeInstance reach = player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
		if (reach != null) modify(player, Attributes.BLOCK_INTERACTION_RANGE, REACH - reach.getBaseValue(), AttributeModifier.Operation.ADD_VALUE);
	}

	private static void modify(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
			double amount, AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) return;
		instance.removeModifier(MODIFIER);
		// Transient: never saved, so a crash cannot leave a player small.
		instance.addTransientModifier(new AttributeModifier(MODIFIER, amount, operation));
	}

	private static void becomeYourself(ServerPlayer player) {
		for (var attribute : List.of(Attributes.SCALE, Attributes.BLOCK_INTERACTION_RANGE)) {
			AttributeInstance instance = player.getAttribute(attribute);
			if (instance != null) instance.removeModifier(MODIFIER);
		}
		player.removeEffect(MobEffects.INVISIBILITY);
	}

	private static void tick(MinecraftServer server) {
		if (LIVE.isEmpty()) return;
		for (UUID id : List.copyOf(LIVE.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			Live live = LIVE.get(id);
			if (player == null) {
				LIVE.remove(id);
				continue;
			}
			if (live.golem.isRemoved() || player.level() != live.golem.level()) {
				finish(player, true);
				continue;
			}
			ServerLevel level = (ServerLevel) player.level();

			// The golem goes where the player goes, holding what they hold, so others see the golem at it.
			live.golem.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
			live.golem.setYHeadRot(player.getYHeadRot());
			live.golem.setItemSlot(EquipmentSlot.MAINHAND, player.getMainHandItem().copy());
			live.golem.setDropChance(EquipmentSlot.MAINHAND, 0F);

			BlockPos feet = player.blockPosition();
			if (level.getBlockState(feet).getBlock() instanceof BasePressurePlateBlock) {
				if (!feet.equals(live.onPlate)) record(player, live, new Step.Walk(at(feet)));
				live.onPlate = feet;
			} else {
				live.onPlate = null;
			}

			if (live.breaking != null) keepBreaking(player, level, live);

			live.held = player.isShiftKeyDown() ? live.held + 1 : 0;
			long left = live.endsAt - level.getGameTime();
			if (live.held >= HOLD_TO_FINISH || left <= 0) {
				finish(player, true);
				continue;
			}
			if (left % 10 == 0 && level.getGameTime() >= live.saidUntil) {
				player.sendOverlayMessage(Component.translatableWithFallback(
					"message.copper-golem-workers-justfatlard.recording", "Recording: %s steps, %ss left. Hold sneak to finish.",
					live.steps.size(), left / 20));
			}
		}
	}

	// What the player does, done the golem's way.

	/**
	 * The drop key while possessing: the golem's whole stack, as a golem always carries one, thrown at the
	 * block looked at, or at the spot as far off as the golem reaches when nothing is. False when not
	 * possessing, for the key to do what it always does.
	 */
	public static boolean threw(ServerPlayer player) {
		Live live = LIVE.get(player.getUUID());
		if (live == null) return false;
		ItemStack held = player.getMainHandItem();
		if (held.isEmpty()) return true;
		double reach = player.blockInteractionRange();
		BlockPos toward = player.pick(reach, 0F, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
			? hit.getBlockPos()
			: BlockPos.containing(player.getEyePosition().add(player.getLookAngle().scale(reach)));
		record(player, live, new Step.Throw(at(toward)));
		Hands.toss((ServerLevel) player.level(), player, held, toward);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		return true;
	}

	private static InteractionResult useBlock(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
		Live live = LIVE.get(player.getUUID());
		ServerLevel level = (ServerLevel) player.level();
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		BlockEntity blockEntity = level.getBlockEntity(pos);
		TransportItemTarget container = blockEntity == null ? null : TransportItemTarget.tryCreatePossibleTarget(blockEntity, level);

		if (container != null) return takeOrPut(player, live, level, container);
		// A gate or trapdoor it never opens on its own way through: opening or shutting one is a step, the way
		// to what it works. Iron ones answer no hand.
		if (state.getBlock() instanceof ButtonBlock || state.getBlock() instanceof LeverBlock || state.getBlock() instanceof FenceGateBlock
				|| state.getBlock() instanceof TrapDoorBlock && !state.is(net.minecraft.world.level.block.Blocks.IRON_TRAPDOOR)) {
			record(player, live, new Step.Use(at(pos)));
			return InteractionResult.PASS;
		}
		// A wooden door it opens on its own way through; working one is not a step.
		if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock) {
			return InteractionResult.PASS;
		}
		ItemStack held = player.getMainHandItem();
		if (held.getItem() instanceof BlockItem) {
			BlockPos placed = Tool.placedAt(level, hit, held);
			if (Tool.place(level, held, placed, player.getBoundingBox())) {
				record(player, live, new Step.Place(at(placed)));
				return InteractionResult.SUCCESS_SERVER;
			}
			return InteractionResult.FAIL;
		}
		tell(player, "cannot_use", "A golem cannot use that");
		return InteractionResult.FAIL;
	}

	private static InteractionResult takeOrPut(ServerPlayer player, Live live, ServerLevel level, TransportItemTarget target) {
		if (!Access.mayOpenContainer(level, live.golem, target.pos(), target.state(), target.blockEntity())) {
			tell(player, "locked", "Locked against this golem");
			return InteractionResult.FAIL;
		}
		Container container = target.getBlockEntityContainer(level);
		if (container == null) return InteractionResult.FAIL;
		ItemStack held = player.getMainHandItem();
		int hand = player.getInventory().getSelectedSlot();
		if (held.isEmpty()) {
			int slot = Containers.firstSlot(container, stack -> true);
			if (slot < 0) {
				tell(player, "empty", "Nothing in it to take");
				return InteractionResult.FAIL;
			}
			ItemStack taken = Containers.takeWhole(container, slot);
			player.getInventory().setItem(hand, taken);
			record(player, live, new Step.Take(itemOf(taken), at(target.pos())));
		} else {
			ItemMatch item = itemOf(held);
			player.getInventory().setItem(hand, Containers.insert(container, held));
			record(player, live, new Step.Put(item, at(target.pos())));
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	private static InteractionResult startBreaking(ServerPlayer player, BlockPos pos) {
		Live live = LIVE.get(player.getUUID());
		ServerLevel level = (ServerLevel) player.level();
		BlockState state = level.getBlockState(pos);
		if (!Tool.canBreak(state, level, pos) || !Access.mayBreak(level, live.golem, pos, state)) return InteractionResult.FAIL;
		if (!pos.equals(live.breaking)) {
			live.breaking = pos.immutable();
			live.broken = 0F;
		}
		return InteractionResult.FAIL;
	}

	private static void keepBreaking(ServerPlayer player, ServerLevel level, Live live) {
		BlockPos pos = live.breaking;
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || !Hands.inReach(level, pos, state, player.getBoundingBox().inflate(1.0))) {
			level.destroyBlockProgress(player.getId(), pos, -1);
			live.breaking = null;
			return;
		}
		live.broken += Tool.progressPerTick(level, pos, state, player.getMainHandItem());
		if (live.broken < 1F) {
			level.destroyBlockProgress(player.getId(), pos, (int) (live.broken * 10F));
			return;
		}
		level.destroyBlockProgress(player.getId(), pos, -1);
		int hand = player.getInventory().getSelectedSlot();
		for (ItemStack drop : Tool.breakBlock(level, pos, live.golem, player.getMainHandItem(), player)) {
			ItemStack held = player.getInventory().getItem(hand);
			if (held.isEmpty()) {
				player.getInventory().setItem(hand, drop);
			} else if (ItemStack.isSameItemSameComponents(held, drop)) {
				held.grow(drop.getCount());
			} else {
				net.minecraft.world.level.block.Block.popResource(level, pos, drop);
			}
		}
		record(player, live, new Step.Break(at(pos)));
		live.breaking = null;
	}

	private static void record(ServerPlayer player, Live live, Step step) {
		if (live.steps.size() >= Program.MOST_STEPS) {
			tell(player, "full", "That is as long as a program gets");
			return;
		}
		live.steps.add(step);
	}

	private static Target at(BlockPos pos) {
		return new Target.At(pos.getX(), pos.getY(), pos.getZ());
	}

	private static ItemMatch itemOf(ItemStack stack) {
		return new ItemMatch(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), false);
	}

	// Ending.

	/**
	 * Ends a recording before something else takes or gives back all a player carries, a game's door or a
	 * level started over: what they hold until then is the golem's, and their own things are in the stash.
	 */
	public static void endFor(ServerPlayer player) {
		if (isPossessing(player)) finish(player, true, false);
	}

	static void finish(ServerPlayer player, boolean keep) {
		finish(player, keep, true);
	}

	/**
	 * Puts the player back as they were and, when {@code keep}, gives the golem what was recorded; when
	 * {@code staying}, the program screen opens on it for a player whose client has one. A player leaving
	 * gets no screen: nobody would see it, and nobody would close it.
	 */
	private static void finish(ServerPlayer player, boolean keep, boolean staying) {
		Live live = LIVE.remove(player.getUUID());
		@Nullable CopperGolem reopenOn = null;
		Library.@Nullable Saved reopenWith = null;
		if (live != null) {
			CopperGolem golem = live.golem;
			ServerLevel level = (ServerLevel) player.level();
			if (live.breaking != null) level.destroyBlockProgress(player.getId(), live.breaking, -1);

			// What is in the player's hand is the golem's; anything else picked up meanwhile is set down by it.
			Inventory inventory = player.getInventory();
			int hand = inventory.getSelectedSlot();
			golem.setItemSlot(EquipmentSlot.MAINHAND, inventory.getItem(hand).copy());
			golem.setGuaranteedDrop(EquipmentSlot.MAINHAND);
			for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
				if (slot != hand && !inventory.getItem(slot).isEmpty()) golem.spawnAtLocation(level, inventory.getItem(slot).copy());
			}
			inventory.clearContent();

			if (keep && !live.steps.isEmpty()) {
				Program program = new Program(live.steps);
				boolean[] kept = new boolean[1];
				Library.Saved saved = Library.keep(player, "Recorded", program.print(), kept);
				Programs.assign(golem, saved, live.home);
				if (kept[0] && staying && ProgramScreen.canShow(player)) {
					reopenOn = golem;
					reopenWith = saved;
				} else player.sendSystemMessage(kept[0]
					? Component.translatableWithFallback("message.copper-golem-workers-justfatlard.recorded",
						"Its program, kept as %s:\n%s", saved.name(), program.print().strip())
					: Component.translatableWithFallback("message.copper-golem-workers-justfatlard.recorded_full",
						"Its program, which the golem keeps; your programs are full, so it is not among them (delete one to make room):\n%s", program.print().strip()));
			} else {
				player.sendOverlayMessage(Component.translatableWithFallback(
					"message.copper-golem-workers-justfatlard.nothing", "Nothing recorded: it goes on as before"));
			}
		}
		recover(player);
		if (live != null) {
			showOrHide(player);
			ENDED.invoker().ended(player, live.golem);
		}
		// After recover, which puts the player back beside the golem, where the screen is used from.
		if (reopenOn != null) ProgramScreen.recorded(player, reopenOn, reopenWith);
	}

	/**
	 * Players with a stash still to give back, waiting until nothing holds them at the gate. Giving it
	 * back moves them to where they stood before they became the golem, and moving somebody held in
	 * spawn-lock's pen pulls them out of it.
	 */
	private static final Set<UUID> ARRIVING = new java.util.HashSet<>();

	/**
	 * Somebody joined: a stash left by a crash or a disconnect mid-recording is given back on a later
	 * tick, once nothing holds them. Never here, in the join itself: whatever holds them may not have
	 * said so yet, since the order join handlers run in is nobody's to choose.
	 */
	public static void arrived(ServerPlayer player) {
		becomeYourself(player);
		if (player.hasAttached(STASH)) ARRIVING.add(player.getUUID());
	}

	private static void letIn(MinecraftServer server) {
		if (ARRIVING.isEmpty()) return;
		for (UUID id : List.copyOf(ARRIVING)) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) {
				ARRIVING.remove(id);
				continue;
			}
			if (PandoricalApi.isHeld(player)) continue;
			ARRIVING.remove(id);
			recover(player);
		}
	}

	/**
	 * Gives back whatever a stash holds: at the end of a recording, or after a join once the player is
	 * free to play. A player held at the gate keeps their stash until they are let in.
	 */
	private static void recover(ServerPlayer player) {
		Stash stash = player.getAttached(STASH);
		becomeYourself(player);
		if (stash == null) return;
		if (PandoricalApi.isHeld(player)) {
			ARRIVING.add(player.getUUID());
			return;
		}
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack mine = slot < stash.items().size() ? stash.items().get(slot) : ItemStack.EMPTY;
			ItemStack there = inventory.getItem(slot);
			if (!there.isEmpty() && !mine.isEmpty()) player.spawnAtLocation((ServerLevel) player.level(), there.copy());
			if (!mine.isEmpty() || there.isEmpty()) inventory.setItem(slot, mine.copy());
		}
		inventory.setSelectedSlot(stash.selected());
		ServerLevel back = player.level().getServer().getLevel(stash.dimension());
		if (back != null) {
			player.teleportTo(back, stash.returnTo().x, stash.returnTo().y, stash.returnTo().z, Set.of(), player.getYRot(), player.getXRot(), true);
		}
		stash.mode().ifPresent(player::setGameMode);
		player.removeAttached(STASH);
	}
}
