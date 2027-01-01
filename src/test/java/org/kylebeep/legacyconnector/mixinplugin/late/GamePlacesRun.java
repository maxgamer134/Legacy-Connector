package org.kylebeep.legacyconnector.mixinplugin.late;

import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

/**
 * The game's classes with mixins of the layer in them, called: in a JVM of its own, in a class loader that has every class itself. Arguments: the config,
 * the method of {@link PlacesChecks}, the target classes (by commas), and {@code <class>=<test class>} for each class a test class stands in for.
 */
public final class GamePlacesRun {
    private static final String[] SHARED = {"java.", "javax.", "jdk.", "sun.", "com.sun.", "org.w3c.", "org.xml.", "org.spongepowered.", "org.objectweb.asm.", "com.llamalad7.",
            "org.slf4j.", "org.apache.logging.", FixtureMixinService.class.getName(), GamePlacesRun.class.getName()};

    private GamePlacesRun() {}

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true); // the game takes System.out for its log
        try {
            MixinBootstrap.init();
            Method go = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
            go.setAccessible(true);
            go.invoke(null, MixinEnvironment.Phase.INIT);
            go.invoke(null, MixinEnvironment.Phase.DEFAULT);
            Mixins.addConfiguration(args[0]);
            var transformer = FixtureMixinService.factory().createTransformer();
            if (MixinEnvironment.getDefaultEnvironment().getActiveTransformer() == null) MixinEnvironment.getDefaultEnvironment().setActiveTransformer(transformer);
            com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
            Map<String, byte[]> own = new HashMap<>();
            for (String target : args[2].split(",")) own.put(target, transformer.transformClassBytes(target, target, read(target)));
            for (int i = 3; i < args.length; i++) {
                String[] pair = args[i].split("=");
                ClassWriter w = new ClassWriter(0);
                new ClassReader(read(pair[1])).accept(new ClassRemapper(w, new SimpleRemapper(pair[1].replace('.', '/'), pair[0].replace('.', '/'))), 0);
                own.put(pair[0], w.toByteArray());
            }
            List<URL> urls = new ArrayList<>();
            for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) urls.add(new File(entry).toURI().toURL());
            ClassLoader game = new Game(urls.toArray(URL[]::new), own, transformer);
            Thread.currentThread().setContextClassLoader(game);
            @SuppressWarnings("unchecked")
            var said = (Map<String, Object>) Class.forName(PlacesChecks.class.getName(), true, game).getMethod(args[1]).invoke(null);
            said.forEach((what, answer) -> out.println("RUN " + what + "=" + answer));
            out.println("DONE");
        } catch (Throwable t) {
            t.printStackTrace(out);
        }
        out.flush();
        Runtime.getRuntime().halt(0);
    }

    private static byte[] read(String name) throws Exception {
        try (InputStream in = GamePlacesRun.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            return in.readAllBytes();
        }
    }

    private static final class Game extends URLClassLoader {
        private final Map<String, byte[]> own;
        private final IMixinTransformer transformer;

        Game(URL[] urls, Map<String, byte[]> own, IMixinTransformer transformer) {
            super(urls, GamePlacesRun.class.getClassLoader());
            this.own = own;
            this.transformer = transformer;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c != null) return c;
                byte[] bytes = own.get(name);
                if (bytes != null) return defineClass(name, bytes, 0, bytes.length);
                boolean shared = false;
                for (String start : SHARED) shared |= name.startsWith(start);
                try {
                    return shared ? super.loadClass(name, resolve) : findClass(name);
                } catch (ClassNotFoundException e) {
                    // the classes MixinExtras makes for captured locals
                    byte[] made = transformer.generateClass(MixinEnvironment.getCurrentEnvironment(), name);
                    if (made == null) {
                        for (var one : com.llamalad7.mixinextras.utils.ClassGenUtils.getDefinitions().entrySet()) {
                            if (one.getKey().replace('/', '.').equals(name)) made = one.getValue();
                        }
                    }
                    if (made != null) return defineClass(name, made, 0, made.length);
                    if (shared) throw e;
                    return super.loadClass(name, resolve);
                }
            }
        }
    }
}
