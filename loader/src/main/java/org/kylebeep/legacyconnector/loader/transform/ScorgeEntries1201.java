package org.kylebeep.legacyconnector.loader.transform;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.loader.ModsToml;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Mods written for Scorge, the Scala language loader of Forge 1.15/1.16 ({@code modLoader="scorge"}). Scorge named each mod's main class in mods.toml
 * ({@code entryClass} of the {@code [[mods]]} table), built it with its no-argument constructor and handed it the mod bus through
 * {@code ScorgeModLoadingContext.get().getModEventBus()}. NeoForge 1.21.1 has no Scorge, and Scorge's own jar (a Forge language provider) cannot run
 * on it, so the jar is hosted by NeoForge's Java loader: mods.toml says {@code javafml} ({@link #javaFml}) and each entry class gets the {@code @Mod}
 * annotation with its mod id ({@link #apply}), after which it is a main class like any other (the context comes from the layer's FMLJavaModLoadingContext,
 * forward/1.16.5/forge-classes.tsv). The Scala library is the pack's Scala language provider (Scalable Cats Force for NeoForge 1.21.1, Forge1201Holdbacks).
 */
final class ScorgeEntries1201 {
    static final String LANGUAGE = "scorge";
    private static final String MOD = "Lnet/neoforged/fml/common/Mod;";
    private static final Pattern MOD_LOADER = Pattern.compile("(?m)^(\\s*modLoader\\s*=\\s*)[\"']scorge[\"']");
    private ScorgeEntries1201() {}

    static boolean isScorge(String toml) {
        return toml != null && LANGUAGE.equals(ModsToml.value(toml, "modLoader"));
    }

    /** The mods.toml with {@code modLoader="javafml"} in place of Scorge's loader; any other text unchanged. */
    static String javaFml(String toml) {
        return MOD_LOADER.matcher(toml).replaceFirst("$1\"javafml\"");
    }

    /** entry class (internal name) -> mod id, from the {@code [[mods]]} tables of a Scorge mods.toml. */
    static Map<String, String> entries(String toml) {
        Map<String, String> out = new LinkedHashMap<>();
        for (ModsToml.Table t : ModsToml.parse(toml)) {
            String id = t.values().get("modId"), entry = t.values().get("entryClass");
            if (t.name().equals("mods") && id != null && entry != null && !entry.isBlank()) out.put(entry.strip().replace('.', '/'), id.strip());
        }
        return out;
    }

    /**
     * Gives each Scorge entry class of the jar NeoForge's {@code @Mod(modId)} (unless it already has one) and a public no-argument constructor, as
     * Scorge's reflective construction allowed a non-public one.
     *
     * @return the number of entry classes annotated
     */
    static int apply(List<ClassNode> nodes, String toml) {
        if (!isScorge(toml)) return 0;
        Map<String, String> entries = entries(toml);
        int changed = 0;
        for (ClassNode n : nodes) {
            String id = entries.get(n.name);
            if (id == null) continue;
            boolean annotated = n.visibleAnnotations != null && n.visibleAnnotations.stream().anyMatch(a -> a.desc.equals(MOD));
            if (!annotated) {
                AnnotationNode mod = new AnnotationNode(MOD);
                mod.visit("value", id);
                if (n.visibleAnnotations == null) n.visibleAnnotations = new java.util.ArrayList<>();
                n.visibleAnnotations.add(mod);
            }
            for (MethodNode m : n.methods) {
                if (m.name.equals("<init>") && m.desc.equals("()V")) m.access = (m.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
            }
            n.access = (n.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
            changed++;
        }
        return changed;
    }
}
