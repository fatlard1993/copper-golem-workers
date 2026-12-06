package justfatlard.copper_golem_workers.mixin;

import net.minecraft.world.entity.animal.golem.CopperGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** When a golem next weathers, which honeycomb sets to never: a statue keeps the wax, and gives it back. */
@Mixin(CopperGolem.class)
public interface CopperGolemAccess {
	@Accessor("nextWeatheringTick")
	long copperGolemWorkers$nextWeatheringTick();

	@Accessor("nextWeatheringTick")
	void copperGolemWorkers$setNextWeatheringTick(long tick);
}
