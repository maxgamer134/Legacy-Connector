package org.kylebeep.legacyconnector.mixinplugin.late;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.List;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * Runs {@code hurt.HurtHits}, or the class of this package named by {@code -Dfixture.run}, in a JVM of its own on the game's classes as the real Mixin and
 * MixinExtras make them of the configs in the arguments.
 */
public final class HurtRun {
    /** Mixin itself, and what knows the mixins, exist once; everything else is loaded anew, through Mixin. */
    private static final List<String> SHARED = List.of("java.", "javax.", "jdk.", "sun.", "com.sun.", "org.spongepowered.", "com.llamalad7.", "org.objectweb.", "org.slf4j.",
            "org.apache.", "org.kylebeep.legacyconnector.mixinplugin.");

    private static final String RUN = "org.kylebeep.legacyconnector.mixinplugin.late." + System.getProperty("fixture.run", "hurt.HurtHits");
    private static final List<String> MIXED = List.of("net.minecraft.world.entity.", "net.neoforged.neoforge.common.", "net.minecraft.world.level.block.",
            "net.minecraft.server.packs.repository.", "net.minecraft.world.level.chunk.status.", "net.minecraft.client.multiplayer.",
            "net.minecraft.client.sounds.", "com.mojang.blaze3d.audio.");

    private HurtRun() {}

    private static final class Game extends ClassLoader {
        private final IMixinTransformer transformer;

        Game(IMixinTransformer transformer) {
            super(HurtRun.class.getClassLoader());
            this.transformer = transformer;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            boolean own = name.startsWith(RUN.substring(0, RUN.lastIndexOf('.') + 1)) || SHARED.stream().noneMatch(name::startsWith);
            if (!own) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c != null) return c;
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    byte[] b = in == null ? transformer.generateClass(MixinEnvironment.getCurrentEnvironment(), name) : in.readAllBytes();
                    if (b == null) throw new ClassNotFoundException(name);
                    if (MIXED.stream().anyMatch(name::startsWith)) b = transformer.transformClassBytes(name, name, b);
                    return defineClass(name, b, 0, b.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        go.setAccessible(true);
        go.invoke(null, MixinEnvironment.Phase.INIT);
        go.invoke(null, MixinEnvironment.Phase.DEFAULT);
        for (String config : args) Mixins.addConfiguration(config);
        IMixinTransformer transformer = FixtureMixinService.factory().createTransformer();
        if (MixinEnvironment.getDefaultEnvironment().getActiveTransformer() == null) MixinEnvironment.getDefaultEnvironment().setActiveTransformer(transformer);
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        try {
            new Game(transformer).loadClass(RUN).getMethod("run").invoke(null);
            System.out.println("DONE");
        } catch (Throwable t) {
            t.printStackTrace(System.out);
        }
        System.exit(0);
    }
}
