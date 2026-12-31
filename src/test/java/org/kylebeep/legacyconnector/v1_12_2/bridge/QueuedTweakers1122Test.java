package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.launchwrapper.ITweaker;
import legacyconnector.v1_12_2.net.minecraft.launchwrapper.Launch;
import legacyconnector.v1_12_2.net.minecraft.launchwrapper.LaunchClassLoader;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** LaunchWrapper gave each queued tweaker its options, then the class loader to inject into. */
class QueuedTweakers1122Test {
    private static final List<Object> CALLS = new ArrayList<>();

    @BeforeAll
    static void paths(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
    }

    public static final class Tweaker implements ITweaker {
        public Tweaker() {}

        @Override public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
            CALLS.add("acceptOptions");
            CALLS.add(gameDir);
            CALLS.add(assetsDir);
        }

        @Override public void injectIntoClassLoader(LaunchClassLoader classLoader) {
            CALLS.add("injectIntoClassLoader");
            CALLS.add(classLoader);
        }

        @Override public String getLaunchTarget() {
            return "net.minecraft.client.main.Main";
        }

        @Override public String[] getLaunchArguments() {
            return new String[0];
        }
    }

    @Test
    void aQueuedTweakerGetsItsOptionsAndThenTheClassLoader() throws Exception {
        CALLS.clear();
        // Mixin's property store, which the game's launcher gives and a unit test lacks
        var mixin = org.spongepowered.asm.service.MixinService.class.getDeclaredMethod("getInstance");
        mixin.setAccessible(true);
        var store = org.spongepowered.asm.service.MixinService.class.getDeclaredField("propertyService");
        store.setAccessible(true);
        if (store.get(mixin.invoke(null)) == null)
            store.set(mixin.invoke(null), new org.kylebeep.legacyconnector.mixinplugin.late.FixtureMixinService.Properties());
        Launch.ensureInitialized();
        Object before = Launch.blackboard.get("TweakClasses");
        var gameDir = new File("answers-game");
        try {
            Launch.blackboard.put("TweakClasses", new ArrayList<>(List.of(Tweaker.class.getName())));
            var run = CoreModPlugins1122.class.getDeclaredMethod("runQueuedTweakers", ClassLoader.class, File.class);
            run.setAccessible(true);
            run.invoke(null, Tweaker.class.getClassLoader(), gameDir);
        } finally {
            Launch.blackboard.put("TweakClasses", before);
        }
        assertEquals(List.of("acceptOptions", gameDir, Launch.assetsDir, "injectIntoClassLoader", Launch.classLoader), CALLS);
        assertSame(Launch.classLoader, CALLS.get(4));
    }
}
