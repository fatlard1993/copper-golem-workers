package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What a golem has seen in the containers it opened, saved with it.
 *
 * <p>This is what vanilla's sorter lacks: it forgets everything after each delivery, so every item
 * starts the search again from the nearest chest. A golem with a ledger walks a held item straight
 * to the chest it remembers holding that item.
 *
 * <p>Only what it saw, when it opened the container. Players move things behind its back, so the
 * ledger is a guess to check on arrival, never a fact to act on blind: what it sees when it gets
 * there replaces the entry. An entry seen too long ago counts as not seen at all.
 */
public record Ledger(Map<GlobalPos, Seen> entries) {

	/** A day: long enough to be worth remembering, short enough that a rearranged room is relearned. */
	public static final long STALE_AFTER = 24000L;
	/** More chests than any golem's reach holds; past this, the oldest are forgotten. */
	private static final int MOST = 256;

	/**
	 * One container as it was seen: the items in it, the items it had a stack with room left of,
	 * whether it had an empty slot, and when.
	 */
	public record Seen(Set<Item> items, Set<Item> roomFor, boolean freeSlot, long at) {
		private static final Codec<Set<Item>> ITEMS = BuiltInRegistries.ITEM.byNameCodec().listOf()
			.xmap(LinkedHashSet::new, List::copyOf);

		static final Codec<Seen> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ITEMS.fieldOf("items").forGetter(Seen::items),
			ITEMS.fieldOf("room_for").forGetter(Seen::roomFor),
			Codec.BOOL.fieldOf("free_slot").forGetter(Seen::freeSlot),
			Codec.LONG.fieldOf("at").forGetter(Seen::at)
		).apply(instance, Seen::new));

		public static Seen of(Container container, long now) {
			Set<Item> items = new LinkedHashSet<>();
			Set<Item> roomFor = new LinkedHashSet<>();
			boolean freeSlot = false;
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (stack.isEmpty()) {
					freeSlot = true;
					continue;
				}
				items.add(stack.getItem());
				if (stack.getCount() < Containers.limit(container, stack)) roomFor.add(stack.getItem());
			}
			return new Seen(Set.copyOf(items), Set.copyOf(roomFor), freeSlot, now);
		}

		public boolean isEmpty() {
			return this.items.isEmpty();
		}

		/** Whether the held item had somewhere to go here: a stack of it with room, or an empty slot. */
		public boolean hadRoomFor(Item item) {
			return this.freeSlot || this.roomFor.contains(item);
		}
	}

	private record Entry(GlobalPos pos, Seen seen) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			GlobalPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
			Seen.CODEC.fieldOf("seen").forGetter(Entry::seen)
		).apply(instance, Entry::new));
	}

	private static final Codec<Ledger> CODEC = Entry.CODEC.listOf().xmap(
		list -> {
			Map<GlobalPos, Seen> map = new HashMap<>();
			for (Entry entry : list) map.put(entry.pos(), entry.seen());
			return new Ledger(Map.copyOf(map));
		},
		ledger -> ledger.entries.entrySet().stream().map(e -> new Entry(e.getKey(), e.getValue())).toList());

	public static final AttachmentType<Ledger> LEDGER = AttachmentRegistry.createPersistent(Main.id("ledger"), CODEC);

	static void register() {
		// The attachment registers itself when this class loads; Main touches it to make that happen.
	}

	/** What this golem last saw at {@code pos}, unless it has gone stale. */
	public static @Nullable Seen seen(CopperGolem golem, GlobalPos pos, long now) {
		Ledger ledger = golem.getAttached(LEDGER);
		if (ledger == null) return null;
		Seen seen = ledger.entries.get(pos);
		return seen == null || now - seen.at > STALE_AFTER ? null : seen;
	}

	/** Writes down what this golem sees in {@code container}, and returns it. */
	public static Seen look(CopperGolem golem, GlobalPos pos, Container container, long now) {
		Seen seen = Seen.of(container, now);
		Ledger ledger = golem.getAttached(LEDGER);
		Map<GlobalPos, Seen> next = new HashMap<>(ledger == null ? Map.of() : ledger.entries);
		next.put(pos, seen);
		if (next.size() > MOST) {
			List<Map.Entry<GlobalPos, Seen>> oldest = new ArrayList<>(next.entrySet());
			oldest.sort(Comparator.comparingLong(e -> e.getValue().at()));
			for (int i = 0; i < next.size() - MOST; i++) next.remove(oldest.get(i).getKey());
		}
		golem.setAttached(LEDGER, new Ledger(Map.copyOf(next)));
		return seen;
	}

	/** Forgets {@code pos}: there is no container there any more. */
	public static void forget(CopperGolem golem, GlobalPos pos) {
		Ledger ledger = golem.getAttached(LEDGER);
		if (ledger == null || !ledger.entries.containsKey(pos)) return;
		Map<GlobalPos, Seen> next = new HashMap<>(ledger.entries);
		next.remove(pos);
		golem.setAttached(LEDGER, new Ledger(Map.copyOf(next)));
	}
}
