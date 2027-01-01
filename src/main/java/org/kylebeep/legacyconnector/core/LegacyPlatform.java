package org.kylebeep.legacyconnector.core;

/**
 * One legacy Forge version's lifecycle semantics. Implemented once per shim family; the core decides *when*
 * phases happen, the platform decides *what* a phase means for that version's API.
 */
public interface LegacyPlatform {
    String version();

    /** Load and instantiate the {@code @Mod} class, inject {@code @Instance}/{@code @SidedProxy}/metadata. */
    void construct(LegacyModRecord mod) throws Exception;

    /** The mods FML told the other side of when somebody joined: id and version of each. */
    default java.util.Map<String, String> modsToTell() {
        return java.util.Map.of();
    }

    /**
     * Asks the mods' own checks about the mods of the other side, which is a server or a client ({@code ofServer}).
     *
     * @return id and name of the mods that refuse it
     */
    default java.util.Map<String, String> refusing(java.util.Map<String, String> mods, boolean ofServer) {
        return java.util.Map.of();
    }

    /** Called once before any legacy preInit runs, with all mods of this version constructed. */
    default void beforePreInit() {}

    /**
     * Coremod containers get the lifecycle events as well, once per phase and not per mod: "preInit" before the mods' preInit,
     * "init" before their init, "postInit" before their postInit; "preInitDone", "initDone" and "postInitDone" follow each of them.
     */
    default void coreModPhase(String phase) {}

    void preInit(LegacyModRecord mod) throws Exception;

    /**
     * The mods in the order of the next loading step: a mod may have changed its loader's list. Other platforms' mods stay in their places. In 1.12.2 every
     * mod stays in the list; in 1.7.10 one that was taken out of the loader's hears nothing more, as in FML.
     */
    default java.util.List<LegacyModRecord> steps(java.util.List<LegacyModRecord> mods) {
        return mods;
    }

    /** Between preInit and init. 1.12 posts its {@code RegistryEvent.Register<T>} events here. */
    default void registryEvents() {}

    void init(LegacyModRecord mod) throws Exception;

    /** After every mod's init, before any postInit: deliver inter-mod messages (FML order). */
    default void interMod(LegacyModRecord mod) throws Exception {}

    /** Messages that arrived after the IMC phase (from NeoForge mods, see CrossImc): delivered as another IMC event, the loader state untouched. */
    default void lateInterMod(LegacyModRecord mod) throws Exception {}

    void postInit(LegacyModRecord mod) throws Exception;

    /** After every mod's postInit: flush deferred registrations (block items, recipes, ...). */
    default void afterPostInit() {}

    default void loadComplete(LegacyModRecord mod) throws Exception {}

    /** After every mod's last loading phase, the late ones' too. */
    default void loaded() {}

    /** The version's blocks and items for worlds saved with names its mods do not register any more; null when the version had no such event. */
    default MissingContent.Lane missingContent() {
        return null;
    }

    /** The version's block and item numbers, which a world keeps; null when it keeps none. */
    /** How this platform hosts the content of a world the original game wrote; null: it cannot. */
    default org.kylebeep.legacyconnector.core.original.OriginalLane originalWorld() {
        return null;
    }

    default java.util.List<? extends org.kylebeep.legacyconnector.core.numbers.SavedNumbers.Lane> savedNumbers() {
        return java.util.List.of();
    }
}
