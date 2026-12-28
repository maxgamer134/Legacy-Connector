package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;

/**
 * 1.13's {@code IEntityMultiPart}, the entity a {@code MultiPartEntityPart} belongs to. 1.14 typed the part's field as the dragon and dropped the
 * interface; the dragon has it again with a 1.13.2 mod ({@code EnderDragonParts1132Mixin}). The methods keep their 1.13 ids.
 */
public interface MultiPart1132 {
    /** {@code getWorld()}. */
    default Level func_82194_d() {
        return ((Entity) this).level();
    }

    /** {@code attackEntityFromPart(part, source, amount)}. */
    default boolean func_70965_a(EnderDragonPart part, DamageSource source, float amount) {
        return this instanceof EnderDragon dragon && dragon.hurt(part, source, amount);
    }

    /** {@code part.parent}. */
    static MultiPart1132 parent(EnderDragonPart part) {
        return (Object) part.parentMob instanceof MultiPart1132 parent ? parent : null;
    }
}
