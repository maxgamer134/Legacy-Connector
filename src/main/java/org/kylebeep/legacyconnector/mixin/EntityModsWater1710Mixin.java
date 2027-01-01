package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.kylebeep.legacyconnector.core.ModsWater;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** The one place that tells the game an entity is in the water of a 1.7.10 mod, see {@link MaterialWater1710}. */
@Mixin(Entity.class)
public abstract class EntityModsWater1710Mixin implements ModsWater {
    @Shadow
    protected Object2DoubleMap<FluidType> forgeFluidTypeHeight;
    @Shadow
    private FluidType forgeFluidTypeOnEyes;
    @Unique
    private boolean legacyconnector$onlyModsWater;
    @Unique
    private boolean legacyconnector$eyesInModsWater;
    /** The tick the water last pushed in: an item looks twice in one, the old one did once. */
    @Unique
    private long legacyconnector$carriedAt = Long.MIN_VALUE;

    @WrapMethod(method = "updateFluidHeightAndDoFluidPushing()V")
    private void legacyconnector$modsWater(Operation<Void> original) {
        FluidType water = NeoForgeMod.WATER_TYPE.value();
        // what this put there is not the game's finding
        if (legacyconnector$onlyModsWater) forgeFluidTypeHeight.removeDouble(water);
        legacyconnector$onlyModsWater = false;
        original.call();
        if (!MaterialWater1710.any()) return;
        Entity self = (Entity) (Object) this;
        long now = self.level().getGameTime();
        double deep = MaterialWater1710.depth(self, now != legacyconnector$carriedAt);
        if (deep <= 0.0D) return;
        legacyconnector$carriedAt = now;
        if (MaterialWater1710.onlyPushed(self)) return;
        double games = forgeFluidTypeHeight.getDouble(water);
        legacyconnector$onlyModsWater = games <= 0.0D;
        forgeFluidTypeHeight.put(water, Math.max(games, deep));
    }

    @WrapMethod(method = "updateFluidOnEyes")
    private void legacyconnector$modsWaterOnEyes(Operation<Void> original) {
        original.call();
        legacyconnector$eyesInModsWater = forgeFluidTypeOnEyes.isAir() && MaterialWater1710.eyesIn((Entity) (Object) this);
        if (legacyconnector$eyesInModsWater) forgeFluidTypeOnEyes = NeoForgeMod.WATER_TYPE.value();
    }

    /** Nobody swam lying down; the look up and down would steer the swimmer as well. */
    @WrapMethod(method = "updateSwimming")
    private void legacyconnector$upright(Operation<Void> original) {
        if (legacyconnector$onlyModsWater) ((Entity) (Object) this).setSwimming(false);
        else original.call();
    }

    @Override
    public boolean legacyconnector$onlyModsWater() {
        return legacyconnector$onlyModsWater;
    }

    @Override
    public boolean legacyconnector$eyesInModsWater() {
        return legacyconnector$eyesInModsWater;
    }
}
