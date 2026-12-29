package justfatlard.copper_golem_workers;

import java.util.List;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copper golems as workers. For now, the sorter they already are, made to work: see {@link Sorting}.
 * Who a golem works for is {@link Owners}; what that lets it open is {@link Access}.
 */
public class Main implements ModInitializer {
	public static final String MOD_ID = "copper-golem-workers-justfatlard";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** What a sorting golem takes from. Copper chests by default. */
	public static final TagKey<Block> SOURCES = TagKey.create(Registries.BLOCK, id("sources"));
	/** What a sorting golem puts into. Chests and trapped chests by default. */
	public static final TagKey<Block> DESTINATIONS = TagKey.create(Registries.BLOCK, id("destinations"));

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		justfatlard.pandorical.api.PandoricalApi.commandHelp().describe("/golem", "Give the copper golem you are looking at a program, and share programs with other players");
		// What a golem keeps, registered before any world loads so saved golems read back.
		List.of(Owners.OWNER, Ledger.LEDGER, Programs.PROGRAM, Possession.STASH, Library.LIBRARY, Shelf.SHELF, LeftAlone.LEFT_ALONE);
		Owners.register();
		ServerLifecycleEvents.SERVER_STARTED.register(Likeness::rebuild);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> Likeness.rebuild(server));
		GolemCommand.register();
		Possession.register();
		ProgramScreen.register();
		Marking.register();
		Library.register();
		Sharing.register();
		Rods.register();
		Statues.register();
		// Isolated in its own class and only reached from here: it refers to Village Quests types
		// directly, so it must not load without that mod.
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("village-quests-justfatlard")) {
			justfatlard.copper_golem_workers.integration.GolemLessons.register();
		}
		LOGGER.info("[{}] Copper golems at work", MOD_ID);
	}
}
