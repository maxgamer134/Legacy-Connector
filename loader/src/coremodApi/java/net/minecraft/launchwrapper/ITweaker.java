package net.minecraft.launchwrapper;

import java.io.File;
import java.util.List;

/** LaunchWrapper's hook for tweakers. Legacy coremod plugins that also act as tweakers (CodeChickenCore) implement it, and so does the tweaker a 1.7.10 mod's manifest names. */
public interface ITweaker {
    void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile);

    void injectIntoClassLoader(LaunchClassLoader classLoader);

    String getLaunchTarget();

    String[] getLaunchArguments();
}
