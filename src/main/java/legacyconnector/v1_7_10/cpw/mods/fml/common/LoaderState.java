package legacyconnector.v1_7_10.cpw.mods.fml.common;

/** FML's loader lifecycle states, and (nested) the per-mod states events report. */
public enum LoaderState {
    NOINIT, LOADING, CONSTRUCTING, PREINITIALIZATION, INITIALIZATION, POSTINITIALIZATION, AVAILABLE, SERVER_ABOUT_TO_START,
    SERVER_STARTING, SERVER_STARTED, SERVER_STOPPING, SERVER_STOPPED, ERRORED;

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
