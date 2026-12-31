package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import org.kylebeep.legacyconnector.core.LavaHop;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** The lava of 1.7.10 mods, which 1.7.10 found by its material ({@code Entity.handleLavaMovement}, {@code World.isMaterialInBB}); see {@link ModWater1710}. */
public final class ModLava1710 {
    private ModLava1710() {}

    /** Whether the entity is in a mod's lava. Asked several times a tick: the answer holds until the entity moves or the tick ends. */
    public static boolean touches(Entity legacy) {
        if (!ModWater1710.lava || legacy == null || legacy.mcc$entity == null) return false;
        var at = legacy.mcc$entity.position();
        long now = legacy.mcc$entity.level().getGameTime();
        if (legacy.mcc$lavaAt != at || legacy.mcc$lavaTick != now) {
            legacy.mcc$inLava = !Double.isNaN(ModWater1710.top(legacy, Material.lava, null));
            legacy.mcc$lavaAt = at;
            legacy.mcc$lavaTick = now;
        }
        return legacy.mcc$inLava;
    }

    /** How far the mod's lava the entity is in reaches above its feet, NaN for none. */
    public static double deep(Entity legacy) {
        return touches(legacy) ? ModWater1710.top(legacy, Material.lava, null) - legacy.mcc$entity.getY() : Double.NaN;
    }

    /**
     * What a mod's liquids did to a dropped item of the game, in every tick ({@code EntityItem.onUpdate}): water took it along, lava burned it and threw it up.
     * The blocks it touches hear of it only when it moves, which a modern item at rest does every fourth tick. A mod's own item does this itself.
     */
    public static void itemTick(ItemEntity item) {
        if (!ModWater1710.any() || item instanceof LegacyHost || item.isRemoved()) return;
        var view = EntityBridge.wrap(item);
        if (view == null) return;
        if (ModWater1710.carries(view)) item.hasImpulse = true;
        if (!ModWater1710.lava) return;
        if (touches(view)) {
            item.fallDistance *= 0.5F;
            if (!item.level().isClientSide) item.lavaHurt();
        }
        // its old position was the middle of its box (yOffset = height / 2)
        double up = item.getBbHeight() / 2.0D;
        if (!item.isRemoved() && LavaHop.looks(item, up)
                && ModWater1710.liquid(item.level().getBlockState(BlockPos.containing(item.getX(), item.getY() + up, item.getZ())), Material.lava) != null) LavaHop.hop(item);
    }
}
