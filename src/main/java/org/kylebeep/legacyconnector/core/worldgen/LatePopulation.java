package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Runs the legacy generators of a chunk once the vegetation of all the land they build on stands.
 *
 * <p>Up to 1.12 a chunk was populated over the 16x16 blocks that begin in its middle, when it and the chunks in +x, +z and both existed. The game put its
 * trees, flowers and grass into that square and the mods' generators, which build in the same square, came after. The game's features now fill the
 * chunk itself, so at the end of a chunk's own features step three quarters of the square lie in chunks that may still be bare: a generator that
 * looks for a tree there (a bee hive on a trunk, ivy, a nest) found one in the chunk's own quarter only, and one that builds on open ground got the
 * trees planted into its building later.
 *
 * <p>So the generators of a chunk wait until its features and those of the other three chunks are placed, and run in the features step that places the last of
 * them. A chunk gets its light only after the features of all chunks beside it, so none is finished before its generators ran. What waits is kept with
 * the chunk: a world that is saved and closed in between goes on where it was. The deep passes of the ores need no trees and stay where they are, and so
 * does everything placed outside a features step of the level (a preview another mod draws, {@code /place}) or in a dimension a legacy mod
 * generates itself. Switch: {@code worldgen.latePopulation}.
 */
public final class LatePopulation {
    private LatePopulation() {}

