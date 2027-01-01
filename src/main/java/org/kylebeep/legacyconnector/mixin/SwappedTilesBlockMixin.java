package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.core.SwappedTiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Holds what a vanilla block makes for the old mods' blocks with tile entities that run in it ({@link SwappedTiles}). */
@Mixin(Block.class)
public abstract class SwappedTilesBlockMixin implements SwappedTiles.Target {
    @Unique
    private SwappedTiles.Maker legacyconnector$tiles;

    @Override
    public SwappedTiles.Maker legacyconnector$tiles() {
        return legacyconnector$tiles;
    }

    @Override
    public void legacyconnector$setTiles(SwappedTiles.Maker maker) {
        legacyconnector$tiles = maker;
    }
}
