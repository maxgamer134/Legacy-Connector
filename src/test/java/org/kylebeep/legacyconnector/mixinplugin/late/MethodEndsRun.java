package org.kylebeep.legacyconnector.mixinplugin.late;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;

/** Applies the mixins {@code CoremodMethodEndsTest} generated with the real Mixin, in a JVM of its own, and calls the methods. Argument: the config. */
public final class MethodEndsRun {
    private static final String PLACES = "org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodShimPlaces", TAG = "legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound";

    private MethodEndsRun() {}

    private static byte[] read(String name) throws Exception {
        try (InputStream in = MethodEndsRun.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            return in.readAllBytes();
        }
    }

    public static void main(String[] args) throws Exception {
        MixinBootstrap.init();
        Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        go.setAccessible(true);
        go.invoke(null, MixinEnvironment.Phase.INIT);
        go.invoke(null, MixinEnvironment.Phase.DEFAULT);
        Mixins.addConfiguration(args[0]);
        var transformer = FixtureMixinService.factory().createTransformer();
        Map<String, byte[]> own = new HashMap<>();
        for (String name : new String[] {EndsTarget.class.getName(), TAG}) own.put(name, transformer.transformClassBytes(name, name, read(name)));
        ClassWriter places = new ClassWriter(0);
        String standIn = EndsHooks.class.getName() + "$Places";
        new ClassReader(read(standIn)).accept(new ClassRemapper(places, new SimpleRemapper(standIn.replace('.', '/'), PLACES.replace('.', '/'))), 0);
        own.put(PLACES, places.toByteArray());
        ClassLoader game = new ClassLoader(MethodEndsRun.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                byte[] bytes = own.get(name);
                if (bytes == null) return super.loadClass(name, resolve);
                Class<?> c = findLoadedClass(name);
                return c != null ? c : defineClass(name, bytes, 0, bytes.length);
            }
        };
        Class<?> type = Class.forName(EndsTarget.class.getName(), true, game);
        Object target = type.getConstructor().newInstance();
        say("flag", type.getMethod("flag").invoke(target));
        say("pick1", type.getMethod("pick", int.class, long.class).invoke(target, 2, 9L));
        say("pick2", type.getMethod("pick", int.class, long.class).invoke(target, 4, 9L));
        say("name", type.getMethod("name", String.class).invoke(null, "a"));
        for (int n : new int[] {0, 1, 5}) say("run" + n, type.getMethod("run", int.class).invoke(target, n));
        say("measure5", type.getMethod("measure", double.class).invoke(target, 5.0));
        say("measure1", type.getMethod("measure", double.class).invoke(target, 1.0));
        say("broken", type.getMethod("broken").invoke(target));
        say("closed", type.getMethod("closed").invoke(target));
        Class<?> tag = Class.forName(TAG, true, game);
        say("tag", tag.getMethod("hasNoTags").invoke(tag.getConstructor().newInstance()));
        System.out.println("DONE");
        System.exit(0);
    }

    private static void say(String what, Object answer) {
        System.out.println("RUN " + what + "=" + answer + " " + EndsHooks.LOG);
        EndsHooks.LOG.clear();
    }
}
