package legacyconnector.v1_7_10.minetweaker;

import legacyconnector.v1_7_10.minetweaker.api.server.ICommandFunction;
import org.kylebeep.legacyconnector.compat.minetweaker.MineTweakerHost1710;

/** The platform-side half of MineTweaker 3's API (command registration, reload events); reload is native CraftTweaker's {@code /reload}. */
public class MineTweakerImplementationAPI {
    public static void addMineTweakerCommand(String name, String[] description, ICommandFunction function) {
        MineTweakerHost1710.server().addMineTweakerCommand(name, description, function);
    }

    /** Posted before and after the scripts run: native CraftTweaker's with the data packs, translated ones on KubeJS. */
    public static class ReloadEvent {
    }

    public static legacyconnector.v1_7_10.minetweaker.api.event.IEventHandle onReloadEvent(legacyconnector.v1_7_10.minetweaker.util.IEventHandler<ReloadEvent> handler) {
        return MineTweakerHost1710.onReload(handler, false);
    }

    public static legacyconnector.v1_7_10.minetweaker.api.event.IEventHandle onPostReload(legacyconnector.v1_7_10.minetweaker.util.IEventHandler<ReloadEvent> handler) {
        return MineTweakerHost1710.onReload(handler, true);
    }

    public static void reload() {
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/MineTweaker").info("MineTweaker reload requested: use /reload for native CraftTweaker scripts");
    }
}
