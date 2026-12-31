package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.core.LiquidLast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** What a mod's liquid does to an entity's motion comes after all the blocks it is in ({@link LiquidLast}). */
@Mixin(Entity.class)
public abstract class EntityLiquidLastMixin implements LiquidLast {
    @Unique
    private boolean legacyconnector$telling;
    @Unique
    private Runnable legacyconnector$waiting;

    @WrapMethod(method = "checkInsideBlocks")
    private void legacyconnector$liquidLast(Operation<Void> original) {
        LiquidLast.tell(this, original::call);
    }

    @Override
    public boolean legacyconnector$telling() {
        return legacyconnector$telling;
    }

    @Override
    public void legacyconnector$setTelling(boolean telling) {
        legacyconnector$telling = telling;
    }

    @Override
    public Runnable legacyconnector$waiting() {
        return legacyconnector$waiting;
    }

    @Override
    public void legacyconnector$setWaiting(Runnable motion) {
        legacyconnector$waiting = motion;
    }
}
