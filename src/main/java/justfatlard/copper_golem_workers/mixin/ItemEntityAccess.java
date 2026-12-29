package justfatlard.copper_golem_workers.mixin;

import java.util.UUID;
import net.minecraft.world.entity.item.ItemEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whose alone a dropped item is to pick up, as something given to a player with a full pack is theirs. */
@Mixin(ItemEntity.class)
public interface ItemEntityAccess {
	@Accessor("target")
	@Nullable UUID copperGolemWorkers$keptFor();
}
