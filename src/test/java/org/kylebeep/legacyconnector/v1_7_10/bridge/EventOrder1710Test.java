package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.OreGenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.DebugLevelSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.worldgen.DeniedKinds;

/** The terrain events of one chunk in Forge 1.7.10's order, while the game's features ask in theirs: each goes out once, none before those it followed. */
class EventOrder1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Mod {
        final List<String> seen = new ArrayList<>();

        @SubscribeEvent
        public void populate(PopulateChunkEvent e) {
            if (e instanceof PopulateChunkEvent.Populate p) {
                if (p.type == PopulateChunkEvent.Populate.EventType.GLOWSTONE) p.setResult(Event.Result.DENY);
                note("populate " + p.type);
            } else {
                note("populate " + e.getClass().getSimpleName());
            }
        }

        @SubscribeEvent
        public void decorate(DecorateBiomeEvent e) {
            note(e instanceof DecorateBiomeEvent.Decorate d ? "decorate " + d.type : "decorate " + e.getClass().getSimpleName());
        }

        @SubscribeEvent
        public void ore(OreGenEvent e) {
            if (e instanceof OreGenEvent.GenerateMinable m) {
                assertNotNull(m.generator);
                if (m.type == OreGenEvent.GenerateMinable.EventType.QUARTZ) m.setResult(Event.Result.DENY);
                note("ore " + m.type);
            } else {
                note("ore " + e.getClass().getSimpleName());
            }
        }

