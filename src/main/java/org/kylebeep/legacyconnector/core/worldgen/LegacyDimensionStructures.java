package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;

/**
 * What a legacy mod builds in a dimension of its own, for {@code /locate structure} (The Lord of the Rings Mod's Middle-earth). There one call of the mod's
 * chunk provider ({@code populate}) makes the ores, the trees and every building of a chunk, so a run cannot be taken as one structure as
 * {@link LegacyGeneratorStructures} takes a generator's. The buildings are told apart by the calls that build them: the loader marks the methods of the
 * mods' structure classes ({@code BuildingMarks}), which say here when they start ({@link #enter}) and end ({@link #exit}). The outermost of them is the
 * building; what it calls (a tower's own spawner room, the houses of a hall) is part of it.
 *
 * <p>Only while such a building is made are the writes looked at; ores, trees, plants and terrain cost nothing but the question whether their class is a
 * structure. A building that passes for one ({@link LegacyGeneratorStructures#isStructure}) is noted in {@link LegacyStructureIndex} when the chunk's
 * populate is over; a mod dimension has no structure sets, so no start is kept with the chunk. The pieces of a legacy {@code StructureStart} are one
 * structure, in the middle of the whole of it, however many chunks they are built in ({@link #enterStart}).</p>
 *
 * <p>All state belongs to the thread that populates the chunk.</p>
 */
public final class LegacyDimensionStructures {
    private static final ThreadLocal<Scope> SCOPE = new ThreadLocal<>();

    private LegacyDimensionStructures() {}

    /** One populate of a chunk, or one world generator's run in it. */
    public static final class Scope {
        final WorldGenRegion region;
        final Scope outer;
        /** What the thread observed before; it is observed again at the end. */
        final LegacyGeneratorStructures.Observation before;
        /** What the run builds outside the structure classes, under the generator's own id; null: not of interest. */
        final LegacyGeneratorStructures.Observation rest;
        final List<LegacyGeneratorStructures.Observation> built = new ArrayList<>();
        /** The marked calls the thread is in, from the building's own on; empty: no building is made. */
        final ArrayList<Object> calls = new ArrayList<>();
        LegacyGeneratorStructures.Observation building;
        /** The file of {@link #rest} while a building is made. */
        LegacyStructureFiles.Run paused;

        Scope(WorldGenRegion region, Scope outer, LegacyGeneratorStructures.Observation before, Identifier rest) {
            this.region = region;
            this.outer = outer;
            this.before = before;
            this.rest = rest == null ? null : new LegacyGeneratorStructures.Observation(region, rest, null);
            if (this.rest != null) this.rest.subChecked = true;
        }
    }

    /**
     * Starts a populate of a mod dimension's chunk in {@code level}; pass the result to {@link #end}. {@code generator}: the world generator that runs, whose
     * own structure ({@link LegacyGenerators}) is what it builds without a structure class; null for the chunk provider. Null when nothing is recorded.
     */
    public static Scope begin(LevelAccessor level, Object generator) {
        if (!(level instanceof WorldGenRegion region) || RegionChunks.inPreview() || !LegacyGeneratorStructures.enabled()) return null;
        Identifier rest = generator == null ? null : LegacyGeneratorStructures.recordedAs(LegacyGenerators.idOf(generator));
        Scope s = new Scope(region, SCOPE.get(), LegacyGeneratorStructures.observed(), rest);
        SCOPE.set(s);
        LegacyGeneratorStructures.observe(s.rest);
        if (s.rest != null) s.rest.file = LegacyStructureFiles.begin(region, rest);
        return s;
    }

    /** Ends a populate and records what it built. Never throws. */
    public static void end(Scope s) {
        if (s == null) return;
        if (s.building != null) finish(s);
        if (s.rest != null) LegacyStructureFiles.end(s.rest.file);
        if (s.outer == null) SCOPE.remove();
        else SCOPE.set(s.outer);
        LegacyGeneratorStructures.observe(s.before);
        for (LegacyGeneratorStructures.Observation o : s.built) LegacyGeneratorStructures.recordHere(o);
        if (s.rest != null) LegacyGeneratorStructures.recordRun(s.rest);
    }

    /** A method of the structure class instance {@code builder} starts (called by translated mod code). */
    public static void enter(Object builder) {
        Scope s = SCOPE.get();
        if (s == null) return;
        if (s.calls.isEmpty()) {
            Identifier id = LegacyStructureClasses.idOf(builder.getClass());
            if (id == null) return;
            start(s, id);
        }
        s.calls.add(builder);
    }

    /** The method ends, by return or by exception (called by translated mod code). */
    public static void exit(Object builder) {
        Scope s = SCOPE.get();
        if (s == null || s.calls.isEmpty()) return;
        for (int i = s.calls.size() - 1; i >= 0; i--) {
            if (s.calls.get(i) != builder) continue;
            while (s.calls.size() > i) s.calls.remove(s.calls.size() - 1);
            if (i == 0) finish(s);
            return;
        }
    }

    /**
     * A legacy structure start builds the part of its {@code pieces} in one chunk: one structure, found at the middle ({@code x}, {@code z}) of the whole of
     * it. Followed by {@link #exit} with the same {@code start}.
     */
    public static void enterStart(Object start, Collection<?> pieces, int x, int z) {
        Scope s = SCOPE.get();
        if (s == null) return;
        if (s.calls.isEmpty()) {
            Identifier id = null;
            for (Object piece : pieces) if (piece != null && (id = LegacyStructureClasses.idOf(piece.getClass())) != null) break;
            if (id == null) return;
            start(s, id);
            s.building.centre(x, z);
        }
        s.calls.add(start);
    }

    private static void start(Scope s, Identifier id) {
        var o = new LegacyGeneratorStructures.Observation(s.region, id, null);
        o.subChecked = true; // its class is known
        s.building = o;
        LegacyGeneratorStructures.observe(o);
        s.paused = LegacyStructureFiles.pause();
        o.file = LegacyStructureFiles.begin(s.region, id);
    }

    private static void finish(Scope s) {
        LegacyStructureFiles.end(s.building.file);
        LegacyStructureFiles.resume(s.paused);
        s.paused = null;
        LegacyGeneratorStructures.observe(s.rest);
        s.calls.clear();
        if (LegacyGeneratorStructures.isStructure(s.building.builds, s.building.made, s.building.solid, true)) s.built.add(s.building);
        s.building = null;
    }

    /** Pauses the thread's scope (the game places a structure of its own from inside it). */
    static Scope suspend() {
        Scope s = SCOPE.get();
        if (s != null) SCOPE.remove();
        return s;
    }

    static void resume(Scope s) {
        if (s != null) SCOPE.set(s);
    }

    /** How many buildings of the thread's scope are finished: those from here on belong to the call that starts now. */
    static int mark() {
        Scope s = SCOPE.get();
        return s == null ? 0 : s.built.size();
    }

    /** The call that began at {@code mark} was undone in {@code region}: what it built does not stand. */
    static void undone(LevelAccessor region, int mark) {
        Scope s = SCOPE.get();
        if (s == null || s.region != region) return;
        while (s.built.size() > mark) s.built.remove(s.built.size() - 1);
    }
}
