package org.kylebeep.legacyconnector.core.worldgen;

import java.lang.ref.WeakReference;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.ServerWork;
import org.kylebeep.legacyconnector.core.StoppedServerViews;

/**
 * What a legacy {@code World} view stands on. A generation region is held weakly: it lives for one generation step but holds every chunk around the one
 * being generated, and legacy objects keep the world they were made in (the view of a chest a generator filled, a mod's own object). One such object
 * kept all those chunks in memory for as long as it lived. The thread that generates keeps its region itself ({@link ThreadRegion}); once the region is gone the
 * view answers for the full level. Any other accessor is held as before.
 */
public final class RegionRef {
    private LevelAccessor strong;
    private final WeakReference<WorldGenRegion> region;
    /** The thread that made the view of a region, which is the one that generates with it. */
    private final long maker;
    /** The region's full level, let go with all others of its server ({@link StoppedServerViews}). */
    private volatile StoppedServerViews.Hold hold;
    /** The view this belongs to while its region was never seen to be over. */
    private volatile StoppedServerViews.View view;
    /** The level once its server has stopped, see {@link #letGo}. */
    private volatile WeakReference<LevelAccessor> left;

    public RegionRef(LevelAccessor access) {
        this(access, null);
    }

    /** @param view what stands on it: remembered for the end of the server once it is used after its region ({@link StoppedServerViews#outlived}) */
    public RegionRef(LevelAccessor access, StoppedServerViews.View view) {
        if (access instanceof WorldGenRegion r) {
            strong = null;
            maker = Thread.currentThread().threadId();
            region = new WeakReference<>(r);
            hold = StoppedServerViews.hold(r.getLevel());
            this.view = view;
        } else {
            strong = access;
            maker = 0;
            region = null;
        }
    }

    public boolean isRegion() {
        return region != null;
    }

    /** The accessor, or the full level when it was a region that no longer exists. */
    public LevelAccessor get() {
        LevelAccessor own;
        if (region == null) {
            own = strong;
        } else {
            own = region.get();
            if (own == null) {
                outlived();
                own = held();
            }
        }
        if (own != null) return own;
        WeakReference<LevelAccessor> gone = left;
        return gone == null ? null : gone.get();
    }

    /** The region's full level until its server has stopped; null when this is no region. */
    public Level fullLevel() {
        return held() instanceof Level level ? level : null;
    }

    private LevelAccessor held() {
        StoppedServerViews.Hold h = hold;
        return h == null ? null : h.level();
    }

    /**
     * Whether another thread than the one that generated with the region uses it now that it is over ({@link RegionChunks#over}): a mod's own thread that
     * works on the chunks its generator was handed (Mystcraft's profiler, #308). Costs the generating thread one comparison.
     *
     * <p>A thread that generates itself is none of those: a generator can keep the world of an earlier chunk and run on another worker with it. The full
     * level would make it wait for the chunk it is making. A step of the game's generation is known by {@link ServerWork}, also when it had to run without
     * its mod's lock; what runs beside a step (the biomes) by the lock.</p>
     */
    public boolean overElsewhere(WorldGenRegion own) {
        return maker != Thread.currentThread().threadId() && !ServerWork.serverSide() && RegionChunks.over(own) && !LegacyModLocks.holdsAny();
    }

    /** The view is used although its region is over. */
    public void outlived() {
        StoppedServerViews.View v = view;
        if (v == null) return;
        view = null;
        StoppedServerViews.outlived(v);
    }

    /** Holds the level only weakly from now on: its server has stopped, and what still has this view must not keep the server. */
    public void letGo() {
        LevelAccessor full = region == null ? strong : held();
        strong = null;
        hold = null;
        if (full != null) left = new WeakReference<>(full);
    }
}
