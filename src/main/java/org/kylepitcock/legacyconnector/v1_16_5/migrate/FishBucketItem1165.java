package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyMobBucketItem;

/**
 * Forge 36's {@code FishBucketItem} (forward stage A1 renames the class here; 1.17 made it {@code MobBucketItem}, which also takes the empty sound): a
 * bucket holding an entity type, named by a supplier so a mod can name its own type before it is registered. The fish bucket's sound stands in for the
 * one 1.16 played; {@link LegacyMobBucketItem} spawns the entity when the bucket is emptied.
 */
public class FishBucketItem1165 extends LegacyMobBucketItem {
    public FishBucketItem1165(Supplier<?> entityType, Supplier<?> fluid, Item.Properties properties) {
        super(entityType, fluid, Entities1165.fishSound(), properties);
    }

    /** The deprecated constructor of the values themselves. */
    public FishBucketItem1165(EntityType<?> entityType, Fluid fluid, Item.Properties properties) {
        super(() -> entityType, () -> fluid, Entities1165.fishSound(), properties);
    }
}
