package org.kylepitcock.legacyconnector.v1_19_2.migrate;

/**
 * Forward stage C (1.19.2 to 1.20.1): class names of stack frames as 1.19.2 code saw them. 1.19.2 drew GUI through the static helpers of
 * {@code GuiComponent}; 1.20 moved them to {@code GuiGraphics}, which the game (and hosted mods, through {@link LegacyGuiComponent}) calls now. Code that
 * walks the stack and compares frames against {@code GuiComponent.class} (to find which screen or HUD part is drawing) reads a {@code GuiGraphics} frame
 * as the GUI helper frame it was looking for: the class literal of such code names {@link LegacyGuiComponent} after this stage, so that is the name the
 * frame answers. Every other frame keeps its name.
 */
public final class Frames1192 {
    private static final String GUI_GRAPHICS = "net.minecraft.client.gui.GuiGraphics";
    private static final String GUI_COMPONENT = LegacyGuiComponent.class.getName();

    private Frames1192() {}

    static String legacyName(String className) {
        return GUI_GRAPHICS.equals(className) ? GUI_COMPONENT : className;
    }

    /** {@code StackWalker.StackFrame.getClassName()}. */
    public static String className(StackWalker.StackFrame frame) {
        return legacyName(frame.getClassName());
    }

    /** {@code StackTraceElement.getClassName()}. */
    public static String className(StackTraceElement frame) {
        return legacyName(frame.getClassName());
    }

    // ---- method names: 1.19.2's runtime frames of Minecraft classes carried SRG names (Gui:m_93009_), which mods compare against ----

    static final String SRG_TABLE = "legacyconnector/mappings/1.19.2/srg-mojang.tsv";
    private static volatile java.util.Map<String, java.util.List<String>> srgByName;
    private static final java.util.Map<String, java.util.Set<String>> REFS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * {@code StackTraceElement.getMethodName()} in 1.19.2 code; {@code refs} are the SRG ids the mod's own jar names in its constants (the loader puts
     * them in at the call: {@code id} or {@code SimpleClass:id}).
     */
    public static String methodName(StackTraceElement frame, String refs) {
        return srgName(frame.getClassName(), frame.getMethodName(), refs);
    }

    /** {@code StackWalker.StackFrame.getMethodName()} in 1.19.2 code (see {@link #methodName(StackTraceElement, String)}). */
    public static String methodName(StackWalker.StackFrame frame, String refs) {
        return srgName(frame.getClassName(), frame.getMethodName(), refs);
    }

    /**
     * The SRG id 1.19.2 showed for a Minecraft method: the one id of that name in the 1.19.2 table; when several methods shared the name, the id the
     * mod names together with the frame's class ({@code Gui:m_93009_}), else the one of them the mod names at all. Anything else keeps its name:
     * a frame of a mod class, a method 1.19.2 did not have (or one 1.21.1 renamed or split), a name the mod's own constants cannot settle.
     */
    static String srgName(String className, String name, String refs) {
        if (className == null || name == null || !(className.startsWith("net.minecraft.") || className.startsWith("com.mojang."))) return name;
        java.util.List<String> ids = srgByName().get(name);
        if (ids == null || ids.isEmpty()) return name;
        if (ids.size() == 1) return ids.get(0);
        java.util.Set<String> named = refs == null || refs.isEmpty() ? java.util.Set.of() : REFS.computeIfAbsent(refs, Frames1192::parseRefs);
        String simple = className.substring(className.lastIndexOf('.') + 1);
        String outer = simple.indexOf('$') > 0 ? simple.substring(0, simple.indexOf('$')) : simple;
        String withClass = null, any = null;
        int withClassCount = 0, anyCount = 0;
        for (String id : ids) {
            if (named.contains(simple + ":" + id) || named.contains(outer + ":" + id)) {
                withClass = id;
                withClassCount++;
            }
            if (named.contains(id)) {
                any = id;
                anyCount++;
            }
        }
        if (withClassCount == 1) return withClass;
        if (anyCount == 1) return any;
        return name;
    }

    private static java.util.Set<String> parseRefs(String refs) {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String r : refs.split(" ")) {
            if (r.isEmpty()) continue;
            out.add(r);
            int colon = r.indexOf(':');
            if (colon > 0) out.add(r.substring(colon + 1));
        }
        return out;
    }

    private static java.util.Map<String, java.util.List<String>> srgByName() {
        java.util.Map<String, java.util.List<String>> m = srgByName;
        if (m != null) return m;
        synchronized (Frames1192.class) {
            if (srgByName != null) return srgByName;
            java.util.Map<String, java.util.List<String>> out = new java.util.HashMap<>();
            // the table ships with the loader (the FML service), which the game layer sees through its parent loaders
            for (ClassLoader loader : new ClassLoader[] {Frames1192.class.getClassLoader(), Thread.currentThread().getContextClassLoader(), ClassLoader.getSystemClassLoader()}) {
                if (loader == null) continue;
                try (java.io.InputStream in = loader.getResourceAsStream(SRG_TABLE)) {
                    if (in == null) continue;
                    readTable(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8), out);
                    break;
                } catch (java.io.IOException | RuntimeException e) {
                    // try the next loader
                }
            }
            srgByName = out;
            return out;
        }
    }

    static void readTable(java.io.Reader reader, java.util.Map<String, java.util.List<String>> out) throws java.io.IOException {
        java.io.BufferedReader r = new java.io.BufferedReader(reader);
        String line;
        while ((line = r.readLine()) != null) {
            if (!line.startsWith("m_")) continue;
            int tab = line.indexOf('\t');
            if (tab > 0) out.computeIfAbsent(line.substring(tab + 1).trim(), k -> new java.util.ArrayList<>(1)).add(line.substring(0, tab));
        }
    }

    /** Tests: a table read from {@code reader} instead of the shipped one. */
    static void useTable(java.io.Reader reader) throws java.io.IOException {
        java.util.Map<String, java.util.List<String>> out = new java.util.HashMap<>();
        readTable(reader, out);
        srgByName = out;
    }
}
