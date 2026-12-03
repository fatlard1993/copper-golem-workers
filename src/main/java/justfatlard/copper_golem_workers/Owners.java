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
 * same becomes it ({@link Possession}); its owner using it with an empty hand, not sneaking, opens its
 * program ({@link ProgramScreen}). A golem nobody owns is nobody: it opens only what is open to
 * everyone.
 */
public final class Owners {
	private Owners() {}

	public static final AttachmentType<UUID> OWNER = AttachmentRegistry.createPersistent(Main.id("owner"), UUIDUtil.CODEC);

	/** lead-line's rope ends: copper golems, invisible and thoughtless, that are nobody's worker. */
	private static final String ROPE_HOLDER_TAG = "fence-posts.lead";

	/** The player building a golem right now, while their block goes down. */
	private static final ThreadLocal<@Nullable ServerPlayer> BUILDER = new ThreadLocal<>();

	public static @Nullable UUID of(CopperGolem golem) {
		return golem.getAttached(OWNER);
	}

	public static boolean isWorker(Entity entity) {
		return entity instanceof CopperGolem && !entity.entityTags().contains(ROPE_HOLDER_TAG);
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
			if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
			if (!(entity instanceof CopperGolem golem) || !isWorker(golem)) return InteractionResult.PASS;
			if (!player.isShiftKeyDown()) {
				// Vanilla hands over what a golem holds to an empty hand; only an empty-handed golem opens.
				if (!golem.getMainHandItem().isEmpty() || !player.getUUID().equals(of(golem))) return InteractionResult.PASS;
				if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
				if (!ProgramScreen.canShow(server)) return InteractionResult.PASS;
				ProgramScreen.open(server, golem);
				return InteractionResult.SUCCESS_SERVER;
			}
			if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
			return claim(server, golem);
		});
	}

	private static InteractionResult claim(ServerPlayer player, CopperGolem golem) {
		UUID owner = of(golem);
		if (owner == null) {
			golem.setAttached(OWNER, player.getUUID());
			player.sendOverlayMessage(Component.translatableWithFallback(
				"message.copper-golem-workers-justfatlard.claimed", "This copper golem works for you now"));
		} else if (owner.equals(player.getUUID())) {
			// Its owner, asking again: becomes it, to show it what to do.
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
