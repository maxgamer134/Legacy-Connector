package org.kylepitcock.legacyconnector.loader.transform.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.transform.compat.ports.PortFix;
import org.kylepitcock.legacyconnector.loader.transform.compat.ports.Registry;
import org.objectweb.asm.tree.ClassNode;

/**
 * MOD-SPECIFIC FIXES, kept isolated so they are easy to remove: bugs of individual 1.7.10 mods (wrong NBT keys, inverted checks, dupes,
 * crashes on missing data, shared static state), found while those mods were rewritten for NeoForge 1.21.1 by hand. Each fix is a small
 * bytecode edit of one method of the mod's own class, matched by the exact instruction shape it changes: a jar of another version whose
 * code differs is left alone (the fix reports nothing). The fixes themselves live in {@code ports/*Fixes}, one class per mod; the runtime
 * helpers some of them call live in {@code org.kylepitcock.legacyconnector.compat.mods.ports}.
 *
 * <p>Runs after the jar was remapped: Minecraft classes are the shim's ({@code legacyconnector/v1_7_10/net/minecraft/...}) with MCP names.
 */
public final class PortFixes {
    private static final Map<String, List<PortFix>> BY_CLASS = new HashMap<>();

    static {
        for (PortFix fix : Registry.all()) BY_CLASS.computeIfAbsent(fix.owner(), k -> new ArrayList<>()).add(fix);
    }

    private PortFixes() {}

    /** Applies the fixes of {@code node}'s class; returns the notes of the ones that changed it. */
    public static List<String> apply(ClassNode node, LegacyVersion version) {
        if (version.family() != LegacyVersion.V1_7_10) return List.of();
        List<PortFix> fixes = BY_CLASS.get(node.name);
        if (fixes == null) return List.of();
        List<String> notes = new ArrayList<>();
        for (PortFix fix : fixes) {
            try {
                if (fix.apply(node, version)) notes.add(fix.note());
            } catch (RuntimeException e) {
                notes.add("A fix of " + node.name + " was skipped (" + e + ")");
            }
        }
        return notes;
    }

    /** Every owner class a fix targets (tests). */
    public static java.util.Set<String> owners() {
        return BY_CLASS.keySet();
    }
}