        /** Lakes are asked for by chance. */
        private void note(String what) {
            if (!what.endsWith(" LAKE") || what.startsWith("decorate")) if (!what.equals("populate LAVA")) seen.add(what);
        }
    }

    private final Mod mod = new Mod();
    private GenRegionForTests region;

    @BeforeEach
    void listen() {
        MinecraftForge.EVENT_BUS.register(mod);
        MinecraftForge.TERRAIN_GEN_BUS.register(mod);
        MinecraftForge.ORE_GEN_BUS.register(mod);
        DeniedKinds.addSource(TerrainEvents1710.KINDS);
    }

    @AfterEach
    void stop() {
        DeniedKinds.removeSource(TerrainEvents1710.KINDS);
        MinecraftForge.EVENT_BUS.unregister(mod);
        MinecraftForge.TERRAIN_GEN_BUS.unregister(mod);
        MinecraftForge.ORE_GEN_BUS.unregister(mod);
    }

    private void in(ResourceKey<Level> dimension) throws ReflectiveOperationException {
        region = GenRegionForTests.empty();
        var level = region.getLevel();
        Allocated.set(level, Level.class, "dimension", dimension);
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "chunkSource", Allocated.withGenerator(Allocated.of(DebugLevelSource.class)).getChunkSource());
        region.in(level);
        region.biome = net.minecraft.core.Holder.direct(plains());
    }

    private static net.minecraft.world.level.biome.Biome plains() {
        return new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(true).temperature(0.8F).downfall(0.4F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY)
                .generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build();
    }

    /** One of the game's features asks and is placed; whether it was denied. */
    private boolean feature(Object question, String what) {
        boolean denied = DeniedKinds.denied(TerrainEvents1710.KINDS, region, 0, 0, question);
        mod.seen.add(what);
        return denied;
    }

    @Test
    void theNether() throws ReflectiveOperationException {
        in(Level.NETHER);
        DeniedKinds.decorating(region, 0, 0, () -> {
            assertEquals(true, feature(PopulateChunkEvent.Populate.EventType.GLOWSTONE, "the glowstone"));
            assertEquals(true, feature(OreGenEvent.GenerateMinable.EventType.QUARTZ, "the quartz"));
            late();
        });
        assertEquals(List.of("populate Pre", "populate NETHER_LAVA", "populate FIRE", "populate GLOWSTONE", "the glowstone", "decorate Pre", "decorate SHROOM", "ore QUARTZ", "the quartz", "decorate Post", "populate Post"), mod.seen);
    }

    @Test
    void theOverworld() throws ReflectiveOperationException {
        in(Level.OVERWORLD);
        DeniedKinds.decorating(region, 0, 0, () -> {
            assertEquals(false, feature(OreGenEvent.GenerateMinable.EventType.IRON, "the iron"));
            feature(OreGenEvent.GenerateMinable.EventType.LAPIS, "the lapis");
            feature(DecorateBiomeEvent.Decorate.EventType.TREE, "the trees");
            late();
        });
        List<String> early = List.of("populate Pre", "populate DUNGEON", "decorate Pre", "ore Pre", "ore DIRT", "ore GRAVEL", "ore COAL", "ore IRON", "the iron", "ore GOLD", "ore REDSTONE", "ore DIAMOND", "ore LAPIS", "the lapis", "ore Post", "decorate TREE", "the trees");
        assertEquals(early, mod.seen.subList(0, early.size()));
        assertEquals("populate Post", mod.seen.getLast());
        for (String once : List.of("populate Pre", "decorate Pre", "ore Pre", "ore Post", "decorate TREE", "decorate SAND", "decorate Post", "populate ICE")) {
            assertEquals(1, mod.seen.stream().filter(once::equals).count(), once);
        }
    }

    @Test
    void theEndAsksForItsOres() throws ReflectiveOperationException {
        in(Level.END);
        DeniedKinds.decorating(region, 0, 0, this::late);
        assertEquals(List.of("populate Pre", "ore Pre", "ore DIRT", "ore GRAVEL", "ore COAL", "ore IRON", "ore GOLD", "ore REDSTONE", "ore DIAMOND", "ore LAPIS", "ore Post", "populate Post"), mod.seen);
    }

    private void late() {
        TerrainEvents1710.populate(region, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region), 0, 0, null);
    }

    /** The gold of today's Nether is none the old one asked for; the overworld's is. */
    @Test
    void theNethersGoldAsksForNothing() {
        for (String gold : List.of("ore_gold_nether", "ore_gold_deltas")) assertNull(VanillaOreGate.typeOf(gold), gold);
        for (String gold : List.of("ore_gold", "ore_gold_lower", "ore_gold_extra")) assertEquals(OreGenEvent.GenerateMinable.EventType.GOLD, VanillaOreGate.typeOf(gold), gold);
        assertEquals(OreGenEvent.GenerateMinable.EventType.QUARTZ, VanillaOreGate.typeOf("ore_quartz_deltas"));
    }

    /** Draws a number from the random of two events. */
    public static final class Drawing {
        final java.util.Map<String, Long> drawn = new java.util.HashMap<>();

        @SubscribeEvent
        public void begins(PopulateChunkEvent.Pre e) {
            drawn.put("Pre", e.rand.nextLong());
        }

        @SubscribeEvent
        public void trees(DecorateBiomeEvent.Decorate e) {
            if (e.type == DecorateBiomeEvent.Decorate.EventType.TREE) drawn.put("TREE", e.rand.nextLong());
        }
    }

    private java.util.Map<String, Long> drawn(Runnable chunk) throws ReflectiveOperationException {
        in(Level.OVERWORLD);
        Allocated.set(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region), legacyconnector.v1_7_10.net.minecraft.world.World.class, "mcc$provider",
                new testmod1710.Seeded1710(() -> 4711L));
        var drawing = new Drawing();
        MinecraftForge.EVENT_BUS.register(drawing);
        MinecraftForge.TERRAIN_GEN_BUS.register(drawing);
        try {
            DeniedKinds.decorating(region, 0, 0, chunk);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(drawing);
            MinecraftForge.TERRAIN_GEN_BUS.unregister(drawing);
        }
        return drawing.drawn;
    }

    /** The random of a chunk's events starts from the dimension's own seed (chunk 0, 0 starts from the seed itself), also when a feature's question brings the first ones. */
    @Test
    void theDimensionsOwnSeedStartsTheEvents() throws ReflectiveOperationException {
        long first = new java.util.Random(4711).nextLong();
        long tree = new java.util.Random(first + DecorateBiomeEvent.Decorate.EventType.TREE.ordinal() * 0x9E3779B97F4A7C15L).nextLong();
        assertEquals(java.util.Map.of("Pre", first, "TREE", tree), drawn(() -> feature(DecorateBiomeEvent.Decorate.EventType.TREE, "the trees")));
    }

    @Test
    void theDimensionsOwnSeedStartsAChunkNoFeatureAskedIn() throws ReflectiveOperationException {
        assertEquals(new java.util.Random(4711).nextLong(), drawn(this::late).get("Pre"));
    }

    public static final class OnlyOres {
        final List<String> seen = new ArrayList<>();

        @SubscribeEvent
        public void ore(OreGenEvent.GenerateMinable e) {
            seen.add(e.type.toString());
        }
    }

    /** A mod that listens to the ores alone is asked for them in the End too, where no feature of the game asks. */
    @Test
    void aModThatHearsOfOresAloneIsAskedInTheEnd() throws ReflectiveOperationException {
        in(Level.END);
        MinecraftForge.EVENT_BUS.unregister(mod);
        MinecraftForge.TERRAIN_GEN_BUS.unregister(mod);
        MinecraftForge.ORE_GEN_BUS.unregister(mod);
        var only = new OnlyOres();
        MinecraftForge.ORE_GEN_BUS.register(only);
        try {
            DeniedKinds.decorating(region, 0, 0, this::late);
        } finally {
            MinecraftForge.ORE_GEN_BUS.unregister(only);
        }
        assertEquals(List.of("DIRT", "GRAVEL", "COAL", "IRON", "GOLD", "REDSTONE", "DIAMOND", "LAPIS"), only.seen);
    }
}
