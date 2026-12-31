package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.material.Fluid;

/** Private fields of 1.20.1's (Forge's) classes that mixins of legacy mods shadow and 1.21.1 no longer has. */
public final class ShadowMembers1201 {
    private ShadowMembers1201() {}

    /** Forge's {@code BucketItem.fluidSupplier}. */
    public static Supplier<? extends Fluid> fluidSupplier(BucketItem bucket) {
        return () -> bucket.content;
    }

    /** Forge's {@code MobBucketItem.entityTypeSupplier}. */
    public static Supplier<? extends EntityType<?>> entityTypeSupplier(MobBucketItem bucket) {
        return () -> RoundCompat.fishType(bucket);
    }

    /** Forge's {@code MobBucketItem.emptySoundSupplier}. */
    public static Supplier<? extends SoundEvent> emptySoundSupplier(MobBucketItem bucket) {
        return () -> bucket instanceof LegacyMobBucketItem legacy ? legacy.getEmptySound() : bucket.emptySound;
    }
}
