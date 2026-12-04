package justfatlard.copper_golem_workers;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.pandorical.program.Draft;
import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.NoticeApi;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Programs passed between players: offered to one player as a notice they keep or turn down, or copied
 * out of the game as one line of text, steps between {@code ;}, which pastes back into a line of the text
 * view or into {@code /golem program set}.
 */
public final class Sharing {
	private Sharing() {}

	private static final String KIND = Main.MOD_ID + ":share";

	/** A program offered and not yet answered: a copy as it was when offered. */
	private record Offer(UUID from, String fromName, Library.Saved program, long until) {}

	/** By the player offered to, then by notice id. */
	private static final Map<UUID, Map<String, Offer>> OFFERS = new ConcurrentHashMap<>();

	static void register() {
		PandoricalApi.notices().onChoice(KIND, (player, id, choice) -> {
			Offer offer = take(player, id);
			if (offer != null && "keep".equals(choice)) keep(player, offer);
		});
		PandoricalApi.notices().onExpiry(KIND, Sharing::take);
		// An offer is for this world: singleplayer starts the next one in the same JVM.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> OFFERS.clear());
	}

	/** Offers {@code to} a copy of the program, in their notices, or in chat on a client without them. */
	public static void offer(ServerPlayer from, ServerPlayer to, Library.Saved program) {
		int seconds = PandoricalApi.notices().requestSeconds(from.level().getServer());
		String id = UUID.randomUUID().toString();
		OFFERS.computeIfAbsent(to.getUUID(), key -> new ConcurrentHashMap<>()).put(id,
			new Offer(from.getUUID(), from.getGameProfile().name(), program, from.level().getGameTime() + 20L * seconds));
		String asking = from.getGameProfile().name() + " shares the golem program " + program.name() + " with you";
		if (PandoricalApi.hasCapability(to, Capabilities.SCREENS)) {
			PandoricalApi.notices().offer(to, new NoticeApi.Notice(id, KIND, "minecraft:copper_ingot", asking,
				List.of(new NoticeApi.Choice("keep", "minecraft:lime_dye", "Keep it"), new NoticeApi.Choice("no", "minecraft:barrier", "No thanks")),
				seconds));
		} else {
			to.sendSystemMessage(Component.literal(asking + " ").append(Component.literal("[Keep it]").withStyle(style -> style
				.withColor(ChatFormatting.GREEN).withBold(true)
				.withClickEvent(new ClickEvent.RunCommand("/golem program keep " + id))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Keep a copy among your programs"))))));
		}
	}

	/** {@code /golem program keep <id>}: keeps an offer from chat. False when there is no such offer, or it ran out. */
	public static boolean keep(ServerPlayer player, String id) {
		Offer offer = take(player, id);
		if (offer == null) return false;
		keep(player, offer);
		return true;
	}

	private static @Nullable Offer take(ServerPlayer player, String id) {
		Map<String, Offer> offers = OFFERS.get(player.getUUID());
		Offer offer = offers == null ? null : offers.remove(id);
		if (offer == null || offer.until() < player.level().getGameTime()) return null;
		return offer;
	}

	private static void keep(ServerPlayer player, Offer offer) {
		Library.Saved kept = new Library.Saved(UUID.randomUUID(), Library.freeName(player, offer.program().name()),
			offer.program().colour(), offer.program().text());
		if (!Library.put(player, kept)) {
			player.sendSystemMessage(Component.literal("Your programs are full: delete one, and ask " + offer.fromName() + " to share it again"));
			return;
		}
		player.sendSystemMessage(Component.literal("Kept " + kept.name() + " among your programs"));
		ServerPlayer from = player.level().getServer().getPlayerList().getPlayer(offer.from());
		if (from != null) from.sendSystemMessage(Component.literal(player.getGameProfile().name() + " kept " + offer.program().name()));
	}

	/** The program's name and a [copy] to click for its steps on the clipboard, as one line. */
	public static Component copyable(Library.Saved program) {
		String line = Draft.oneLine(program.text());
		return Component.literal(program.name() + " ").append(Component.literal("[copy]").withStyle(style -> style
			.withColor(ChatFormatting.AQUA)
			.withClickEvent(new ClickEvent.CopyToClipboard(line))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal(line)))));
	}
}