    /** What waits for a chunk: the features of the legacy generators in their order, and the population events that went out already. */
    static final class Waiting {
        static final Codec<Waiting> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().fieldOf("features").forGetter(w -> w.features),
                Codec.STRING.listOf().optionalFieldOf("asked", List.of()).forGetter(w -> w.asked().stream().map(Enum::name).toList()),
                Codec.INT.optionalFieldOf("stood", 0).forGetter(w -> w.stood),
                Codec.STRING.listOf().optionalFieldOf("sent", List.of()).forGetter(Waiting::sent))
                .apply(i, Waiting::new));

        final List<ResourceLocation> features;
        private final Set<DeniedKinds.Kind> asked = EnumSet.noneOf(DeniedKinds.Kind.class);
        /** All events that went out, by version and name. */
        private final List<String> sent;
        /** The chunk's answers while it is the game that made them; null after a restart, {@link #asked} and {@link #sent} tell then. */
        DeniedKinds.Answers answers;
        /**
         * The chunks beside this one that were finished before it had its features ({@link #beside}): land that stood already. A block for them was lost while the
         * generators ran in their own chunk's step, and must not wait for them now ({@link LateRegion}). One that is finished later is new land like this.
         */
        int stood;

        Waiting() {
            this(List.of(), List.of(), 0, List.of());
        }

        private Waiting(List<ResourceLocation> features, List<String> asked, int stood, List<String> sent) {
            this.stood = stood;
            this.sent = sent;
            this.features = new ArrayList<>(features);
            for (String name : asked) {
                for (DeniedKinds.Kind k : DeniedKinds.Kind.values()) if (k.name().equals(name)) this.asked.add(k);
            }
        }

        Set<DeniedKinds.Kind> asked() {
            return answers == null ? asked : answers.kinds;
        }

        List<String> sent() {
            return answers == null ? sent : answers.sent();
        }
    }

    private static Supplier<AttachmentType<Waiting>> type;

    /** The name of what waits in a saved chunk, after {@code legacyconnector:}. */
    public static final String NAME = "late_population";

    static void register(DeferredRegister<AttachmentType<?>> types) {
        type = types.register(NAME, () -> AttachmentType.builder(() -> new Waiting()).serialize(Waiting.CODEC).build());
    }

    /** The features step this thread is in. */
    private static final class Step {
        final WorldGenLevel level;
        final ChunkPos chunk;
        Waiting waiting;

        Step(WorldGenLevel level, ChunkPos chunk) {
            this.level = level;
            this.chunk = chunk;
        }
    }

    private static final ThreadLocal<Step> STEP = new ThreadLocal<>();
    private static final Map<Object, Object> LOCKS = Collections.synchronizedMap(new WeakHashMap<>());

    /** Counters for diagnostics: chunks whose generators ran in their own step, those another chunk's step ran, and those a crash had left ({@link #leftOver}). */
    public static final AtomicLong OWN = new AtomicLong(), LATER = new AtomicLong(), LEFT = new AtomicLong();

    /** Runs a chunk's features step: {@code decoration}, then the legacy generators of every chunk it was the last to wait for. */
    public static void step(Object generator, WorldGenLevel level, ChunkAccess chunk, Runnable decoration) {
        if (type == null || !(level instanceof WorldGenRegion region) || generator instanceof LegacyPopulation || RegionChunks.preview(region)
                || !org.kylebeep.legacyconnector.core.LegacyConfig.latePopulation()) {
            decoration.run();
            return;
        }
        Step outer = STEP.get();
        Step step = new Step(level, chunk.getPos());
        STEP.set(step);
        try {
            decoration.run();
        } finally {
            if (outer == null) STEP.remove();
            else STEP.set(outer);
        }
        List<Turn> turns = finished(region, chunk, step.waiting);
        try {
            for (Turn turn : turns) {
                boolean own = turn.chunk == chunk;
                (own ? OWN : LATER).incrementAndGet();
                WorldGenRegion around = own ? region : new LateRegion(region, turn.chunk, turn.waiting.stood);
                LegacyGeneratorSteps.run(generator, "applyBiomeDecoration", () -> populate(around, turn.chunk.getPos(), turn.waiting));
                ChunkMarks.setPopulating(turn.chunk, false);
            }
        } finally {
            for (Turn turn : turns) ChunkMarks.setPopulating(turn.chunk, false);
        }
    }

    /**
     * Whether the chunk has its features and the legacy generators are done with it, in this run of the game or an earlier one: what they note with a chunk
     * is there then. One that waits, or whose generators are at work right now, has its features only.
     */
    static boolean over(ServerLevel level, ChunkAccess chunk) {
        if (chunk == null || !chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES)) return false;
        if (type == null) return true;
        synchronized (lock(level)) { // what waits is taken and marked as running in one go
            return !chunk.hasData(type) && !ChunkMarks.populating(chunk);
        }
    }

    /** Whether legacy generators still have to run for the chunk, or are at work. */
    static boolean waits(ServerLevel level, ChunkAccess chunk) {
        if (chunk == null || type == null) return false;
        synchronized (lock(level)) {
            return chunk.hasData(type) || ChunkMarks.populating(chunk);
        }
    }

    /**
     * Runs what still waits for a chunk that is about to get its light. All chunks beside it have their features by then, and the last of them took what
     * waited, so this is a chunk the game closed on without saving: an unfinished chunk is written only when it is let go, and the ones beside it can have
     * been written with their features before. No features step comes here again, and the chunk would stay without anything of the old mods. Up to 1.12 the
     * chunk said itself that it was not populated, and was when it was loaded again. The step holds this chunk alone: see {@link LateRegion#alone}.
     */
    public static void leftOver(Object generator, ServerLevel level, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk) {
        leftOver(generator, level, chunk, stood -> LateRegion.alone(level, cache, chunk, stood));
    }

    /** @param around the region to populate in, for {@link Waiting#stood} */
    static void leftOver(Object generator, ServerLevel level, ChunkAccess chunk, IntFunction<WorldGenRegion> around) {
        // a finished chunk comes through the step again when it is loaded
        if (type == null || !chunk.hasData(type) || chunk.getPersistedStatus().isOrAfter(ChunkStatus.LIGHT)) return;
        Waiting waiting;
        synchronized (lock(level)) {
            if (!chunk.hasData(type)) return;
            ChunkMarks.setPopulating(chunk, true);
            waiting = chunk.removeData(type);
            chunk.setUnsaved(true);
        }
        try {
            LEFT.incrementAndGet();
            LegacyGeneratorSteps.run(generator, "applyBiomeDecoration", () -> populate(around.apply(waiting.stood), chunk.getPos(), waiting));
        } finally {
            ChunkMarks.setPopulating(chunk, false);
        }
    }

    private static Object lock(ServerLevel level) {
        return LOCKS.computeIfAbsent(level, k -> new Object());
    }

    /** Whether the feature of a legacy generator waits for its chunk's neighbours; it is run by {@link #step} then. */
    static boolean postpone(WorldGenLevel level, BlockPos origin, ResourceLocation feature) {
        Step step = STEP.get();
        if (step == null || step.level != level || step.chunk.x != origin.getX() >> 4 || step.chunk.z != origin.getZ() >> 4) return false;
        if (step.waiting == null) step.waiting = new Waiting();
        step.waiting.answers = DeniedKinds.answers(level, step.chunk.x, step.chunk.z);
        step.waiting.features.add(feature);
        return true;
    }

    private static void populate(WorldGenRegion region, ChunkPos at, Waiting waiting) {
        DeniedKinds.answered(region, at.x, at.z, waiting.answers, waiting.asked(), waiting.sent(), () -> {
            for (ResourceLocation feature : waiting.features) {
                if (feature.equals(LegacyWorldGenFeature.ID)) LegacyWorldGenFeature.decorate(region, at.x, at.z);
                else LegacyGeneratorFeature.generate(region, at.x, at.z, feature);
            }
        });
    }

    record Turn(ChunkAccess chunk, Waiting waiting) {}

    /** Notes that the chunk's features are placed, and takes what waited for it. Two chunks can finish at once: only one gets to take. */
    static List<Turn> finished(WorldGenRegion region, ChunkAccess chunk, Waiting own) {
        ChunkPos at = chunk.getPos();
        List<Turn> out = new ArrayList<>();
        synchronized (lock(region.getLevel())) {
            if (own != null) {
                own.stood = stood(at.x, at.z, (x, z) -> done(chunkAt(region, chunk, x, z)));
                chunk.setData(type, own);
            }
            ChunkMarks.setDecorated(chunk);
            for (ChunkPos p : due(at.x, at.z, (x, z) -> decorated(chunkAt(region, chunk, x, z)))) {
                ChunkAccess c = chunkAt(region, chunk, p.x, p.z);
                if (!c.hasData(type)) continue;
                ChunkMarks.setPopulating(c, true);
                out.add(new Turn(c, c.removeData(type)));
                c.setUnsaved(true);
            }
        }
        return out;
    }

    /** The answer for one chunk. */
    @FunctionalInterface
    interface Test {
        boolean at(int x, int z);
    }

    /**
     * The chunks whose 2x2 chunks (themselves and those in +x, +z and both) are all decorated now that (x, z) is, in the order 1.12 populated them when a chunk
     * arrived: itself, the one in -x, the one in -z, the one in both.
     */
    static List<ChunkPos> due(int x, int z, Test decorated) {
        List<ChunkPos> out = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            int cx = x - (i & 1), cz = z - (i >> 1);
            boolean all = true;
            for (int k = 0; k < 4 && all; k++) all = decorated.at(cx + (k & 1), cz + (k >> 1));
            if (all) out.add(new ChunkPos(cx, cz));
        }
        return out;
    }

    /** The bit of a chunk beside another one, by its distance from it. */
    static int beside(int dx, int dz) {
        return 1 << (dz + 1) * 3 + dx + 1;
    }

    /** The bits of the chunks beside (x, z) that are finished. */
    static int stood(int x, int z, Test done) {
        int out = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) if ((dx != 0 || dz != 0) && done.at(x + dx, z + dz)) out |= beside(dx, dz);
        }
        return out;
    }

    private static boolean done(ChunkAccess chunk) {
        return chunk != null && chunk.getPersistedStatus().isOrAfter(ChunkStatus.FULL);
    }

    /** Whether the features of a chunk are placed: in this run of the game, or by its saved status. */
    static boolean decorated(ChunkAccess chunk) {
        return chunk != null && (ChunkMarks.decorated(chunk) || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES));
    }

    private static ChunkAccess chunkAt(WorldGenRegion region, ChunkAccess own, int x, int z) {
        if (own.getPos().x == x && own.getPos().z == z) return own;
        GenerationChunkHolder holder = region.cache.get(x, z);
        return holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
    }
}
