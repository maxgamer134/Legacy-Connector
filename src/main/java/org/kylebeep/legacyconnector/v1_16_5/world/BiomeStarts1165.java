package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.MapCodec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.common.world.ModifiableStructureInfo;
import net.neoforged.neoforge.common.world.StructureModifier;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;

/**
 * 1.16's and 1.17's {@code generation.getStructures()} while a biome loads: the biome's own list of structures, with what is in it already, which a mod
 * may add to and take from (a mod that puts its own mineshafts in the place of the game's takes the game's out). Since 1.18 a structure names its biomes,
 * so what a mod did to the game's structures reaches them through a NeoForge structure modifier: those run right after the biomes loaded.
 */
public final class BiomeStarts1165 {
    private static final ResourceLocation TYPE = ResourceLocation.fromNamespaceAndPath("legacyconnector", "biome_starts_1165");

    /** The game's structure -> biome -> whether a mod put it in (true) or took it out (false) while the biome loaded. */
    private static final Map<ResourceLocation, Map<ResourceLocation, Boolean>> CHANGES = new LinkedHashMap<>();
    /** The list of each builder of a loading biome: 1.16's builder answered the same one each time. */
    private static final Map<Object, List<Supplier<?>>> LISTS = new WeakHashMap<>();

    private BiomeStarts1165() {}

    /** The list of the biome {@code biome} that loads with the builder {@code builder}. */
    public static synchronized List<Supplier<?>> of(Object builder, ResourceLocation biome) {
        List<Supplier<?>> list = LISTS.get(builder);
        if (list == null) {
            for (Map<ResourceLocation, Boolean> m : CHANGES.values()) m.remove(biome); // of the world before
            Structures1171.loadsAgain(biome);
            LISTS.put(builder, list = new Starts(biome, Structures1165.structures(biome)));
        }
        return list;
    }

    /** What a mod adds and takes out reaches the structures at once; every way to take one out ends in {@link #remove(int)}. */
    static final class Starts extends java.util.AbstractList<Supplier<?>> {
        private final ResourceLocation biome;
        private final List<Supplier<?>> starts;

        Starts(ResourceLocation biome, Collection<? extends Supplier<?>> there) {
            this.biome = biome;
            this.starts = new ArrayList<>(there);
        }

        @Override
        public Supplier<?> get(int index) {
            return starts.get(index);
        }

        @Override
        public int size() {
            return starts.size();
        }

        @Override
        public void add(int index, Supplier<?> start) {
            starts.add(index, start);
            modCount++;
            if (start != null) Structures1171.inLoadingBiome(biome, start.get(), true);
        }

        @Override
        public Supplier<?> remove(int index) {
            Supplier<?> start = starts.remove(index);
            modCount++;
            Object structure = start == null ? null : start.get();
            for (Supplier<?> s : starts) if (s != null && s.get() == structure) return start; // listed twice: it is still there
            Structures1171.inLoadingBiome(biome, structure, false);
            return start;
        }

        @Override
        public Supplier<?> set(int index, Supplier<?> start) {
            Supplier<?> before = remove(index);
            add(index, start);
            return before;
        }
    }

    /** A mod put the game's structure into the loading biome, or took it out. */
    public static synchronized void change(ResourceLocation structure, ResourceLocation biome, boolean in) {
        CHANGES.computeIfAbsent(structure, k -> new LinkedHashMap<>()).put(biome, in);
    }

    /** The biomes of the game's structure after the changes, or null when nothing changes. */
    static synchronized HolderSet<Biome> changed(ResourceLocation structure, HolderSet<Biome> biomes, Function<ResourceLocation, Holder<Biome>> find) {
        Map<ResourceLocation, Boolean> changes = CHANGES.get(structure);
        if (changes == null || changes.isEmpty()) return null;
        Set<Holder<Biome>> now = new LinkedHashSet<>();
        biomes.forEach(now::add);
        boolean changed = now.removeIf(h -> h.unwrapKey().map(k -> Boolean.FALSE.equals(changes.get(k.location()))).orElse(false));
        for (Map.Entry<ResourceLocation, Boolean> e : changes.entrySet()) {
            Holder<Biome> h = e.getValue() ? find.apply(e.getKey()) : null;
            if (h != null) changed |= now.add(h);
        }
        return changed ? HolderSet.direct(List.copyOf(now)) : null;
    }

