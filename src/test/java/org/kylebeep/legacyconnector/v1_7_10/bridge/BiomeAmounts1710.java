package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager;
import org.kylebeep.legacyconnector.core.worldgen.BiomeAmounts;
import org.kylebeep.legacyconnector.core.worldgen.OldBiomeMap;
import org.kylebeep.legacyconnector.core.worldgen.SimMods;

/**
 * 1.7.10's side of {@link BiomeAmounts}. Lines: {@code <WARM|COOL|ICY|DESERT>[+...] <weight> <biome class> [MOUNTAIN]} for an entry of Forge's lists,
 * {@code special <place>[+...] <number> <biome class> [MOUNTAIN]} for a biome a coremod's hook gives the layer's special places (it keeps rivers out),
 * {@code shore <biome class> <biome class>} for the second one between the first and the sea.
 */
@SuppressWarnings("unchecked")
public final class BiomeAmounts1710 implements BiomeAmounts.Side {
    private final Map<Integer, String> names = new HashMap<>();
    private final java.util.Set<Integer> dry = new java.util.HashSet<>();
    private final Map<Integer, Integer> shores = new HashMap<>();
    /** Place and number to the biome's id. */
    private static final Map<Integer, Integer> SPECIAL = new HashMap<>();

    public BiomeAmounts1710(List<String> lines, List<Path> jars) throws Exception {
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE);
        var mods = new SimMods(jars);
        mods.setup(jars.get(0).toAbsolutePath().getParent(), new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLPreInitializationEvent(
                (legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer) null));
        int id = 180;
        for (String line : lines) {
            var w = line.trim().split(" +");
            boolean special = w[0].equals("special"), shore = w[0].equals("shore");
            var b = (BiomeGenBase) mods.make(Class.forName(w[special ? 3 : 2], true, mods.loader), id++);
            var owner = BiomeGenBase.class.getField("mcc$owner");
            owner.setAccessible(true);
            owner.set(b, "sim");
            if (b.biomeID != id - 1) throw new IllegalStateException(line + ": id " + b.biomeID);
            BiomeGenBase.getBiomeGenArray()[b.biomeID] = b;
            names.put(b.biomeID, b.getClass().getSimpleName());
            if (line.endsWith(" MOUNTAIN")) BiomeDictionary.registerBiomeType(b, BiomeDictionary.Type.MOUNTAIN);
            System.out.println("AMOUNT " + line + ": height " + b.rootHeight + ", variation " + b.heightVariation);
            if (shore) {
                for (var e : names.entrySet()) if (w[1].endsWith("." + e.getValue())) shores.put(e.getKey(), b.biomeID);
                dry.add(b.biomeID);
                legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayerShore.mcc$shoreHook = (biome, planned) -> shores.getOrDefault(biome, planned);
                continue;
            }
            for (String place : w[special ? 1 : 0].split("\\+")) {
                if (special) SPECIAL.put(Integer.parseInt(place) << 8 | Integer.parseInt(w[2]), b.biomeID);
                else BiomeManager.addBiome(BiomeManager.BiomeType.valueOf(place), new BiomeManager.BiomeEntry(b, Integer.parseInt(w[1])));
            }
            if (special) dry.add(b.biomeID);
        }
        if (!SPECIAL.isEmpty()) hooks();
    }

    public static int hot(int special) { return special(0, special); }

    public static int hot2(int special) { return special(1, special); }

    public static int warm(int special) { return special(2, special); }

    public static int cool(int special) { return special(3, special); }

    /** The river layer's hook: none through the special biomes, the game's own elsewhere. */
    public static void river(int[] biomes, int[] rivers, int[] out, int i) {
        out[i] = SPECIAL.containsValue(biomes[i]) ? biomes[i] : rivers[i] & 255;
    }

    private static int special(int place, int special) {
        Integer id = SPECIAL.get(place << 8 | special);
        return id != null ? id : new int[] {BiomeGenBase.mesaPlateau.biomeID, BiomeGenBase.mesaPlateau_F.biomeID, BiomeGenBase.jungle.biomeID, BiomeGenBase.megaTaiga.biomeID}[place];
    }

    private static void hooks() throws Exception {
        String[] methods = {"hot", "hot2", "warm", "cool"};
        for (int i = 0; i < methods.length; i++) hook(CoremodSitesGen.SPECIAL_BIOME[i], BiomeAmounts1710.class.getMethod(methods[i], int.class), "(I)I");
        hook(CoremodSitesGen.RIVER_MIX, BiomeAmounts1710.class.getMethod("river", int[].class, int[].class, int[].class, int.class), "([I[I[II)V");
        if (CoremodSitesGen.specialBiome(2, 21, 3) != BiomeGenBase.jungle.biomeID) throw new IllegalStateException("the hooks are not asked");
    }

    /** Lists a hook as the loader does for a coremod, and has it called without the mod's loading; the answer takes it away again. */
    static AutoCloseable hook(CoremodSites.Site site, Method m, String descriptor) throws Exception {
        return hook(site, m, descriptor, "");
    }

    static AutoCloseable hook(CoremodSites.Site site, Method m, String descriptor, String op) throws Exception {
        Class<?> bound = Class.forName(CoremodSites.class.getName() + "$Bound");
        var make = bound.getDeclaredConstructors()[0];
        make.setAccessible(true);
        int count = m.getParameterCount();
        int[] order = new int[count];
        for (int i = 0; i < count; i++) order[i] = i;
        var handle = java.lang.invoke.MethodHandles.lookup().unreflect(m).asSpreader(Object[].class, count).asType(java.lang.invoke.MethodType.methodType(Object.class, Object[].class));
        Object all = java.lang.reflect.Array.newInstance(bound, 1);
        java.lang.reflect.Array.set(all, 0, make.newInstance(m.getName(), handle, order, new Class<?>[count], new Object[count], false, null, null, op));
        var listed = new CoremodSites.Listed("sim", "sim", m.getName(), descriptor, "");
        var ready = CoremodSites.class.getDeclaredField("ready");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(ready, any, list, hooks)) f.setAccessible(true);
        Object readyBefore = ready.get(null), anyBefore = any.get(site), hooksBefore = hooks.get(site);
        ready.set(null, true);
        any.set(site, true);
        ((List<Object>) list.get(site)).add(listed);
        hooks.set(site, all);
        return () -> {
            ready.set(null, readyBefore);
            any.set(site, anyBefore);
            ((List<Object>) list.get(site)).remove(listed);
            hooks.set(site, hooksBefore);
        };
    }

    @Override
    public OldBiomeMap.Source source() {
        return new OldBiomeMap1710();
    }

    @Override
    public OldBiomeMap.Layers original(long seed, boolean rivers) {
        GenLayer none = new GenLayer(1L) {
            @Override
            public int[] getInts(int x, int z, int w, int h) {
                int[] out = new int[Math.max(256, w * h)];
                java.util.Arrays.fill(out, -1);
                return out;
            }
        };
        return GenLayer.mcc$stack(seed, WorldType.DEFAULT, null, rivers ? null : none)[0]::getInts;
    }

    @Override
    public boolean keepsRiversOut(int id) {
        return dry.contains(id);
    }

    @Override
    public Map<Integer, net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>> shores() {
        var out = new java.util.TreeMap<Integer, net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>>();
        for (var d : source().biomes()) if (shores.containsKey(d.id())) out.put(shores.get(d.id()), d.shore());
        return out;
    }

    @Override
    public boolean ocean(int id) {
        return id == BiomeGenBase.ocean.biomeID || id == BiomeGenBase.deepOcean.biomeID || id == BiomeGenBase.frozenOcean.biomeID;
    }

    @Override
    public String name(int id) {
        return names.get(id);
    }
}
