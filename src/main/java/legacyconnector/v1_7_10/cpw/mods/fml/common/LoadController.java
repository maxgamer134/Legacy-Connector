package legacyconnector.v1_7_10.cpw.mods.fml.common;

/** FML's mod load controller; coremod containers receive one when they register their event bus. */
public class LoadController {
    /** FML's lifecycle bus (one for the game); the lifecycle posts its events to it too (see Loader's coremod buses). */
    private static final com.google.common.eventbus.EventBus MASTER =
            new org.kylebeep.legacyconnector.core.event.MasterBus(legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLEvent.class);
    private final com.google.common.eventbus.EventBus masterChannel = MASTER;
    /**
     * FML's field for the mod whose code runs (registrations are attributed to it). One for the game, so it is static here; mods that read it and
     * put another mod's container into it by reflection (to register an entry under that mod) find it as in FML.
     */
    private static volatile ModContainer activeContainer;

    public static ModContainer mcc$active() {
        return activeContainer;
    }

    public static void mcc$setActive(ModContainer container) {
        activeContainer = container;
    }

    public static org.kylebeep.legacyconnector.core.event.MasterBus mcc$master() {
        return (org.kylebeep.legacyconnector.core.event.MasterBus) MASTER;
    }

    /** For a controller without a loader of its own (tests): the game's is asked when needed. */
    public LoadController() {
        this(null);
    }

    public LoadController(Loader loader) {
        this.loader = loader;
    }

    private final Loader loader;
    /** FML's list of the mods that hear the lifecycle events, in the order they hear them. A mod may reorder it or put its own list here (see {@link #mcc$order}). */
    private java.util.List<ModContainer> activeModList = new java.util.ArrayList<>();
    /** The mods {@link #activeModList} was last filled from, in the layer's order. */
    private java.util.List<ModContainer> mcc$listed = java.util.List.of();

    /** The live list: what a mod changes in it counts from the next lifecycle event on. */
    public synchronized java.util.List<ModContainer> getActiveModList() {
        java.util.List<ModContainer> now = (loader != null ? loader : Loader.instance()).getModList();
        if (activeModList == null || !mcc$same(now, mcc$listed)) {
            java.util.List<ModContainer> next;
            if (activeModList == null || mcc$same(activeModList, mcc$listed)) {
                next = new java.util.ArrayList<>(now);
            } else { // a mod's order stays; mods that came since follow it
                var gone = mcc$identities(mcc$listed);
                gone.removeAll(mcc$identities(now));
                var known = mcc$identities(mcc$listed);
                next = new java.util.ArrayList<>();
                for (ModContainer c : activeModList) if (!gone.contains(c)) next.add(c);
                for (ModContainer c : now) if (!known.contains(c)) next.add(c);
            }
            activeModList = next; // never filled in place: another thread may be going through the old one
            mcc$listed = java.util.List.copyOf(now);
        }
        return activeModList;
    }

    private static java.util.Set<Object> mcc$identities(java.util.Collection<?> of) {
        java.util.Set<Object> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        out.addAll(of);
        return out;
    }

    private static boolean mcc$same(java.util.List<?> a, java.util.List<?> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (a.get(i) != b.get(i)) return false;
        return true;
    }

    /**
     * The mods in the order they hear the next lifecycle event: as given, unless a mod changed {@link #activeModList} (one moves itself to the end to
     * have the last word). Mods that are not in that list at all keep their places; one a mod took out of it hears nothing, as in FML.
     */
    public synchronized java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> mcc$order(java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> mods) {
        if (activeModList == null || mcc$same(activeModList, mcc$listed)) return mods;
        java.util.Map<Object, Integer> place = new java.util.IdentityHashMap<>();
        for (int i = 0; i < activeModList.size(); i++) place.putIfAbsent(activeModList.get(i), i);
        var listed = mcc$identities(mcc$listed);
        java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> moved = new java.util.ArrayList<>();
        for (var mod : mods) if (place.containsKey(mod.platformData)) moved.add(mod);
        moved.sort(java.util.Comparator.comparing(mod -> place.get(mod.platformData)));
        var next = moved.iterator();
        java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> out = new java.util.ArrayList<>();
        for (var mod : mods) {
            if (place.containsKey(mod.platformData)) out.add(next.next());
            else if (!listed.contains(mod.platformData)) out.add(mod);
        }
        return out;
    }

    /** {@link #mcc$order} of the game's own controller. */
    public static java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> mcc$eventOrder(java.util.List<org.kylebeep.legacyconnector.core.LegacyModRecord> mods) {
        return Loader.instance().mcc$controller().mcc$order(mods);
    }

    /**
     * Phantom: FML's per-mod lifecycle channels (mod id -> the Guava bus each mod's own state events were posted to). Libraries
     * subscribe to every channel by reflection to hear each mod's preInit (WeaponMod's bundled MCLib); see {@link #mcc$get$eventChannels}.
     */
    @Deprecated
    private com.google.common.collect.ImmutableMap<String, com.google.common.eventbus.EventBus> eventChannels;
    private static final java.util.Map<String, com.google.common.eventbus.EventBus> CHANNELS = new java.util.concurrent.ConcurrentHashMap<>();

    /** One channel per legacy mod known at the time of the read, made on demand (no subscriber: nothing is posted). */
    public static com.google.common.collect.ImmutableMap<String, com.google.common.eventbus.EventBus> mcc$get$eventChannels(LoadController controller) {
        com.google.common.collect.ImmutableMap.Builder<String, com.google.common.eventbus.EventBus> out = com.google.common.collect.ImmutableMap.builder();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (var mod : org.kylebeep.legacyconnector.core.LegacyMods.ordered()) {
            if (!org.kylebeep.legacyconnector.core.LegacyMods.family(mod.version).equals("1.7.10") || !seen.add(mod.legacyId)) continue;
            out.put(mod.legacyId, mcc$channel(mod.legacyId));
        }
        return out.build();
    }

    /** The lifecycle channel of a mod (its container's {@code eventBus}). */
    public static com.google.common.eventbus.EventBus mcc$channel(String modId) {
        return CHANNELS.computeIfAbsent(modId, com.google.common.eventbus.EventBus::new);
    }

    /** After the mod's own handlers ran (FML registered its container first on the channel): the others subscribed to the channel hear the event. */
    public static void mcc$postToChannel(String modId, Object event) {
        com.google.common.eventbus.EventBus bus = modId == null ? null : CHANNELS.get(modId);
        if (bus != null) bus.post(event);
    }

    /** A mod reports an error while loading: logged against the mod (the layer decides itself whether the pack still starts). */
    public void errorOccurred(ModContainer mod, Throwable error) {
        String id = mod == null ? "unknown" : mod.getModId();
        org.apache.logging.log4j.LogManager.getLogger("LegacyConnector").error("Mod {} reported a loading error", id, error);
    }

    /** FML's {@code modStates}, as the last state of each mod id: every lifecycle event a mod went through leaves its state here. */
    private static final java.util.Map<String, LoaderState.ModState> STATES = new java.util.concurrent.ConcurrentHashMap<>();

    /** A mod went through a lifecycle event (or failed one). */
    public static void mcc$modState(String modId, LoaderState.ModState state) {
        if (modId != null && state != null) STATES.put(modId, state);
    }

    /** FML's {@code getModState}: the last state the mod reached; a mod without any is AVAILABLE. */
    LoaderState.ModState getModState(ModContainer mod) {
        return STATES.getOrDefault(mod.getModId(), LoaderState.ModState.AVAILABLE);
    }
}
