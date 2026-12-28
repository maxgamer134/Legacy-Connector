package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.20.1's {@code SmallFireball} declared {@code isPickable} (false); 1.21.1 inherits it. Put back as a call of the inherited one ({@code E} row of
 * {@code forward/1.20.1/mixin-targets.tsv}), so mods' injections into it apply.
 */
@Mixin(value = SmallFireball.class, priority = 100)
public abstract class SmallFireballPickableLegacy1201Mixin extends Fireball {
    protected SmallFireballPickableLegacy1201Mixin(EntityType<? extends Fireball> type, Level level) {
        super(type, level);
    }

    @Override
    public boolean isPickable() {
        return super.isPickable();
    }
}
