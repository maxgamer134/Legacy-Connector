package org.kylebeep.legacyconnector.originalcheck.modern;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Starts a program of this check on our side with the layer's own mixins in the game's classes, as a game has them: the interfaces and answers a mod finds
 * there are often a mixin's ({@code ItemStack} as Forge's {@code INBTSerializable}). No launcher, no mod.
 *
 * <p>{@code Mixed <file with one jar or folder per line> <mixin configs, by commas> <main class> [arguments]}</p>
 */
public final class Mixed extends URLClassLoader {
    /** Name and bytes of a class to what the mixins make of it (bytes null: a class only Mixin knows). */
    private volatile BiFunction<String, byte[], byte[]> mixins;

    static {
        registerAsParallelCapable();
    }

    private Mixed(URL[] files) {
        super("ours", files, ClassLoader.getPlatformClassLoader());
    }

    public static void main(String[] args) throws Throwable {
        List<URL> files = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(args[0]))) if (!line.isBlank()) files.add(Path.of(line.trim()).toUri().toURL());
        Mixed loader = new Mixed(files.toArray(new URL[0]));
        Thread.currentThread().setContextClassLoader(loader);
        Method start = Class.forName(Mixed.class.getPackageName() + ".MixinStart", true, loader).getMethod("start", String.class);
        @SuppressWarnings("unchecked")
        var made = (BiFunction<String, byte[], byte[]>) start.invoke(null, args[1]);
        loader.mixins = made;
        Class.forName(args[2], true, loader).getMethod("main", String[].class).invoke(null, (Object) java.util.Arrays.copyOfRange(args, 3, args.length));
    }

    private static boolean mixed(String name) {
        return name.startsWith("net.minecraft.") || name.startsWith("net.neoforged.neoforge.") || name.startsWith("com.mojang.");
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        URL file = findResource(name.replace('.', '/') + ".class");
        var change = mixins;
        byte[] code;
        try {
            if (file == null) {
                code = change == null ? null : change.apply(name, null);
                if (code == null) throw new ClassNotFoundException(name);
            } else {
                if (change == null || !mixed(name)) return super.findClass(name);
                try (InputStream in = file.openStream()) {
                    code = change.apply(name, in.readAllBytes());
                }
            }
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }
        int dot = name.lastIndexOf('.');
        if (dot > 0 && getDefinedPackage(name.substring(0, dot)) == null) {
            try {
                definePackage(name.substring(0, dot), null, null, null, null, null, null, null);
            } catch (IllegalArgumentException e) {
                // another thread was first
            }
        }
        return defineClass(name, code, 0, code.length);
    }
}
