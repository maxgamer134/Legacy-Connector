package org.kylebeep.legacyconnector.loader.transform.compat;

import java.util.HashMap;
import java.util.Map;

/**
 * PACK COMPAT (Embeddium 1.0 for NeoForge 1.21.1, mod id "embeddium"): the classes of Sodium 0.5 that 1.20.1 mods mix into and call. The rows of
 * {@code lib-classes.tsv} lead to Sodium 0.8. Embeddium is a branch of 0.5 that kept these classes and their members in a package of its own, some in its
 * API, so beside it the same old names lead there. The member rows of Sodium 0.8 are keyed by its class names and so do not touch Embeddium's.
 */
public final class EmbeddiumNames1201 {
    private EmbeddiumNames1201() {}

    private static final String OLD = "me/jellysquid/mods/sodium/client/", SODIUM = "net/caffeinemc/mods/sodium/client/", OWN = "org/embeddedt/embeddium/impl/",
            API = "org/embeddedt/embeddium/api/";

    /** Old classes that are not in {@link #OWN} under the same name. Those without a row of their own (Sodium 0.8 has no such class) are {@link #more}. */
    private static final Map<String, String> MOVED = moved();

    private static Map<String, String> moved() {
        Map<String, String> m = new HashMap<>(Map.of(
                "render/SodiumWorldRenderer", OWN + "render/EmbeddiumWorldRenderer",
                "render/chunk/compile/pipeline/BlockRenderContext", API + "render/chunk/BlockRenderContext",
                "util/Dim2i", API + "math/Dim2i",
                "util/Point2i", API + "math/Point2i",
                "SodiumClientMod", OWN + "Embeddium"));
        // the settings screen: 0.5's classes, which mods build option pages of their own with
        m.put("gui/SodiumGameOptions", OWN + "gui/EmbeddiumOptions");
        for (String part : new String[] {"AdvancedSettings", "GraphicsQuality", "NotificationSettings", "PerformanceSettings", "QualitySettings"}) {
            m.put("gui/SodiumGameOptions$" + part, OWN + "gui/EmbeddiumOptions$" + part);
        }
        m.put("gui/SodiumGameOptionPages", OWN + "gui/EmbeddiumGameOptionPages");
        m.put("gui/SodiumOptionsGUI", OWN + "gui/EmbeddiumVideoOptionsScreen");
        m.put("gui/options/storage/SodiumOptionsStorage", OWN + "gui/options/storage/EmbeddiumOptionsStorage");
        m.put("gui/options/storage/OptionStorage", API + "options/structure/OptionStorage");
        m.put("gui/options/storage/MinecraftOptionsStorage", API + "options/storage/MinecraftOptionsStorage");
        m.put("gui/options/binding/OptionBinding", API + "options/structure/OptionBinding");
        for (String name : new String[] {"GenericBinding", "compat/VanillaBooleanOptionBinding"}) m.put("gui/options/binding/" + name, API + "options/binding/" + name);
        for (String name : new String[] {"Option", "OptionFlag", "OptionGroup", "OptionGroup$Builder", "OptionImpact", "OptionImpl", "OptionImpl$Builder", "OptionPage"}) {
            m.put("gui/options/" + name, API + "options/structure/" + name);
        }
        for (String name : new String[] {"Control", "ControlElement", "ControlValueFormatter", "CyclingControl", "CyclingControl$CyclingControlElement",
                "SliderControl", "SliderControl$Button", "TickBoxControl", "TickBoxControl$TickBoxControlElement"}) {
            m.put("gui/options/control/" + name, API + "options/control/" + name);
        }
        for (String name : new String[] {"gui/options/TextProvider", "gui/console/Console", "gui/console/ConsoleHooks", "gui/console/ConsoleRenderer",
                "gui/console/ConsoleSink", "gui/console/message/Message", "gui/console/message/MessageLevel", "gui/screen/ConfigCorruptedScreen",
                "gui/widgets/AbstractWidget", "gui/widgets/FlatButtonWidget", "gui/widgets/FlatButtonWidget$Style"}) {
            m.put(name, OWN + name);
        }
        return Map.copyOf(m);
    }

    /** Beside Embeddium: rows for the old classes that Sodium 0.8 no longer has, and {@code lib-classes.tsv} therefore lacks. */
    public static void more(Map<String, String> classes) {
        for (var e : MOVED.entrySet()) classes.putIfAbsent(OLD + e.getKey(), e.getValue());
    }

    /** Where a row of the class table leads beside Embeddium: {@code to} itself for a class that is not Sodium's. */
    public static String target(String from, String to) {
        if (!from.startsWith(OLD)) return to;
        String name = from.substring(OLD.length());
        // the old collector is a stand-in over Sodium 0.8's; other stand-ins (an older Sodium's world renderer) find Embeddium themselves
        if (!to.startsWith(SODIUM) && !name.equals("render/chunk/lists/VisibleChunkCollector")) return to;
        String moved = MOVED.get(name);
        return moved != null ? moved : OWN + name;
    }
}
