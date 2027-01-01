package testmod1710;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.launchwrapper.ITweaker;
import legacyconnector.v1_7_10.net.minecraft.launchwrapper.LaunchClassLoader;

/** A tweaker a mod's manifest names; the mod's code asks it later for what it was given. */
public class OwnTweaker1710 implements ITweaker {
    public static final List<String> CALLS = new ArrayList<>();

    @Override public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) { CALLS.add("options " + gameDir.getName()); }
    @Override public void injectIntoClassLoader(LaunchClassLoader loader) { CALLS.add("loader"); }
    @Override public String getLaunchTarget() { return ""; }
    @Override public String[] getLaunchArguments() { return new String[0]; }

    public static class Second extends OwnTweaker1710 {
        @Override public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) { CALLS.add("second"); }
        @Override public void injectIntoClassLoader(LaunchClassLoader loader) { throw new IllegalStateException("its own fault"); }
    }
}
