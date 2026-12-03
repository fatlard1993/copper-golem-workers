package justfatlard.copper_golem_workers;

import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.DyeColor;

/**
 * The knob atop a golem's rod, painted the colour of the program it runs, so a player can tell at a
 * glance which golem is doing what. A sorting golem's knob stays copper.
 *
 * <p>Drawn as a Pandorical overlay: a texture in the golem's own layout, clear but for the knob.
 * Players without Pandorical see plain copper. Overlays are not saved, so a golem is painted again
 * each time it loads.
 */
public final class Rods {
	private Rods() {}

	static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof CopperGolem golem && Owners.isWorker(golem)) show(golem);
		});
	}

	public static void show(CopperGolem golem) {
		DyeColor colour = colourOf(golem);
		if (colour == null) PandoricalApi.entityOverlays().clear(golem);
		else PandoricalApi.entityOverlays().set(golem, texture(colour));
	}

	/** The colour its knob wears, or null for copper. */
	public static DyeColor colourOf(CopperGolem golem) {
		Programs.Assignment assignment = Programs.of(golem);
		return assignment == null ? null : assignment.program().colour();
	}

	static Identifier texture(DyeColor colour) {
		return Main.id("textures/entity/rod/" + colour.getSerializedName() + ".png");
	}
}