    /**
     * Whether the game's structure starts at {@code stub}. 1.16 had one biome from the bottom of the world to the top, and what a mod did to it counted at
     * every depth. A mineshaft asks at its own depth, where a cave biome may lie: there the biome of the ground above says what a mod changed.
     */
    public static boolean starts(Structure structure, Structure.GenerationContext context, Structure.GenerationStub stub, boolean valid) {
        ResourceLocation id = context.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(structure);
        if (!changedByMods(id)) return valid;
        var generator = context.chunkGenerator();
        var biomes = generator.getBiomeSource();
        var sampler = context.randomState().sampler();
        net.minecraft.core.BlockPos at = stub.position();
        int x = net.minecraft.core.QuartPos.fromBlock(at.getX()), z = net.minecraft.core.QuartPos.fromBlock(at.getZ());
        return starts(id, valid, context.validBiome(), biomes.getNoiseBiome(x, net.minecraft.core.QuartPos.fromBlock(at.getY()), z, sampler), () -> biomes.getNoiseBiome(x,
                net.minecraft.core.QuartPos.fromBlock(generator.getFirstFreeHeight(at.getX(), at.getZ(), net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                        context.heightAccessor(), context.randomState())), z, sampler));
    }

    /**
     * {@code ground} is asked only below a cave biome: it costs a height. {@code rule} is the one the start was judged by: the structure's biomes, which hold what mods
     * changed, or any biome with {@code /place}.
     */
    static boolean starts(ResourceLocation structure, boolean valid, java.util.function.Predicate<Holder<Biome>> rule, Holder<Biome> at, Supplier<Holder<Biome>> ground) {
        if (org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182.of(at) != org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182.UNDERGROUND) return valid;
        Holder<Biome> land = ground.get();
        ResourceLocation above = land.unwrapKey().map(ResourceKey::location).orElse(null);
        return above == null || change(structure, above) == null ? valid : rule.test(land);
    }

    private static synchronized boolean changedByMods(ResourceLocation structure) {
        Map<ResourceLocation, Boolean> changes = structure == null ? null : CHANGES.get(structure);
        return changes != null && !changes.isEmpty();
    }

    private static synchronized Boolean change(ResourceLocation structure, ResourceLocation biome) {
        Map<ResourceLocation, Boolean> changes = CHANGES.get(structure);
        return changes == null ? null : changes.get(biome);
    }

    /** Gives the game's structures the biomes mods left them. */
    public record Modifier() implements StructureModifier {
        public static final MapCodec<Modifier> CODEC = MapCodec.unit(Modifier::new);

        @Override
        public void modify(Holder<Structure> structure, Phase phase, ModifiableStructureInfo.StructureInfo.Builder builder) {
            var server = ServerLifecycleHooks.getCurrentServer();
            if (phase != Phase.ADD || server == null || structure.unwrapKey().isEmpty()) return;
            var registry = server.registryAccess().registryOrThrow(Registries.BIOME);
            HolderSet<Biome> biomes = changed(structure.unwrapKey().get().location(), builder.getStructureSettings().getBiomes(),
                    id -> registry.getHolder(ResourceKey.create(Registries.BIOME, id)).orElse(null));
            if (biomes != null) builder.getStructureSettings().setBiomes(biomes);
        }

        @Override
        public MapCodec<? extends StructureModifier> codec() {
            return CODEC;
        }
    }

    /** Registers the modifier's codec and puts one instance of it into the generated data pack. */
    public static void install(net.neoforged.bus.api.IEventBus layerBus) {
        layerBus.addListener((RegisterEvent e) -> {
            if (e.getRegistryKey().equals(NeoForgeRegistries.Keys.STRUCTURE_MODIFIER_SERIALIZERS)) {
                e.register(NeoForgeRegistries.Keys.STRUCTURE_MODIFIER_SERIALIZERS, TYPE, () -> Modifier.CODEC);
            }
        });
        GeneratedPack.addContributor((PackType type, Map<String, Supplier<byte[]>> out) -> {
            if (type != PackType.SERVER_DATA) return;
            byte[] json = ("{\"type\":\"" + TYPE + "\"}").getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/neoforge/structure_modifier/biome_starts_1165.json", () -> json);
        });
    }
}
