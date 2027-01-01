package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.Set;

/**
 * The game classes that extended Forge's {@code ForgeRegistryEntry} up to 1.18.2 (the patches of Forge 36 and 40), by their names of today. A mod that
 * looks {@code getRegistryName} or {@code delegate} up by name on one of them, or on a class extending one, found it there; on any other class it did not.
 * Names only: a lookup may happen before game classes may load.
 */
public final class RegistryEntryClasses1182 {
    private static final Set<String> NAMES = Set.of(
            "net.minecraft.core.particles.ParticleType",
            "net.minecraft.sounds.SoundEvent",
            "net.minecraft.stats.StatType",
            "net.minecraft.world.effect.MobEffect",
            "net.minecraft.world.entity.EntityType",
            "net.minecraft.world.entity.ai.attributes.Attribute",
            "net.minecraft.world.entity.ai.memory.MemoryModuleType",
            "net.minecraft.world.entity.ai.sensing.SensorType",
            "net.minecraft.world.entity.ai.village.poi.PoiType",
            "net.minecraft.world.entity.decoration.PaintingVariant",
            "net.minecraft.world.entity.npc.VillagerProfession",
            "net.minecraft.world.entity.schedule.Activity",
            "net.minecraft.world.entity.schedule.Schedule",
            "net.minecraft.world.inventory.MenuType",
            "net.minecraft.world.item.Item",
            "net.minecraft.world.item.alchemy.Potion",
            "net.minecraft.world.item.crafting.RecipeSerializer",
            "org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment",
            "net.minecraft.world.level.biome.Biome",
            "net.minecraft.world.level.block.entity.BlockEntityType",
            "net.minecraft.world.level.block.state.BlockBehaviour",
            "net.minecraft.world.level.chunk.status.ChunkStatus",
            "net.minecraft.world.level.levelgen.carver.WorldCarver",
            "net.minecraft.world.level.levelgen.feature.Feature",
            "net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType",
            "net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderType",
            "net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType",
            "net.minecraft.world.level.material.Fluid");

    private RegistryEntryClasses1182() {}

    /** Whether the class is, extends or implements one of them. */
    public static boolean isEntry(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            if (NAMES.contains(c.getName())) return true;
            for (Class<?> i : c.getInterfaces()) if (isEntry(i)) return true;
        }
        return false;
    }
}
