package org.kylebeep.legacyconnector.client;

import net.minecraft.resources.Identifier;
import net.neoforged.fml.loading.progress.ProgressMeter;
import net.neoforged.fml.loading.progress.StartupNotificationManager;

/**
 * Forge 1.12's "ModelLoader: blocks - minecraft:golden_rail 148/309" bars (here "ModelLoader: blocks 148/309 - minecraft:golden_rail", so the
 * count stays in view), for 1.21.1's model loading: one bar each for the block states,
 * the item models and the baking, labelled with the model being worked on. Shown only under the legacy loading screen
 * ({@code earlyWindowProvider = "legacyconnector"}): FML's window and NeoForge's loading overlay draw every bar of FML's startup
 * notifications, so these appear the way Forge's did. One stage runs at a time, on the reload's worker thread.
 */
public final class ModelLoaderProgress {
    private static final int LABEL = 42;
    private static final boolean ON = org.kylebeep.legacyconnector.core.flags.Flags.LEGACY_SPLASH.on();
    private static ProgressMeter meter;
    private static String stage;
    private static int total;
    private static int done;

    private ModelLoaderProgress() {}

    public static synchronized void begin(String name, int steps) {
        if (!ON) return;
        end();
        try {
            stage = "ModelLoader: " + name;
            total = Math.max(1, steps);
            done = 0;
            meter = StartupNotificationManager.addProgressBar(stage, total);
        } catch (RuntimeException | LinkageError e) {
            meter = null;
        }
    }

    public static synchronized void step(Object model) {
        if (meter == null) return;
        done++;
        meter.increment();
        String head = stage + " " + Math.min(done, total) + "/" + total + " - ";
        String name = name(model);
        // FML's label is as wide as its bar (about 42 characters fit before the corner logo): long model ids are cut at the front
        int room = Math.max(8, LABEL - head.length());
        if (name.length() > room) name = "..." + name.substring(name.length() - room + 3);
        meter.label(head + name);
    }

    public static synchronized void end() {
        if (meter == null) return;
        try {
            meter.complete();
        } catch (RuntimeException | LinkageError ignored) {
        }
        meter = null;
    }

    private static String name(Object model) {
        if (model instanceof legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation mrl) return mrl.id().toString();
        if (model instanceof Identifier rl) return rl.toString();
        return String.valueOf(model);
    }
}
