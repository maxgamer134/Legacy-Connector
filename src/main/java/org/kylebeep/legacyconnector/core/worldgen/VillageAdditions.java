package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy village buildings (Forge village creation handlers of every legacy version: 1.7.10's Thaumcraft wizard tower and Witchery shops,
 * 1.12.2's mod houses) added to vanilla villages without changing them: the village is assembled exactly as vanilla does it, then the
 * legacy buildings are added as extra pieces of the same structure, beside its streets, front to the road, on free ground only (a plot
 * that touches any piece is skipped). Each added piece carries the village's streets and pieces, which its legacy component sees as the
 * legacy component list. Handlers that add vanilla's own legacy buildings are left out by the version's source. How many: the share mod
 * buildings had in a legacy village (their weights against vanilla's 91), counted against the village's own buildings; each building at
 * most as often per village as the legacy game allowed (villagePiecesLimit). Hooked from {@code JigsawStructureLegacyVillageMixin};
 * switch: {@code villages.legacyBuildings}. Each version supplies a {@link LegacyVillageSource}.
 */
public final class VillageAdditions {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Villages");
    private static final float VANILLA_WEIGHT = 91.0F;
    private static final List<String> TYPES = List.of("plains", "desert", "savanna", "snowy", "taiga");
    /** Plots tried per building before giving up on it. */
    private static final int ATTEMPTS = 64;

    private static final List<LegacyVillageSource> SOURCES = new CopyOnWriteArrayList<>();
    private static final java.util.Set<String> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A building's entry in one village: weight and limit as its handler gave them for that village. */
    record Candidate(LegacyVillageSource.Building building, int weight, int limit) {
        @Override
        public String toString() {
            return String.valueOf(building);
        }
    }

    private VillageAdditions() {}

    private static boolean listening;

    public static synchronized void register(LegacyVillageSource source) {
        if (!SOURCES.contains(source)) SOURCES.add(source);
        if (!listening) {
            listening = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(VillageAdditions::describe);
        }
    }

    private static void describe(net.neoforged.neoforge.event.server.ServerAboutToStartEvent event) {
        if (!anything()) return;
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.villageLegacyBuildings()) {
            LOG.info("Legacy village buildings are switched off (villages.legacyBuildings=false)");
            return;
        }
        describeAll();
    }

    private static boolean anything() {
        for (LegacyVillageSource s : SOURCES) if (s.active()) return true;
        return false;
    }

    /** The village type of a jigsaw structure's start pool ("village/plains/town_centers"), or null when it is no village or nothing is to add. */
    public static String villageType(Holder<StructureTemplatePool> startPool) {
        if (SOURCES.isEmpty() || !org.kylebeep.legacyconnector.core.LegacyConfig.villageLegacyBuildings() || !anything()) return null;
        var key = startPool.unwrapKey().orElse(null);
        if (key == null || !key.identifier().getNamespace().equals("minecraft")) return null;
        String[] parts = key.identifier().getPath().split("/");
        if (parts.length < 3 || !parts[0].equals("village") || !TYPES.contains(parts[1])) return null;
        return parts[1];
    }

    /** The stub with the legacy buildings added after vanilla's pieces. */
    public static Structure.GenerationStub wrap(Structure.GenerationStub stub, Structure.GenerationContext context, String type) {
        return new Structure.GenerationStub(stub.position(), Either.left(builder -> {
            List<StructurePiece> vanilla = new ArrayList<>();
            StructurePiecesBuilder recording = new StructurePiecesBuilder() {
                @Override
                public void addPiece(StructurePiece piece) {
                    super.addPiece(piece);
                    vanilla.add(piece);
                }
            };
            stub.generator().ifLeft(c -> c.accept(recording)).ifRight(b -> b.build().pieces().forEach(recording::addPiece));
            for (StructurePiece p : vanilla) builder.addPiece(p);
            try {
                add(builder, vanilla, context, type);
            } catch (RuntimeException | LinkageError e) {
                if (LOGGED.add("failed")) LOG.warn("Legacy village buildings could not be added: {}", e.toString());
            }
        }));
    }

    /**
     * The legacy buildings of one village, as the legacy getStructureVillageWeightedPieceList made them: every handler is asked for its
     * weight with the village's random (most give a random limit), and a building whose limit is 0 is left out of that village.
     */
    private static List<Candidate> candidates(String type, Random rand, net.minecraft.world.level.ChunkPos start) {
        List<Candidate> out = new ArrayList<>();
        for (LegacyVillageSource source : SOURCES) {
            if (!source.active()) continue;
            for (LegacyVillageSource.Building b : source.buildings(type)) {
                try {
                    var w = b.weigh(rand, start.x, start.z);
                    if (w != null && w.weight() > 0 && w.limit() > 0) out.add(new Candidate(b, w.weight(), w.limit()));
                } catch (RuntimeException | LinkageError e) {
                    // left out of this village
                }
            }
        }
        return out;
    }

    private static void add(StructurePiecesBuilder builder, List<StructurePiece> vanilla, Structure.GenerationContext context, String type) {
        List<BoundingBox> streets = new ArrayList<>();
        List<BoundingBox> others = new ArrayList<>();
        int buildings = 0;
        for (StructurePiece p : vanilla) {
            if (!(p instanceof PoolElementStructurePiece pool)) {
                others.add(p.getBoundingBox());
                continue;
            }
            String element = pool.getElement().toString();
            if (element.contains("/streets/")) {
                streets.add(p.getBoundingBox());
                continue;
            }
            others.add(p.getBoundingBox());
            if (element.contains("/houses/")) buildings++;
        }
        if (streets.isEmpty()) return;
        Random rand = new Random(context.seed() ^ context.chunkPos().pack() * 0x9E3779B97F4A7C15L);
        List<Candidate> candidates = candidates(type, rand, context.chunkPos());
        if (candidates.isEmpty()) {
            if (VILLAGES_LOGGED.getAndIncrement() < 20) LOG.info("{} village at chunk {}: {} houses, no legacy building rolled for it", type, context.chunkPos(), buildings);
            return;
        }
        int modWeight = 0;
        for (Candidate c : candidates) modWeight += c.weight;
        // in 1.7.10 mod buildings were picked modWeight times in (91 + modWeight) against vanilla's: that share of the village's buildings
        float expected = buildings * modWeight / (VANILLA_WEIGHT + modWeight);
        int target = (int) expected + (rand.nextFloat() < expected - (int) expected ? 1 : 0);
        Map<Candidate, Integer> placed = new HashMap<>();
        List<BoundingBox> added = new ArrayList<>();
        List<Plot> plots = new ArrayList<>();
        int[] rejects = new int[REJECTS.length];
        for (int n = 0; n < target; n++) {
            Chosen chosen = choose(candidates, placed, rand, context.seed(), context.chunkPos(), n);
            if (chosen == null) {
                rejects[0]++;
                continue;
            }
            Candidate c = chosen.candidate();
            LegacyVillageSource.Building building = chosen.building();
            for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
                int r = tryPlace(context, building, streets, others, added, plots, rand);
                if (r < 0) {
                    placed.merge(c, 1, Integer::sum);
                    break;
                }
                rejects[r]++;
            }
        }
        // each piece knows its village: legacy components see its streets and buildings in their component list, as in 1.7.10
        for (Plot p : plots) {
            builder.addPiece(new PoolElementStructurePiece(context.structureTemplateManager(), p.building().inVillage(streets, neighbours(others, added, p.box())),
                    p.pos(), 0, rotationOf(p.mode()), p.box(), LiquidSettings.IGNORE_WATERLOGGING));
        }
        int beard = placed.isEmpty() ? 0 : beard(builder, context, area(streets, others, added, plots));
        if (VILLAGES_LOGGED.getAndIncrement() < 20) {
            StringBuilder why = new StringBuilder();
            for (int i = 0; i < rejects.length; i++) if (rejects[i] > 0) why.append(why.isEmpty() ? "" : ", ").append(REJECTS[i]).append(' ').append(rejects[i]);
            StringBuilder what = new StringBuilder();
            placed.forEach((c, k) -> what.append(what.isEmpty() ? "" : ", ").append(c.building()).append(k > 1 ? " x" + k : ""));
            LOG.info("{} village at chunk {}: {} houses, {} legacy building(s) rolled, target {}, added {}{}", type, context.chunkPos(), buildings,
                    candidates.size(), target, what.isEmpty() ? "none" : what, why.isEmpty() ? "" : " (plots rejected: " + why + ")"
                    + (beard > 0 ? ", " + beard + " water tile(s) bearded" : ""));
        }
    }

    /** The seed of the n-th building of the village that starts in this chunk: another look for each, the same in every world of one seed. */
    static long seedOf(long world, net.minecraft.world.level.ChunkPos start, int n) {
        return new Random(world ^ start.pack() * 0xC2B2AE3D27D4EB4FL ^ (n + 1) * 0x165667B19E3779F9L).nextLong();
    }

    /** A building made for its place in the village. */
    record Chosen(Candidate candidate, LegacyVillageSource.Building building) {}

    /** The old game rolled five times for one place. */
    private static final int ROLLS = 5;
    /** More places than a village has: the seed of another try is that of a place behind them. */
    private static final int PLACES = 4096;

    /**
     * The building for the n-th place, made with a seed of its own (the old game made it with the village's random). A handler may build nothing this
     * time; then the old game asked the pieces after it in the list and rolled again, five times in all (StructureVillagePieces, 1.7.10 func_75081_c and
     * 1.12.2 func_176067_c). Its own houses were in that list too: a roll that falls on them leaves the place to the village, which has them already.
     * Null when nothing is to be built.
     */
    static Chosen choose(List<Candidate> candidates, Map<Candidate, Integer> placed, Random rand, long world, net.minecraft.world.level.ChunkPos start, int n) {
        Candidate c = pick(candidates, placed, rand);
        int tries = 0;
        for (int roll = 1; c != null; roll++) {
            boolean reached = false;
            for (Candidate next : candidates) {
                if (next == c) reached = true;
                else if (!reached || placed.getOrDefault(next, 0) >= next.limit) continue;
                var building = next.building().with(new VillageBuildingMemory(seedOf(world, start, n + PLACES * tries++), start));
                for (int mode = 0; mode < 4; mode++) if (building.footprint(mode) != null) return new Chosen(next, building);
            }
            if (roll == ROLLS) return null;
            int left = 0;
            for (Candidate one : candidates) if (placed.getOrDefault(one, 0) < one.limit) left += one.weight;
            if (rand.nextInt((int) VANILLA_WEIGHT + left) < VANILLA_WEIGHT) return null;
            c = pick(candidates, placed, rand);
        }
        return null;
    }

    /** How far around the streets legacy components build (fences, outer paths). */
    private static final int AREA_MARGIN = 11;
    /**
     * How far from a path a component builds that keeps the village's start and follows its paths. The old game set no limit; the one that does so in the
     * known mods, a town wall, takes the box of every path 20 blocks wider on both sides across it and 7 along it, and builds up to one block beyond.
     */
    private static final int WALL_ACROSS = 21, WALL_ALONG = 8;
    private static final int TILE = 8;
    private static final int MAX_LAYERS = 6;

    /**
     * Land under the water of a village that got legacy buildings. A legacy component may build anywhere around the village (a wall
     * ringing it, a fence, outer paths), and its ground scans stop only at solid ground: across a modern river, much deeper than
     * 1.7.10's, it builds down on the river bed, under the water. So the water in the village area ({@link #area}) gets the village's own terrain adaptation (vanilla: beard_thin) under it, the way the noise step
     * already builds land under vanilla's houses: one marker piece per {@link #TILE}-block water tile, its bottom at the water surface,
     * several for deep water (the beard's fill fades with depth, and the pieces add up). Marker pieces place nothing. Returns the
     * number of tiles.
     */
    private static int beard(StructurePiecesBuilder builder, Structure.GenerationContext context, List<BoundingBox> area) {
        if (LegacyMarkerPiece.TYPE == null) return 0;
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BoundingBox b : area) {
            minX = Math.min(minX, b.minX());
            minZ = Math.min(minZ, b.minZ());
            maxX = Math.max(maxX, b.maxX());
            maxZ = Math.max(maxZ, b.maxZ());
        }
        int tiles = 0;
        for (int x = Math.floorDiv(minX, TILE) * TILE; x <= maxX; x += TILE) {
            for (int z = Math.floorDiv(minZ, TILE) * TILE; z <= maxZ; z += TILE) {
                int cx = x + TILE / 2, cz = z + TILE / 2;
                boolean inside = false;
                for (BoundingBox b : area) {
                    if (cx >= b.minX() && cx <= b.maxX() && cz >= b.minZ() && cz <= b.maxZ()) {
                        inside = true;
                        break;
                    }
                }
                if (!inside) continue;
                int surface = groundY(context, cx, cz);
                int floor = context.chunkGenerator().getFirstOccupiedHeight(cx, cz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
                int depth = surface - floor;
                if (depth <= 0) continue;
                BoundingBox tile = new BoundingBox(x, surface, z, x + TILE - 1, surface, z + TILE - 1);
                for (int layer = Math.min(MAX_LAYERS, 1 + depth / 2); layer > 0; layer--) builder.addPiece(new LegacyMarkerPiece(tile));
                tiles++;
            }
        }
        return tiles;
    }

    /** Where legacy components may build: around the streets, on their plots, and along the paths of the village where a wall follows them. */
    static List<BoundingBox> area(List<BoundingBox> streets, List<BoundingBox> others, List<BoundingBox> added, List<Plot> plots) {
        List<BoundingBox> area = new ArrayList<>();
        for (BoundingBox b : streets) area.add(b.inflatedBy(AREA_MARGIN, 0, AREA_MARGIN));
        for (BoundingBox b : added) area.add(b.inflatedBy(1, 0, 1));
        for (Plot p : plots) {
            for (BoundingBox path : p.building().pathsItFollows(streets, neighbours(others, added, p.box()))) {
                boolean alongX = path.getXSpan() > path.getZSpan();
                area.add(path.inflatedBy(alongX ? WALL_ALONG : WALL_ACROSS, 0, alongX ? WALL_ACROSS : WALL_ALONG));
            }
        }
        return area;
    }

    /** Whether a component's class, below the game's own ones, has a field for the village's start. */
    public static boolean keepsVillage(Class<?> component, Class<?> start) {
        try {
            for (Class<?> c = component; c != null && c != Object.class && c.getClassLoader() != null && c.getDeclaringClass() != start.getDeclaringClass(); c = c.getSuperclass()) {
                for (var field : c.getDeclaredFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(field.getModifiers()) && start.isAssignableFrom(field.getType())) return true;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // a class it names is missing
        }
        return false;
    }

    private static final String[] REJECTS = {"no footprint", "water", "slope", "occupied"};
    private static final java.util.concurrent.atomic.AtomicInteger VILLAGES_LOGGED = new java.util.concurrent.atomic.AtomicInteger();

    /** A building by weight among those below their per-village limit, or null when none is left. */
    private static Candidate pick(List<Candidate> candidates, Map<Candidate, Integer> placed, Random rand) {
        int left = 0;
        for (Candidate c : candidates) if (placed.getOrDefault(c, 0) < c.limit) left += c.weight;
        if (left <= 0) return null;
        int roll = rand.nextInt(left);
        for (Candidate c : candidates) {
            if (placed.getOrDefault(c, 0) >= c.limit) continue;
            roll -= c.weight;
            if (roll < 0) return c;
        }
        return null;
    }

    /** A plot found for a building; the pieces are made when the last plot is known. */
    record Plot(LegacyVillageSource.Building building, BlockPos pos, int mode, BoundingBox box) {}

    /**
     * The village around one added building: vanilla's pieces and the other added buildings, whichever came first (a legacy component kept the
     * village's own list, which was complete when it was used). Its own box is left out, a component finds no free ground on it otherwise.
     */
    static List<BoundingBox> neighbours(List<BoundingBox> others, List<BoundingBox> added, BoundingBox own) {
        List<BoundingBox> all = new ArrayList<>(others);
        for (BoundingBox b : added) if (b != own) all.add(b);
        return all;
    }

    /** -1 when a plot was found, else the index of the reason in {@link #REJECTS}. */
    private static int tryPlace(Structure.GenerationContext context, LegacyVillageSource.Building building, List<BoundingBox> streets, List<BoundingBox> others,
            List<BoundingBox> added, List<Plot> plots, Random rand) {
        BoundingBox s = streets.get(rand.nextInt(streets.size()));
        boolean low = rand.nextBoolean();
        boolean alongX = s.getXSpan() >= s.getZSpan();
        // the side of the street the building stands on, its front (LegacyVillagePoolElement.front) facing the street
        int mode = alongX ? (low ? 2 : 0) : (low ? 1 : 3);
        BoundingBox shape = building.footprint(mode);
        if (shape == null) return 0;
        // the plot corner that puts the footprint right beside the street, somewhere along it
        int cx, cz;
        if (alongX) {
            cx = s.minX() + rand.nextInt(Math.max(1, s.getXSpan())) - (shape.minX() + shape.maxX()) / 2;
            cz = low ? s.minZ() - 1 - shape.maxZ() : s.maxZ() + 1 - shape.minZ();
        } else {
            cz = s.minZ() + rand.nextInt(Math.max(1, s.getZSpan())) - (shape.minZ() + shape.maxZ()) / 2;
            cx = low ? s.minX() - 1 - shape.maxX() : s.maxX() + 1 - shape.minX();
        }
        BoundingBox flat = shape.moved(cx, 0, cz);
        int midX = (flat.minX() + flat.maxX()) / 2, midZ = (flat.minZ() + flat.maxZ()) / 2;
        int y = groundY(context, midX, midZ);
        // no building on water or far off the street's level where it stands (a cliff); the street follows the terrain, so its
        // ground is read right in front of the plot, not from the street piece's lowest point
        int floor = context.chunkGenerator().getFirstOccupiedHeight(midX, midZ, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
        if (floor < y) return 1;
        int streetY = alongX ? groundY(context, Math.clamp(midX, s.minX(), s.maxX()), low ? s.minZ() : s.maxZ())
                : groundY(context, low ? s.minX() : s.maxX(), Math.clamp(midZ, s.minZ(), s.maxZ()));
        if (Math.abs(y - streetY) > 4) return 2;
        BoundingBox box = standing(shape, cx, y, cz);
        // a block of free ground around the building, except toward its own street, which it stands right beside
        BoundingBox margin = box.inflatedBy(1);
        if (box.intersects(s)) return 3;
        for (BoundingBox b : streets) if (b != s && b.intersects(margin)) return 3;
        for (BoundingBox b : others) if (b.intersects(margin)) return 3;
        for (BoundingBox b : added) if (b.intersects(margin)) return 3;
        plots.add(new Plot(building, new BlockPos(cx, y + 1, cz), mode, box));
        added.add(box);
        return -1;
    }

    /**
     * The building's box on its plot: its lowest row is the first free block over the ground, as every village piece of 1.7.10 and 1.12.2 moved
     * its box to the average of getTopSolidOrLiquidBlock (the floor of a house lies on the ground, not in it). The terrain adaptation of a
     * piece with ground offset 0 fills up to the block under the box and takes away what is higher, so the ground keeps its own height; with
     * the box on the top solid block it dug the building into a hollow one block deep.
     */
    static BoundingBox standing(BoundingBox shape, int cx, int topSolid, int cz) {
        return shape.moved(cx, topSolid + 1, cz);
    }

    /** The top solid (or water) block. */
    private static int groundY(Structure.GenerationContext context, int x, int z) {
        return context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
    }

    /** The rotation whose mode (LegacyVillagePoolElement.mode) is the given 1.7.10 coordBaseMode. */
    private static Rotation rotationOf(int mode) {
        return switch (mode) {
            case 0 -> Rotation.NONE;
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            default -> Rotation.COUNTERCLOCKWISE_90;
        };
    }

    /** The direction a building's front (the side at the street) faces in a mode (0 to 3). */
    public static Direction front(int mode) {
        return switch (mode) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    /** The mode of a rotation: any one-to-one mapping works, the geometry is computed per mode. */
    public static int modeOf(Rotation rotation) {
        return switch (rotation) {
            case NONE -> 0;
            case CLOCKWISE_90 -> 1;
            case CLOCKWISE_180 -> 2;
            case COUNTERCLOCKWISE_90 -> 3;
        };
    }

    /** Startup log, once per source with handlers. */
    public static void describeAll() {
        for (LegacyVillageSource s : SOURCES) if (s.active()) s.describe();
    }

    /** For the hook: whether to wrap, then the wrapped stub. */
    public static Optional<Structure.GenerationStub> apply(Optional<Structure.GenerationStub> stub, Structure.GenerationContext context,
            Holder<StructureTemplatePool> startPool) {
        if (stub.isEmpty()) return stub;
        String type = villageType(startPool);
        return type == null ? stub : Optional.of(wrap(stub.get(), context, type));
    }
}
