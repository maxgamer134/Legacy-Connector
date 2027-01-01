package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
import java.util.Collections;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;

/**
 * The legacy {@code World} views of server levels, so that each lets its level go once the server has stopped. Old mods keep worlds, tile entities and
 * entities in static fields for the whole game (a set of tile entities that listen for clicks, the last popup); in 1.7.10 as here one of them held the
 * whole server of a singleplayer world that was left, with all its chunks. The mod keeps its object, but behind it is no level any more: the view answers
 * like a world a mod builds itself, which sees empty space. Views are held weakly here.
 *
 * <p>The view of a generation region is not in the list: ZGC frees nothing that is only weakly held before a full collection, so every region of the last
 * minutes stayed in memory with all its chunks. Such a view reaches its level through the {@link Hold} of that level alone, which is let go here for all of
 * them at once, and it enters the list when somebody still uses it after its region is over.
 */
public final class StoppedServerViews {
    /** A view of a level. */
    public interface View {
        /** The server has stopped: drop the level and what was read from it. */
        void mcc$letGo();

        /** What the view stands on, or null. */
        LevelAccessor mcc$standsOn();
    }

    /**
     * An old mod's own object that leads to a level through its modern counterpart: a tile entity through its block entity, an entity through the game's.
     * Emptying the world views is not enough for these: mods keep listening tile entities in static sets and the last boss in their boss bar.
     */
    public interface Kept {
        /** The level its modern counterpart is in, or null. */
        LevelAccessor mcc$keptOn();

        /** That level is left for good: the object stays the mod's, with the values it had, and leads to the level no more. */
        void mcc$left();
    }

    private static final Set<View> VIEWS = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    /** The views of client levels, which are left when the player goes back to the menu and not when a server stops. */
    private static final Set<View> CLIENT_VIEWS = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    private static final Set<Kept> KEPT = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    /** What the views of a level's generation regions have in place of the level. */
    public static final class Hold {
        private volatile LevelAccessor level;

        private Hold(LevelAccessor level) {
            this.level = level;
        }

        /** The level, or null once its server has stopped. */
        public LevelAccessor level() {
            return level;
        }
    }

    /** One per level, as long as a view has it. */
    private static final java.util.Map<LevelAccessor, Hold> HOLDS = new MapMaker().weakKeys().weakValues().makeMap();

    /** The hold of a region's level. */
    public static Hold hold(LevelAccessor level) {
        return level == null ? null : HOLDS.computeIfAbsent(level, Hold::new);
    }

    static {
        LevelReleases.onServerStopped(StoppedServerViews::letGo);
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Memory");

    /** Classes whose objects could not let go, each logged once. */
    private static final Set<String> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private StoppedServerViews() {}

    /** Remembers a view over {@code access} when that belongs to a server and is no generation region. */
    public static void track(View view, LevelAccessor access) {
        if (access instanceof WorldGenLevel && !(access instanceof WorldGenRegion)) VIEWS.add(view);
        else if (access instanceof net.minecraft.world.level.Level level && level.isClientSide()) CLIENT_VIEWS.add(view);
    }

    /** Remembers an old mod's tile entity or entity (weakly) for the end of the level it is in then. */
    public static void keep(Kept kept) {
        KEPT.add(kept);
    }

    /** Remembers the view of a region that is over: from now on it reads the full level and keeps things of it. */
    public static void outlived(View view) {
        VIEWS.add(view);
    }

    /** Whether the view is in the list (for tests). */
    static boolean tracked(View view) {
        return VIEWS.contains(view);
    }

    /** No world is open any more: what old mods keep of the client levels that were {@code left} lets them go. Client thread. */
    public static void letGoClient(java.util.function.Predicate<LevelAccessor> left) {
        leave(on -> on.isClientSide() && left.test(on));
        for (View view : CLIENT_VIEWS) {
            LevelAccessor on = view.mcc$standsOn();
            if (on != null && !left.test(on)) continue;
            CLIENT_VIEWS.remove(view);
            if (on != null) view.mcc$letGo();
        }
    }

    /** The world view an object goes on with, or null when there is none: the object lets go of its level either way. */
    public static <T> T lastView(java.util.function.Supplier<T> view) {
        try {
            return view.get();
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add("view")) LOG.warn("A world that was left cannot be shown to the old mod objects that were in it", e);
            return null;
        }
    }

    /** Before the views: what is kept may ask for the view of its level a last time. */
    private static void leave(java.util.function.Predicate<LevelAccessor> left) {
        for (Kept kept : KEPT) {
            LevelAccessor on = kept.mcc$keptOn();
            if (on == null || !left.test(on)) continue;
            try {
                kept.mcc$left();
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.add(kept.getClass().getName())) LOG.warn("{} still leads to the level it was in", kept.getClass().getName(), e);
            }
        }
    }

    static void letGo(MinecraftServer server) {
        leave(on -> on instanceof WorldGenLevel level && level.getLevel() != null && level.getLevel().getServer() == server);
        for (Hold hold : HOLDS.values()) {
            if (hold.level instanceof WorldGenLevel level && level.getLevel() != null && level.getLevel().getServer() == server) hold.level = null;
        }
        for (View view : VIEWS) {
            LevelAccessor on = view.mcc$standsOn();
            if (on != null && (!(on instanceof WorldGenLevel level) || level.getLevel() == null || level.getLevel().getServer() != server)) continue;
            VIEWS.remove(view);
            if (on != null) view.mcc$letGo();
        }
    }
}
