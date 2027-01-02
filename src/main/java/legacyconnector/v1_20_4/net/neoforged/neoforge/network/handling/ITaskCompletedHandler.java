package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import net.minecraft.server.network.ConfigurationTask;

/** NeoForge 20.4's end of a configuration task. */
public interface ITaskCompletedHandler {
    void onTaskCompleted(ConfigurationTask.Type type);
}
