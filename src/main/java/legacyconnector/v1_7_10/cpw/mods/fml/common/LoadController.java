package legacyconnector.v1_7_10.cpw.mods.fml.common;

/** FML's mod load controller; coremod containers receive one when they register their event bus. */
public class LoadController {
    /** FML's lifecycle bus (one for the game); the lifecycle posts its events to it too (see Loader's coremod buses). */
    private static final com.google.common.eventbus.EventBus MASTER = new com.google.common.eventbus.EventBus("FMLMainChannel");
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

    public static com.google.common.eventbus.EventBus mcc$master() {
        return MASTER;
    }

    public LoadController() {
    }

    /** A mod reports an error while loading: logged against the mod (the layer decides itself whether the pack still starts). */
    public void errorOccurred(ModContainer mod, Throwable error) {
        String id = mod == null ? "unknown" : mod.getModId();
        org.apache.logging.log4j.LogManager.getLogger("LegacyConnector").error("Mod {} reported a loading error", id, error);
    }
}
