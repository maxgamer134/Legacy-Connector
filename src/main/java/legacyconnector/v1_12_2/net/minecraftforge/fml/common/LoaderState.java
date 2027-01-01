package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.*;

/** FML's loader lifecycle states, and (nested) the per-mod states events report. */
public enum LoaderState {
    NOINIT, LOADING, CONSTRUCTING, PREINITIALIZATION, INITIALIZATION, POSTINITIALIZATION, AVAILABLE, SERVER_ABOUT_TO_START,
    SERVER_STARTING, SERVER_STARTED, SERVER_STOPPING, SERVER_STOPPED, ERRORED;

    public boolean hasEvent() {
        return this != NOINIT && this != LOADING && this != ERRORED;
    }

    public FMLStateEvent getEvent(Object... data) {
        return switch (this) {
            case CONSTRUCTING -> new FMLConstructionEvent(data);
            case PREINITIALIZATION -> new FMLPreInitializationEvent(data);
            case INITIALIZATION -> new FMLInitializationEvent();
            case POSTINITIALIZATION -> new FMLPostInitializationEvent();
            case AVAILABLE -> new FMLLoadCompleteEvent();
            case SERVER_ABOUT_TO_START -> new FMLServerAboutToStartEvent(data);
            case SERVER_STARTING -> new FMLServerStartingEvent(data);
            case SERVER_STARTED -> new FMLServerStartedEvent(data);
            case SERVER_STOPPING -> new FMLServerStoppingEvent(data);
            case SERVER_STOPPED -> new FMLServerStoppedEvent(data);
            default -> null;
        };
    }

    /** What became of a mod; read as FML's words for it, with the letter of FML's crash reports. */
    public enum ModState {
        UNLOADED("Unloaded", "U"), LOADED("Loaded", "L"), CONSTRUCTED("Constructed", "C"), PREINITIALIZED("Pre-initialized", "H"),
        INITIALIZED("Initialized", "I"), POSTINITIALIZED("Post-initialized", "J"), AVAILABLE("Available", "A"), DISABLED("Disabled", "D"),
        ERRORED("Errored", "E");

        private final String label;
        private final String marker;

        ModState(String label, String marker) {
            this.label = label;
            this.marker = marker;
        }

        public String getMarker() {
            return marker;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
