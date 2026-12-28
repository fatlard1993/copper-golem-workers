package justfatlard.copper_golem_workers;

import java.util.UUID;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import org.jspecify.annotations.Nullable;

/**
 * Who a copper golem works for. Its rights are its owner's: what the owner may open, the golem may.
 *
 * <p>A golem is owned by the player who built it, or claimed by the first player to sneak-use it
 * with an empty hand while nobody owns it. One somebody owns stays theirs, and its owner doing the
 * same opens its programs ({@link ProgramScreen}), whose Record button becomes it ({@link Possession});
 * on a client without the screen, it becomes it straight away. A golem nobody owns is nobody: it opens
 * only what is open to everyone. A baby (baby-golems) is nobody's worker until it is grown.
 */
public final class Owners {
	private Owners() {}

	public static final AttachmentType<UUID> OWNER = AttachmentRegistry.createPersistent(Main.id("owner"), UUIDUtil.CODEC);

	/** lead-line's rope ends: copper golems, invisible and thoughtless, that are nobody's worker. */
	private static final String ROPE_HOLDER_TAG = "fence-posts.lead";
	/** baby-golems' babies: too young to work until they are grown. */
	private static final String BABY_TAG = "baby-golems.baby";

	/** The player building a golem right now, while their block goes down. */
	private static final ThreadLocal<@Nullable ServerPlayer> BUILDER = new ThreadLocal<>();

	public static @Nullable UUID of(CopperGolem golem) {
		return golem.getAttached(OWNER);
	}

	public static boolean isWorker(Entity entity) {
		return entity instanceof CopperGolem && !entity.entityTags().contains(ROPE_HOLDER_TAG) && !isBaby(entity);
	}

	private static boolean isBaby(Entity entity) {
		return entity.entityTags().contains(BABY_TAG);
	}

	/** Runs {@code placing} with {@code player} as whoever builds a golem it completes. */
	public static <T> T building(@Nullable ServerPlayer player, java.util.function.Supplier<T> placing) {
		ServerPlayer before = BUILDER.get();
		BUILDER.set(player);
		try {
			return placing.get();
		} finally {
			BUILDER.set(before);
		}
	}

	/** A golem just built: it is its builder's, when a player built it. */
	public static void built(CopperGolem golem) {
		ServerPlayer builder = BUILDER.get();
		if (builder != null && of(golem) == null) golem.setAttached(OWNER, builder.getUUID());
	}

	static void register() {
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand == InteractionHand.MAIN_HAND && entity instanceof CopperGolem && isBaby(entity)
					&& player.isShiftKeyDown() && player.getMainHandItem().isEmpty()) {
				if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
				server.sendOverlayMessage(Component.translatableWithFallback(
					"message.copper-golem-workers-justfatlard.too_young", "This copper golem is too young to work"));
				return InteractionResult.SUCCESS_SERVER;
			}
			if (hand != InteractionHand.MAIN_HAND || !(entity instanceof CopperGolem golem) || !isWorker(golem)) return InteractionResult.PASS;
			// A plain click is the program's when it says what a click does, anyone's click; otherwise the game's.
			if (!player.isShiftKeyDown()) {
				return player instanceof ServerPlayer server && Sorting.clicked(golem, server) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
			}
			// Sneaking with an empty hand opens its programs; sneaking with an item uses it the game's way.
			if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
			return player instanceof ServerPlayer server ? opened(server, golem) : InteractionResult.SUCCESS;
		});
	}

	/** A golem sneaked up to and clicked: its programs for its owner, and a new owner for one nobody owns. */
	public static InteractionResult opened(ServerPlayer player, CopperGolem golem) {
		if (player.getUUID().equals(of(golem)) && ProgramScreen.canShow(player)) {
			ProgramScreen.open(player, golem);
			return InteractionResult.SUCCESS_SERVER;
		}
		return claim(player, golem);
	}

	private static InteractionResult claim(ServerPlayer player, CopperGolem golem) {
		UUID owner = of(golem);
		if (owner == null) {
			golem.setAttached(OWNER, player.getUUID());
			player.sendOverlayMessage(Component.translatableWithFallback(
				"message.copper-golem-workers-justfatlard.claimed", "This copper golem works for you now"));
		} else if (owner.equals(player.getUUID())) {
			// Its owner, on a client with no program screen and so no Record button there: becomes it.
			if (!Possession.start(player, golem)) {
				player.sendOverlayMessage(Component.translatableWithFallback(
					"message.copper-golem-workers-justfatlard.busy", "Not now: one of you is busy"));
			}
		} else {
			String name = player.level().getServer().services().nameToIdCache().get(owner)
				.map(NameAndId::name).orElse("somebody else");
			player.sendOverlayMessage(Component.translatableWithFallback(
				"message.copper-golem-workers-justfatlard.theirs", "This copper golem works for %s", name));
		}
		return InteractionResult.SUCCESS_SERVER;
	}
}
