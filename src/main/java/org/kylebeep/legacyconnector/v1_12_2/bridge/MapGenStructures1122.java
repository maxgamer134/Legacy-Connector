package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenStructure;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenStructureIO;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureComponent;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.InitMapGenEvent.EventType;
import org.kylebeep.legacyconnector.core.LegacyLifecycle;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.worldgen.LegacyStructureRegistry;
import org.kylebeep.legacyconnector.core.worldgen.LegacyStructureSource;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122;

/**
 * 1.12.2 {@code MapGenStructure}s as modern structures ({@link LegacyStructureRegistry}), the 1.12.2 counterpart of
 * {@code MapGenStructures1710}: the game lays out the starts (the legacy seeding, spacing 1) and places the pieces of a chunk
 * only when the mod's own call ({@code generateStructure}, or a {@code MapGenStructure} driven by its chunk generator) asks for
 * them, so the mod's dimension checks and config switches still decide.
 *
 * <p>Generators that place their structures their own way (they override {@code generateStructure}) keep the 1.12.2 path, as
 * does every call made outside a world-generation region (a mod dimension, the deep pass, superflat).
 */
public final class MapGenStructures1122 {
    /** {@code ofTheGame}: the game's world generator placed it, no call of the mod does. */
    private record Tracked(MapGenStructure generator, String namespace, boolean ofTheGame) {}

