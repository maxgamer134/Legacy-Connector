package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.neoforged.bus.api.Event;

/**
 * Forge 28's {@code ConfigChangedEvent} (Forge 29 removed it with the configuration screens that posted it): mods still listen to it, and some post it
 * from their own screen. The layer posts none, as Forge 28 itself no longer did.
 */
@legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$HasResult
public class ConfigChangedEvent1144 extends Event {
    private final String modID;
    private final boolean isWorldRunning;
    private final boolean requiresMcRestart;
    private final String configID;

    public ConfigChangedEvent1144(String modID, String configID, boolean isWorldRunning, boolean requiresMcRestart) {
        this.modID = modID;
        this.configID = configID;
        this.isWorldRunning = isWorldRunning;
        this.requiresMcRestart = requiresMcRestart;
    }

    public String getModID() {
        return modID;
    }

    public boolean isWorldRunning() {
        return isWorldRunning;
    }

    public boolean isRequiresMcRestart() {
        return requiresMcRestart;
    }

    public String getConfigID() {
        return configID;
    }

    public static class OnConfigChangedEvent extends ConfigChangedEvent1144 {
        public OnConfigChangedEvent(String modID, String configID, boolean isWorldRunning, boolean requiresMcRestart) {
            super(modID, configID, isWorldRunning, requiresMcRestart);
        }
    }

    public static class PostConfigChangedEvent extends ConfigChangedEvent1144 {
        public PostConfigChangedEvent(String modID, String configID, boolean isWorldRunning, boolean requiresMcRestart) {
            super(modID, configID, isWorldRunning, requiresMcRestart);
        }
    }
}
