package org.kylepitcock.legacyconnector.v1_16_5.newbiome;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import org.kylepitcock.legacyconnector.v1_16_5.world.DataBiomes1165;

/**
 * Forge 36's biome numbers, which 1.16 biome layers compute with: the game's biomes keep their 1.16 numbers (1.16's vanilla layers hard-code them; a
 * biome 1.18 folded into another answers with its first 1.16 number), every other biome (mods', 1.18+ ones) gets a number from 174 on: one asked
 * for before any world (a mod's registration) in the order asked, the rest in id order once a biome registry is seen. A number never changes. Used by 1.16 jars' calls to
 * {@code ForgeRegistry.getID/getValue/getKey} on the biome registry (forge-call-rewrites.tsv) and by {@code Layer.get}.
 */
public final class LegacyBiomeIds1165 {
    private static final int FIRST_OTHER = 174;
    private static final Object2IntOpenHashMap<ResourceLocation> IDS = new Object2IntOpenHashMap<>();
    private static final Int2ObjectOpenHashMap<ResourceLocation> KEYS = new Int2ObjectOpenHashMap<>();
    private static int next = FIRST_OTHER;
    private static boolean seeded;

    static {
        IDS.defaultReturnValue(-1);
        for (int i = 0; i < 256; i++) {
            ResourceKey<Biome> key = DataBiomes1165.byId(i);
            if (key == null) continue;
            KEYS.put(i, key.location());
            if (!IDS.containsKey(key.location())) IDS.put(key.location(), i);
        }
    }

    private LegacyBiomeIds1165() {
    }

    /** Numbers the registry's other biomes in id order, once (the first registry seen; later biomes are appended). */
    public static synchronized void seed(Registry<Biome> registry) {
        if (seeded || registry == null) return;
        seeded = true;
        List<ResourceLocation> others = new ArrayList<>();
        for (ResourceLocation id : registry.keySet()) if (!IDS.containsKey(id)) others.add(id);
        others.sort(null);
        for (ResourceLocation id : others) assign(id);
    }

    private static int assign(ResourceLocation id) {
        int n = next++;
        IDS.put(id, n);
        KEYS.put(n, id);
        return n;
    }

    /** The 1.16 number of a biome id. */
    public static synchronized int id(ResourceLocation id) {
        if (id == null) return -1;
        if (!seeded) seed(currentRegistry());
        int n = IDS.getInt(id);
        return n >= 0 ? n : assign(id);
    }

    /** The biome of a 1.16 number, or null. */
    public static synchronized ResourceKey<Biome> key(int id) {
        if (!seeded) seed(currentRegistry());
        ResourceLocation location = KEYS.get(id);
        return location == null ? null : ResourceKey.create(Registries.BIOME, location);
    }

    private static Registry<Biome> currentRegistry() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess().registry(Registries.BIOME).orElse(null);
        return lastRegistry;
    }

    private static volatile Registry<Biome> lastRegistry;

    /** The biome registry being loaded (a 1.16 biome source reads it while the data loads, before the server has one). */
    public static void loading(Registry<Biome> registry) {
        lastRegistry = registry;
    }

    // ---- Forge 36's numeric biome registry queries of 1.16 jars (forge-call-rewrites.tsv) -------------------------------------------------------------

    private static boolean biomes(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry<?> registry) {
        return registry == (Object) legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.BIOMES;
    }

    /** {@code ForgeRegistry.getID(value)}: on the biome registry the 1.16 number. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static int forgeGetID(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry registry, Object value) {
        if (!biomes(registry)) return registry.getID(value);
        if (value == null) return -1;
        ResourceLocation key = registry.getKey(value);
        // a biome a mod registered in code before any world: its id among the stand-in registry's entries
        if (key == null) {
            key = org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.keyBeforeWorld(Registries.BIOME, value);
        }
        return key == null ? -1 : id(key);
    }

    /** {@code ForgeRegistry.getID(id)}: on the biome registry the 1.16 number. */
    @SuppressWarnings("rawtypes")
    public static int forgeGetID(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry registry, ResourceLocation key) {
        if (!biomes(registry)) return registry.getID(key);
        return id(key);
    }

    /** {@code ForgeRegistry.getValue(number)}: on the biome registry the biome of a 1.16 number. */
    @SuppressWarnings("rawtypes")
    public static Object forgeGetValue(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry registry, int id) {
        if (!biomes(registry)) return registry.getValue(id);
        ResourceKey<Biome> key = key(id);
        return key == null ? null : registry.getValue(key.location());
    }

    /** {@code ForgeRegistry.getKey(number)}: on the biome registry the id of a 1.16 number. */
    @SuppressWarnings("rawtypes")
    public static ResourceLocation forgeGetKey(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry registry, int id) {
        if (!biomes(registry)) return registry.getKey(id);
        ResourceKey<Biome> key = key(id);
        return key == null ? null : key.location();
    }
}