    private static final List<Tracked> TRACKED = new ArrayList<>();
    private static final Map<MapGenStructure, Source> BY_GENERATOR = new IdentityHashMap<>();
    private static boolean providing;
    private static boolean asked;
    private static org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid villages;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(MapGenStructures1122::releaseWorlds);
    }

    private static void releaseWorlds() {
        List<Tracked> tracked;
        synchronized (MapGenStructures1122.class) {
            tracked = List.copyOf(TRACKED);
        }
        // Do not take a generator's lock while holding the registration lock.
        for (Tracked entry : tracked) MapGenStructure.mcc$releaseWorld(entry.generator());
    }

    /** How far apart the mods set the overworld's villages, or null; asks them when nobody has yet. */
    public static synchronized org.kylebeep.legacyconnector.core.worldgen.LegacyVillageGrid villageGrid() {
        sources();
        return villages;
    }

    private MapGenStructures1122() {}

    /** A structure generator was constructed (called from the shim's initializer). Only those of the loading phase may become modern. */
    public static void tracked(MapGenStructure generator) {
        if (!LegacyLifecycle.isRegistrationOpen() || !LegacyStructureRegistry.enabled()) return;
        if (generator.getClass().getName().startsWith("legacyconnector.")) return; // the layer's vanilla stand-ins
        String ns = "legacyconnector";
        try {
            LegacyModContainer1122 active = LegacyModContainer1122.active();
            if (active != null && active.record() != null && active.record().modernId != null) ns = active.record().modernId;
        } catch (RuntimeException | LinkageError e) {
            // the layer's namespace
        }
        synchronized (MapGenStructures1122.class) {
            TRACKED.add(new Tracked(generator, sanitize(ns), false));
            provide();
        }
    }

    /** Before the first mod's preInit: the structure types can only be registered while mods load, the generators below are asked for later. */
    public static synchronized void provide() {
        if (providing || !LegacyLifecycle.isRegistrationOpen() || !LegacyStructureRegistry.enabled()) return;
        providing = true;
        LegacyStructureRegistry.ensureRegistered();
        LegacyStructureRegistry.addProvider(MapGenStructures1122::sources);
    }

    /**
     * The structure generators mods put in the place of the game's ({@code InitMapGenEvent}). The old overworld's chunk generator asked for each when it
     * was made, once for a world; here they are asked for once, when the mods are loaded, and generate beside the modern game's own structures, which
     * stay as they are (the original left its own out). Caves and ravines belong to the terrain, which is the modern game's.
     */
    static List<MapGenStructure> replacements() {
        List<MapGenStructure> out = new ArrayList<>();
        ask(out, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenStronghold::new, EventType.STRONGHOLD);
        ask(out, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenVillage::new, EventType.VILLAGE);
        ask(out, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenMineshaft::new, EventType.MINESHAFT);
        ask(out, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenScatteredFeature::new, EventType.SCATTERED_FEATURE);
        ask(out, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureOceanMonument::new, EventType.OCEAN_MONUMENT);
        ask(out, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.WoodlandMansion::new, EventType.WOODLAND_MANSION);
        return out;
    }

    private static void ask(List<MapGenStructure> out, java.util.function.Supplier<MapGenStructure> original, EventType type) {
        try {
            var own = original.get();
            Object now = legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.TerrainGen.getModdedMapGen(own, type);
            if (now instanceof legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenVillage village && village.mcc$gamesPlacement()) {
                villages = village.mcc$grid(); // the game's own rule with a mod's numbers: the modern villages take them
                return;
            }
            if (now == own || !(now instanceof MapGenStructure g) || g.getClass().getName().startsWith("legacyconnector.")) return;
            if (ownPlacement(g.getClass())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures").info("{} generates in place of the old game's {} its own way: not hosted",
                        g.getClass().getName(), type);
                return;
            }
            out.add(g);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures").warn("Asking mods for their {} generator failed: {}", type, e.toString());
        }
    }

    static synchronized void trackForTest(MapGenStructure generator) {
        TRACKED.add(new Tracked(generator, "test", false));
    }

    static synchronized void forgetForTest(MapGenStructure generator) {
        TRACKED.removeIf(t -> t.generator == generator);
        BY_GENERATOR.remove(generator);
    }

    static synchronized Collection<? extends LegacyStructureSource> sources() {
        if (!asked && !LegacyLifecycle.isRegistrationOpen()) {
            asked = true;
            for (MapGenStructure g : replacements()) {
                TRACKED.removeIf(t -> t.generator == g); // made while the mod loaded, but the game was to place it
                BY_GENERATOR.remove(g);
                TRACKED.add(new Tracked(g, sanitize(LegacyStructureRegistry.namespaceOf(g.getClass())), true));
            }
        }
        List<Source> out = new ArrayList<>();
        Set<String> keys = new java.util.HashSet<>();
        Set<Identifier> ids = new java.util.HashSet<>();
        for (Source known : BY_GENERATOR.values()) { // a generator found later takes none of theirs
            keys.add(known.key);
            ids.add(known.id);
        }
        for (Tracked t : TRACKED) {
            MapGenStructure g = t.generator;
            if (BY_GENERATOR.containsKey(g)) {
                out.add(BY_GENERATOR.get(g));
                continue;
            }
            if (ownPlacement(g.getClass())) continue;
            String name;
            try {
                name = g.getStructureName();
            } catch (RuntimeException | LinkageError e) {
                name = null;
            }
            if (name == null || name.isBlank()) continue;
            String key = g.getClass().getName() + "#" + name;
            for (int n = 2; !keys.add(key); n++) key = g.getClass().getName() + "#" + name + "#" + n;
            Identifier id = org.kylebeep.legacyconnector.core.worldgen.LegacyStructureNames.id(t.namespace,
                    org.kylebeep.legacyconnector.core.worldgen.LegacyStructureNames.own(t.namespace, name), sanitize(name), ids::contains);
            if (id == null) continue;
            ids.add(id);
            Source s = new Source(g, key, id, t.ofTheGame);
            BY_GENERATOR.put(g, s);
            out.add(s);
        }
        return out;
    }

    private static String sanitize(String s) {
        String out = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        return out.isEmpty() ? "unnamed" : out;
    }

    /** True when the generator class places its structures its own way (overrides the per-chunk generation). */
    private static boolean ownPlacement(Class<?> type) {
        try {
            return Declared.publicMethod(type, "generateStructure", World.class, Random.class, ChunkPos.class).getDeclaringClass() != MapGenStructure.class;
        } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
            return true;
        }
    }

    /**
     * Whether a legacy call of {@code generateStructure} / the chunk-generator pass is handled by the modern structure (the
     * legacy code then does nothing). {@code placing}: the call asks for the structures of the chunk being decorated.
     */
    public static boolean modern(MapGenStructure generator, World world, boolean placing) {
        Source s;
        synchronized (MapGenStructures1122.class) {
            s = BY_GENERATOR.get(generator);
        }
        if (s == null || world == null || !(world.mcc$access() instanceof WorldGenRegion region)) return false;
        if (!LegacyStructureRegistry.generatesIn(region.getLevel(), s.id)) return false;
        if (placing) LegacyStructureRegistry.activate(region, s.key);
        return true;
    }

    /** True when a start class places its components itself (an override of generateStructure): one piece covers the start. */
    private static final ClassValue<Boolean> OWN_START_PLACEMENT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return Declared.publicMethod(type, "generateStructure", World.class, Random.class, StructureBoundingBox.class).getDeclaringClass() != StructureStart.class;
            } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
                return true;
            }
        }
    };

    private static BoundingBox modern(StructureBoundingBox b) {
        return new BoundingBox(Math.min(b.minX, b.maxX), Math.min(b.minY, b.maxY), Math.min(b.minZ, b.maxZ),
                Math.max(b.minX, b.maxX), Math.max(b.minY, b.maxY), Math.max(b.minZ, b.maxZ));
    }

    private static final class Source implements LegacyStructureSource {
        final MapGenStructure generator;
        final String key;
        final Identifier id;
        final ReentrantLock lock;
        final boolean ofTheGame;

        Source(MapGenStructure generator, String key, Identifier id, boolean ofTheGame) {
            this.generator = generator;
            this.key = key;
            this.id = id;
            this.ofTheGame = ofTheGame;
            this.lock = LegacyModLocks.of(generator);
        }

        @Override
        public boolean ofTheGame() {
            return ofTheGame;
        }

        @Override
        public String key() {
            return key;
        }

        @Override
        public Identifier id() {
            return id;
        }

        @Override
        public List<Identifier> biomes() {
            // 1.12.2 generators rarely keep a spawn-biome list; empty means the dimension's biomes (no restriction).
            return List.of();
        }

        @Override
        public ReentrantLock lock() {
            return lock;
        }

        @Override
        public List<Part> start(ServerLevel level, long seed, int chunkX, int chunkZ) {
            World world = WorldBridge1122.wrap(level);
            StructureStart[] out = new StructureStart[1];
            RuntimeException[] failure = new RuntimeException[1];
            LegacyModLocks.generation(lock, () -> {
                try {
                    out[0] = generator.mcc$startAt(world, chunkX, chunkZ);
                } catch (RuntimeException e) {
                    failure[0] = e;
                } catch (Error e) { // LinkageError, Mixin's IllegalClassLoadError: the start fails, not the chunk
                    failure[0] = new IllegalStateException(LegacyStructureRegistry.contained(e));
                }
            });
            if (failure[0] != null) {
                LegacyStructureRegistry.failed(key, "laying out a start", failure[0]);
                return null;
            }
            StructureStart start = out[0];
            if (start == null || !start.isSizeableStructure() || start.getComponents().isEmpty()) return null;
            List<Part> parts = new ArrayList<>();
            if (OWN_START_PLACEMENT.get(start.getClass())) {
                if (start.getBoundingBox() == null) return null;
                parts.add(new Part(start, modern(start.getBoundingBox()), 0));
                return parts;
            }
            for (StructureComponent c : start.getComponents()) {
                if (c != null && c.getBoundingBox() != null) parts.add(new Part(c, modern(c.getBoundingBox()), c.getComponentType()));
            }
            return parts.isEmpty() ? null : parts;
        }

        @Override
        public boolean place(Object handle, WorldGenLevel level, BoundingBox box, long seed) {
            World world = WorldBridge1122.wrap(level);
            StructureBoundingBox chunk = new StructureBoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
            boolean[] keep = {true};
            LegacyModLocks.generation(lock, () -> {
                try {
                    if (handle instanceof StructureComponent c) {
                        if (c.getBoundingBox().intersectsWith(chunk) && !c.addComponentParts(world, new Random(seed), chunk)) keep[0] = false;
                    } else if (handle instanceof StructureStart s) {
                        s.generateStructure(world, new Random(seed), chunk);
                    }
                } catch (RuntimeException | Error e) {
                    LegacyStructureRegistry.failed(key, "placing a piece", LegacyStructureRegistry.contained(e));
                }
            });
            return keep[0];
        }

        @Override
        public CompoundTag save(Object handle, int startX, int startZ) {
            NBTTagCompound tag;
            if (handle instanceof StructureComponent c) {
                if (MapGenStructureIO.getStructureComponentName(c) == null) return null;
                tag = c.createStructureBaseNBT();
            } else if (handle instanceof StructureStart s) {
                if (MapGenStructureIO.getStructureStartName(s) == null) return null;
                tag = s.writeStructureComponentsToNBT(startX, startZ);
                tag.setBoolean("mcc:start", true);
            } else {
                return null;
            }
            return tag.mcc$modern().copy();
        }

        @Override
        public Object load(WorldGenLevel level, CompoundTag legacy) {
            World world = WorldBridge1122.wrap(level);
            NBTTagCompound tag = new NBTTagCompound(legacy.copy());
            return tag.getBoolean("mcc:start") ? MapGenStructureIO.getStructureStart(tag, world) : MapGenStructureIO.getStructureComponent(tag, world);
        }
    }
}
