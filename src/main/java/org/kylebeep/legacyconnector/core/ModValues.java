package org.kylebeep.legacyconnector.core;

import com.google.common.collect.ImmutableMap;
import java.util.List;
import java.util.Map;

/** What a mod wrote into its {@code @Mod} annotation, as FML's container kept it: only the values that are there, not the annotation's defaults. */
public final class ModValues {
    private ModValues() {}

    /** The values written on the mod's main class; empty for a mod without a scanned file. */
    public static Map<String, Object> of(LegacyModRecord mod) {
        if (mod.container == null || mod.mainClassName == null) return Map.of();
        var scan = mod.container.getModInfo().getOwningFile().getFile().getScanResult();
        if (scan == null) return Map.of();
        for (var a : scan.getAnnotations()) {
            if (a.annotationType().getInternalName().endsWith("/fml/common/Mod") && a.clazz().getClassName().equals(mod.mainClassName)) return a.annotationData();
        }
        return Map.of();
    }

    /** {@code customProperties}, each a {@code k} and a {@code v}; {@code empty} when the mod wrote none. */
    public static Map<String, String> customProperties(Map<String, Object> values, Map<String, String> empty) {
        if (!(values.get("customProperties") instanceof List<?> list)) return empty;
        ImmutableMap.Builder<String, String> out = ImmutableMap.builder();
        for (Object property : list) {
            if (property instanceof Map<?, ?> p && p.get("k") instanceof String k && p.get("v") instanceof String v) out.put(k, v);
        }
        return out.buildKeepingLast();
    }

    /** {@code certificateFingerprint}: null when the mod wrote none, which FML told apart from an empty one. */
    public static String fingerprint(Map<String, Object> values, String annotation) {
        return annotation.isEmpty() && !values.containsKey("certificateFingerprint") ? null : annotation;
    }

    /** The name of FML's {@code Disableable} for the mod: whether it may be switched off, which a mod others require only is together with them. */
    public static String disableable(Map<String, Object> values, boolean required) {
        return required ? "DEPENDENCIES" : Boolean.TRUE.equals(values.get("canBeDeactivated")) ? "YES" : "RESTART";
    }

    /** Whether another mod of the same version requires this one. */
    public static boolean required(LegacyModRecord mod) {
        for (LegacyModRecord other : LegacyMods.ordered()) {
            if (other != mod && LegacyMods.family(other.version).equals(LegacyMods.family(mod.version)) && requires(other.dependencies(), mod.legacyId)) return true;
        }
        return false;
    }

    /** Whether FML's dependency string has a requirement of the mod for this side. */
    static boolean requires(String dependencies, String id) {
        for (String part : dependencies.split(";")) {
            int colon = part.indexOf(':');
            if (colon < 0 || !LegacyMods.says(part.substring(0, colon), "required") || LegacyMods.otherSide(part.substring(0, colon))) continue;
            String target = part.substring(colon + 1);
            int at = target.indexOf('@');
            if ((at < 0 ? target : target.substring(0, at)).trim().equals(id)) return true;
        }
        return false;
    }
}
