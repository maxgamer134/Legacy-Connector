package org.kylebeep.legacyconnector.compat.jdk;

/**
 * The names 1.7.10 and 1.12.2 mods are told for the game's classes: {@code net.minecraft.entity.Entity} for {@code legacyconnector.v1_12_2.net.minecraft
 * .entity.Entity}. The loader's {@code GameClassNames} sends a mod's {@code Class.getName} and its like here. A class of the layer that stands for something of
 * the game (the wrapper of a modern item or block) answers with the game class it extends. Any other class answers as itself.
 */
public final class LegacyClassNames {
    private static final String LAYER = "org.kylebeep.legacyconnector.";
    private static final java.util.regex.Pattern IN_TEXT = java.util.regex.Pattern.compile("legacyconnector(?:_synth)?\\.v[0-9_]+\\.(?=net\\.minecraft|cpw\\.mods\\.fml)");

    private LegacyClassNames() {}

    public static String getName(Class<?> c) {
        return original(shown(c).getName());
    }

    public static String getSimpleName(Class<?> c) {
        return shown(c).getSimpleName();
    }

    public static String getCanonicalName(Class<?> c) {
        return original(shown(c).getCanonicalName());
    }

    public static String getTypeName(Class<?> c) {
        return original(shown(c).getTypeName());
    }

    public static String toString(Class<?> c) {
        return c.isPrimitive() ? c.getName() : (c.isInterface() ? "interface " : "class ") + getName(c);
    }

    public static String getName(Package p) {
        return original(p.getName());
    }

    public static String getClassName(StackTraceElement e) {
        return original(e.getClassName());
    }

    /** The nearest game class above one of the layer's own; every other class itself. */
    private static Class<?> shown(Class<?> c) {
        if (!c.getName().startsWith(LAYER)) return c;
        for (Class<?> up = c.getSuperclass(); up != null; up = up.getSuperclass()) if (isGame(up.getName())) return up;
        return c;
    }

    private static boolean isGame(String name) {
        return name.startsWith("legacyconnector.v") || name.startsWith("legacyconnector_synth.v");
    }

    /** A class or package name (or an array's) as the old game had it; a name that is not one of the game's as it is. */
    static String original(String name) {
        if (name == null || name.isEmpty()) return name;
        char first = name.charAt(0);
        if (first == '[') {
            int at = name.indexOf('L');
            return at > 0 && name.endsWith(";") && isGame(name.substring(at + 1)) ? name.substring(0, at + 1) + original(name.substring(at + 1)) : name;
        }
        if (first != 'l' || !isGame(name)) return name;
        int version = name.indexOf('.') + 1, at = name.indexOf('.', version) + 1;
        return at > 0 && (name.startsWith("net.minecraft", at) || name.startsWith("cpw.mods.fml", at)) ? name.substring(at) : name;
    }

    /**
     * Text read back from a save: worlds from before mods were told the original names hold the relocated ones ({@code setString("type", c.getName())}). Only a
     * mod that is told the original names gets them here too; the mods of the versions before 1.7.2 still see the relocated ones on both sides.
     */
    public static String saved(String text) {
        if (text == null || !text.startsWith("legacyconnector")) return text;
        String original = original(text);
        return original == text || !toldOriginals() ? text : original;
    }

    /** The same for a line of a config file, where the name may be the key, the value or a category. */
    public static String savedLine(String line) {
        if (!line.contains("legacyconnector")) return line;
        String original = IN_TEXT.matcher(line).replaceAll("");
        return original.equals(line) || !toldOriginals() ? line : original;
    }

    /** A text without the packages the layer moved the game's classes to, wherever they stand in it; null stays null (a Kotlin class without a name). */
    public static String withoutRoots(String text) {
        return text != null && text.contains("legacyconnector") ? IN_TEXT.matcher(text).replaceAll("") : text;
    }

    /** The version the calling mod was written for, empty for the layer itself. Replaced by tests only, whose classes are in no translated jar. */
    static java.util.function.Supplier<String> caller = org.kylebeep.legacyconnector.util.LegacyCallers::callerWrittenFor;

    static boolean toldOriginals() {
        return toldOriginals(caller.get());
    }

    /** Whether an original name that is asked for can mean an entry saved under the relocated one: for the mods told it, and the layer asking on their behalf. */
    static boolean mayMeanOld() {
        String version = caller.get();
        return version.isEmpty() || toldOriginals(version);
    }

    /** For the version of the calling mod's jar; an unknown caller (the layer itself) gets what was saved. */
    static boolean toldOriginals(String version) {
        if (!version.startsWith("1.")) return false;
        int dot = version.indexOf('.', 2);
        return switch (dot < 0 ? version.substring(2) : version.substring(2, dot)) {
            case "7", "8", "9", "10", "11", "12" -> true; // 1.7.2 to 1.12.2, also as a jar says it itself ("1.9")
            default -> false;
        };
    }
}
