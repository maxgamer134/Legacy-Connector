package org.kylebeep.legacyconnector.v1_20_1.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistryInternal;
import legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryManager;
import net.minecraft.core.Registry;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** What Forge handed a mod's hook in its registry callbacks ({@code GameData$BlockCallbacks} and the like), from what NeoForge passes ({@code mixin-targets.tsv}). */
public final class RegistryCallbacks1201 {
    private RegistryCallbacks1201() {}

    public static IForgeRegistryInternal<?> handle(Registry<?> registry) {
        return ForgeRegistryWrapper.of(registry);
    }

    public static RegistryManager running() {
        return RegistryManager.ACTIVE;
    }

    public static Block noBlock() {
        return null;
    }

    public static Item noItem() {
        return null;
    }

    public static PoiType noPoiType() {
        return null;
    }
}
