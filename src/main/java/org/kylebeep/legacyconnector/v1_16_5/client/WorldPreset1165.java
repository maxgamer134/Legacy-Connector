package org.kylebeep.legacyconnector.v1_16_5.client;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Registries1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyTranslatableComponent1182;

/**
 * Forward stage A1: 1.16's client {@code WorldPreset} (MCP {@code BiomeGeneratorTypeScreens}), one world type of the create-world screen. 1.19 moved the
 * world types into data ({@code worldgen/world_preset}); this stand-in names one of those by key. {@link #PRESETS} lists the vanilla types 1.21.1 still has,
 * with 1.16's description keys, then each Forge 36 world type a mod registered (made a data preset by {@code WorldTypePresets1165}), with Forge's key
 * {@code generator.<namespace>.<path>}. {@link #create} builds the world settings of that preset, as 1.16's did. Mods' own subclasses (1.16 presets
 * without a Forge world type) are not translated.
 */
public class WorldPreset1165 {
    /** 1.16's {@code WorldPreset.PRESETS}: read each time, so a world type registered later is listed too. */
    public static final List<WorldPreset1165> PRESETS = new AbstractList<>() {
        @Override
        public WorldPreset1165 get(int index) {
            return current().get(index);
        }

        @Override
        public int size() {
            return current().size();
        }

        /** Mods add their own preset here: 1.21.1 lists the data presets only, so it is not offered. */
        @Override
        public void add(int index, WorldPreset1165 preset) {
            com.mojang.logging.LogUtils.getLogger().info("Legacy Connector: the world type {} a mod adds in code is not offered", preset.description.getString());
        }
    };

    /** 1.16's {@code description}: a translatable component, as 1.16 made it (mods compare its key). */
    public final Component description;
    private final ResourceKey<WorldPreset> key;

    WorldPreset1165(ResourceKey<WorldPreset> key, String descriptionKey) {
        this.key = key;
        this.description = new LegacyTranslatableComponent1182(descriptionKey);
    }

    /** A mod's own preset class ({@code super("name")}); see {@link #PRESETS}. */
    protected WorldPreset1165(String name) {
        this(WorldPresets.NORMAL, "generator." + name);
    }

    /** Forge 40's {@code ForgeHooksClient.hasPresetEditor(preset)}: the game's own editors are those of the flat and the single biome world. */
    public static boolean hasPresetEditor(java.util.Optional<WorldPreset1165> preset) {
        return preset.isPresent() && (preset.get().key.equals(WorldPresets.FLAT) || preset.get().key.equals(WorldPresets.SINGLE_BIOME_SURFACE));
    }

    /** The data world preset this type stands for. */
    public ResourceKey<WorldPreset> key() {
        return key;
    }

    /** 1.16's {@code create(registries, seed, generateFeatures, generateBonusChest)}: the preset's dimensions with those options. */
    public WorldGenSettings create(RegistryAccess registries, long seed, boolean generateFeatures, boolean generateBonusChest) {
        Holder<WorldPreset> preset = registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(key);
        return new WorldGenSettings(new WorldOptions(seed, generateFeatures, generateBonusChest), preset.value().createWorldDimensions());
    }

    /** The listed type of that preset, or a new one described as Forge 36 described a world type. */
    static WorldPreset1165 of(ResourceKey<WorldPreset> key) {
        for (WorldPreset1165 p : current()) if (p.key.equals(key)) return p;
        ResourceLocation id = key.location();
        return new WorldPreset1165(key, "generator." + id.getNamespace() + "." + id.getPath());
    }

    private static volatile List<WorldPreset1165> list = List.of();
    private static volatile int forgeTypes = -1;

    private static List<WorldPreset1165> current() {
        List<ForgeWorldType1165> types = ForgeWorldType1165.all();
        if (types.size() == forgeTypes) return list;
        synchronized (WorldPreset1165.class) {
            if (types.size() == forgeTypes) return list;
            List<WorldPreset1165> out = new ArrayList<>();
            out.add(new WorldPreset1165(WorldPresets.NORMAL, "generator.default"));
            out.add(new WorldPreset1165(WorldPresets.FLAT, "generator.flat"));
            out.add(new WorldPreset1165(WorldPresets.LARGE_BIOMES, "generator.large_biomes"));
            out.add(new WorldPreset1165(WorldPresets.AMPLIFIED, "generator.amplified"));
            out.add(new WorldPreset1165(WorldPresets.SINGLE_BIOME_SURFACE, "generator.single_biome_surface"));
            out.add(new WorldPreset1165(WorldPresets.DEBUG, "generator.debug_all_block_states"));
            for (ForgeWorldType1165 type : types) {
                ResourceLocation id = Registries1165.worldTypeId(type);
                if (id == null) continue;   // made but never registered: 1.16 did not list it either
                out.add(new WorldPreset1165(ResourceKey.create(Registries.WORLD_PRESET, id), "generator." + id.getNamespace() + "." + id.getPath()));
            }
            list = List.copyOf(out);
            forgeTypes = types.size();
            return list;
        }
    }
}
