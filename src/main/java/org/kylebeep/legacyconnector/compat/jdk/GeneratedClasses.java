package org.kylebeep.legacyconnector.compat.jdk;

import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Classes a mod writes while the game runs and defines itself. The mod is told the old game's class names ({@link LegacyClassNames}) and writes them into
 * its byte code, where no such class exists: ForgeMultipart's pass-through parts for an inventory or a fluid handler were never defined. Their class names
 * are moved to where the game's classes are before the class is defined. Member names stay: the mod read them from the classes it is given.
 */
public final class GeneratedClasses {
    private GeneratedClasses() {}

    /** The byte code for {@code ClassLoader.defineClass}: the same array when it names nothing that has moved. */
    public static byte[] translate(byte[] bytes, int offset, int length, String root, Predicate<String> exists) {
        try {
            byte[] in = offset == 0 && length == bytes.length ? bytes : java.util.Arrays.copyOfRange(bytes, offset, offset + length);
            boolean[] moved = {false};
            var writer = new ClassWriter(0);
            new ClassReader(in).accept(new ClassRemapper(writer, new Remapper() {
                @Override
                public String map(String name) {
                    if (!name.startsWith("net/minecraft/") && !name.startsWith("net/minecraftforge/") && !name.startsWith("cpw/mods/fml/")) return name;
                    String there = root + name;
                    if (!exists.test(there)) return name; // a class of the modern game keeps its name
                    moved[0] = true;
                    return there;
                }
            }), 0);
            return moved[0] ? writer.toByteArray() : null;
        } catch (RuntimeException e) {
            return null; // not a class the reader takes: the definition says so itself
        }
    }

    /** The shim a mod of that version was written against. */
    /** Null for a version without a shim of its own names (the versions since 1.13 are translated in place). */
    static String root(String version) {
        if (version.startsWith("b")) return "legacyconnector/vb1_7_3/";
        if (version.matches("1\\.(8|9|10|11|12)(\\..*)?")) return "legacyconnector/v1_12_2/";
        return version.matches("1\\.[2-7](\\..*)?") ? "legacyconnector/v1_7_10/" : null;
    }

    private static boolean shimHas(String internalName) {
        var loader = GeneratedClasses.class.getClassLoader();
        try {
            Class.forName(internalName.replace('/', '.'), false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** {@code defineClass(..., byte[] b, int off, int len, ...)}'s arguments, with the byte code translated; the same array when nothing changes. */
    static Object[] arguments(Object[] args, String version) {
        String root = root(version);
        if (args == null || root == null) return args;
        for (int i = 0; i + 2 < args.length; i++) {
            if (!(args[i] instanceof byte[] bytes) || !(args[i + 1] instanceof Integer offset) || !(args[i + 2] instanceof Integer length)) continue;
            byte[] out = translate(bytes, offset, length, root, GeneratedClasses::shimHas);
            if (out == null) return args;
            Object[] changed = args.clone();
            changed[i] = out;
            changed[i + 1] = 0;
            changed[i + 2] = out.length;
            return changed;
        }
        return args;
    }
}
