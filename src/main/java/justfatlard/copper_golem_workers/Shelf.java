package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

/**
 * Programs shared with the whole server: published by a player, there for anyone to read, run or copy
 * whenever they like, whether or not the one who wrote it is on. Kept with the world, on the overworld.
 * Only the one who published a program, or an operator, takes it down.
 */
public final class Shelf {
	private Shelf() {}

	/**
	 * A published program and who published it. Its id is its own, never the program's it came from, which
	 * is still the author's to edit and must not be mistaken for it; {@code source} is that program, so
	 * publishing it again updates this.
	 */
	public record Shared(UUID id, UUID source, UUID author, String authorName, String name, @Nullable DyeColor colour, String text) {
		public static final Codec<Shared> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Shared::id),
			UUIDUtil.CODEC.fieldOf("source").forGetter(Shared::source),
			UUIDUtil.CODEC.fieldOf("author").forGetter(Shared::author),
			Codec.STRING.fieldOf("author_name").forGetter(Shared::authorName),
			Codec.STRING.fieldOf("name").forGetter(Shared::name),
			DyeColor.CODEC.optionalFieldOf("colour").forGetter(shared -> java.util.Optional.ofNullable(shared.colour())),
			Codec.STRING.fieldOf("text").forGetter(Shared::text)
		).apply(instance, (id, source, author, authorName, name, colour, text) -> new Shared(id, source, author, authorName, name, colour.orElse(null), text)));

		/** As a program a golem runs. */
		public Library.Saved program() {
			return new Library.Saved(this.id, this.name, this.colour, this.text);
		}
	}

	public static final AttachmentType<List<Shared>> SHELF = AttachmentRegistry.create(Main.id("shelf"),
		builder -> builder.persistent(Shared.CODEC.listOf()));

	/** How many the server keeps, all players together. */
	public static final int MOST = 64;

	public static List<Shared> all(MinecraftServer server) {
		List<Shared> shelf = server.overworld().getAttached(SHELF);
		return shelf == null ? List.of() : shelf;
	}

	public static @Nullable Shared find(MinecraftServer server, UUID id) {
		for (Shared shared : all(server)) {
			if (shared.id().equals(id)) return shared;
		}
		return null;
	}

	/** Publishes the player's program, or updates what they published from it before; why not, when the server is full. */
	public static @Nullable String publish(ServerPlayer player, Library.Saved program) {
		MinecraftServer server = player.level().getServer();
		List<Shared> shelf = new ArrayList<>(all(server));
		for (int i = 0; i < shelf.size(); i++) {
			Shared before = shelf.get(i);
			if (before.source().equals(program.id()) && before.author().equals(player.getUUID())) {
				shelf.set(i, new Shared(before.id(), program.id(), player.getUUID(), player.getGameProfile().name(), program.name(), program.colour(), program.text()));
				server.overworld().setAttached(SHELF, List.copyOf(shelf));
				return null;
			}
		}
		if (shelf.size() >= MOST) return "The server's programs are full";
		shelf.add(new Shared(UUID.randomUUID(), program.id(), player.getUUID(), player.getGameProfile().name(), program.name(), program.colour(), program.text()));
		server.overworld().setAttached(SHELF, List.copyOf(shelf));
		return null;
	}

	public static boolean mayRemove(ServerPlayer player, Shared shared) {
		return shared.author().equals(player.getUUID()) || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static void remove(MinecraftServer server, UUID id) {
		List<Shared> shelf = new ArrayList<>(all(server));
		if (shelf.removeIf(shared -> shared.id().equals(id))) server.overworld().setAttached(SHELF, List.copyOf(shelf));
	}
}
