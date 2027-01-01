package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.kylebeep.legacyconnector.core.MaterialLava;
import org.kylebeep.legacyconnector.core.ModsWater;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The one place that tells the game an entity is in the water or lava of a 1.7.10 or 1.12.2 mod, see {@link MaterialWater1710}, {@link MaterialLava} and
 * {@link FluidBridge1122#takeOut}.
 */
@Mixin(Entity.class)
public abstract class EntityModsWater1710Mixin implements ModsWater {
    @Shadow
    protected Object2DoubleMap<FluidType> forgeFluidTypeHeight;
    @Shadow
    private FluidType forgeFluidTypeOnEyes;
    @Unique
    private boolean legacyconnector$onlyModsWater;
    @Unique
    private boolean legacyconnector$onlyModsLava;
    @Unique
    private boolean legacyconnector$onlyWater1122;
    @Unique
    private boolean legacyconnector$fallsInLiquid;
    @Unique
    private boolean legacyconnector$eyesInModsWater;
    /** The tick the water last pushed in: an item looks twice in one, the old one did once. */
    @Unique
    private long legacyconnector$carriedAt = Long.MIN_VALUE;

    @WrapMethod(method = "updateFluidHeightAndDoFluidPushing()V")
    private void legacyconnector$modsWater(Operation<Void> original) {
        FluidType water = NeoForgeMod.WATER_TYPE.value(), lava = NeoForgeMod.LAVA_TYPE.value();
        // what this put there is not the game's finding
        if (legacyconnector$onlyModsWater || legacyconnector$onlyWater1122) forgeFluidTypeHeight.removeDouble(water);
        if (legacyconnector$onlyModsLava) forgeFluidTypeHeight.removeDouble(lava);
        legacyconnector$onlyModsWater = false;
        legacyconnector$onlyWater1122 = false;
        legacyconnector$onlyModsLava = false;
        legacyconnector$fallsInLiquid = false;
        original.call();
        Entity self = (Entity) (Object) this;
        double brine = FluidBridge1122.takeOut(self, forgeFluidTypeHeight), melt = MaterialLava.depth(self);
        if (brine > 0.0D || melt > 0.0D) {
            double gamesLava = forgeFluidTypeHeight.getDouble(lava), gamesWater = forgeFluidTypeHeight.getDouble(water);
            legacyconnector$fallsInLiquid = gamesLava <= 0.0D && gamesWater <= 0.0D;
            if (brine > 0.0D) {
                legacyconnector$onlyWater1122 = gamesWater <= 0.0D;
                forgeFluidTypeHeight.put(water, Math.max(gamesWater, brine));
            }
            if (melt > 0.0D) {
                legacyconnector$onlyModsLava = gamesLava <= 0.0D;
                forgeFluidTypeHeight.put(lava, Math.max(gamesLava, melt));
            }
        }
        if (!MaterialWater1710.any()) return;
        long now = self.level().getGameTime();
        double deep = MaterialWater1710.depth(self, now != legacyconnector$carriedAt);
        if (deep <= 0.0D) return;
        legacyconnector$carriedAt = now;
        if (MaterialWater1710.onlyPushed(self)) return;
        double known = forgeFluidTypeHeight.getDouble(water);
        legacyconnector$onlyModsWater = known <= 0.0D;
        forgeFluidTypeHeight.put(water, Math.max(known, deep));
    }

    @WrapMethod(method = "updateFluidOnEyes")
    private void legacyconnector$modsWaterOnEyes(Operation<Void> original) {
        original.call();
        legacyconnector$eyesInModsWater = forgeFluidTypeOnEyes.isAir() && MaterialWater1710.eyesIn((Entity) (Object) this);
        if (legacyconnector$eyesInModsWater) forgeFluidTypeOnEyes = NeoForgeMod.WATER_TYPE.value();
        else legacyconnector$eyesInModsWater = legacyconnector$eyesInWater1122();
    }

    @Unique
    private boolean legacyconnector$eyesInWater1122() {
        return FluidBridge1122.isHostedType(forgeFluidTypeOnEyes) && FluidBridge1122.isWaterType(forgeFluidTypeOnEyes)
                && !MaterialWater1710.onlyPushed((Entity) (Object) this);
    }

    /** {@code isInsideOfMaterial(Material.WATER)}: the fluid of a 1.12.2 mod keeps its own type, for the fog and for the breath. */
    @ModifyReturnValue(method = "isEyeInFluid", at = @At("RETURN"))
    private boolean legacyconnector$eyesByMaterial(boolean found, TagKey<Fluid> tag) {
        return found || tag == FluidTags.WATER && legacyconnector$eyesInWater1122();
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
    public boolean legacyconnector$onlyModsLava() {
        return legacyconnector$onlyModsLava;
    }

    @Override
    public boolean legacyconnector$fallsInLiquid() {
        return legacyconnector$fallsInLiquid;
    }

    @Override
    public boolean legacyconnector$eyesInModsWater() {
        return legacyconnector$eyesInModsWater;
    }
}
