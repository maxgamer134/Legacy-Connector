package org.kylebeep.legacyconnector.loader.transform;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.TreeSet;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.audit.TranslationAudit;
import org.kylebeep.legacyconnector.loader.synth.SynthJarBuilder;

/**
 * The members of a jar that link but that the layer has not finished, under the keys the running game counts their calls by, for
 * {@code logs/legacyconnector-audit.json}: {@code {"counted": [...], "notCounted": [...]}}. With both, the report can say of each member whether it
 * was called at all.
 *
 * <ul>
 *   <li>A jar of a version with a shim: the methods of {@link LinkReport#stubbedMembers}, as {@code Synth.stub} gets them. Its constructors and
 *       fields are not counted at run time.</li>
 *   <li>A 1.20.1 jar: the soft links, as {@code SoftLink1201Runtime} notes them; those that hand back their object ("ignored") are not counted.</li>
 * </ul>
 */
public final class UnfinishedMembers {
    private static final String ITEM = "    - ";
    private static final String FROM = "   <- ";

    private UnfinishedMembers() {}

    /** Adds the object as {@code unfinished}; a jar whose reports cannot be read goes without it. */
    public static void addTo(JsonObject jar, LegacyVersion version, String linkText, JsonObject audit) {
        try {
            jar.add("unfinished", of(version, linkText, audit));
        } catch (RuntimeException e) {
            jar.remove("unfinished");
        }
    }

    /** From the text {@link LinkReport#render} made (cached beside the translated jar; may be null) and the jar's audit. */
    public static JsonObject of(LegacyVersion version, String linkText, JsonObject audit) {
        TreeSet<String> counted = new TreeSet<>(), notCounted = new TreeSet<>();
        if (version == LegacyVersion.V1_20_1) softLinks(audit, counted, notCounted);
        else if (linkText != null) synthesized(version, linkText, counted, notCounted);
        JsonObject o = new JsonObject();
        o.add("counted", array(counted));
        o.add("notCounted", array(notCounted));
        return o;
    }

    private static void synthesized(LegacyVersion version, String text, TreeSet<String> counted, TreeSet<String> notCounted) {
        boolean inside = false;
        for (String line : text.split("\n")) {
            if (!line.startsWith(ITEM)) {
                inside = line.startsWith("  " + LinkReport.SYNTHESIZED);
                continue;
            }
            int end = line.indexOf(FROM);
            if (!inside || end < 0) continue;
            String member = line.substring(ITEM.length(), end);
            String key = key(version, member);
            (member.contains("<init>") || member.indexOf('(') < 0 ? notCounted : counted).add(key);
        }
    }

    /** The report's {@code legacyconnector_synth.v1_7_10.net.minecraft.A.b(Lnet.minecraft.C;)V} as {@code net.minecraft.A.b(Lnet/minecraft/C;)V}. */
    static String key(LegacyVersion version, String member) {
        int types = member.indexOf('(');
        if (types < 0) types = member.indexOf(':');
        if (types < 0) types = member.length();
        String name = member.substring(0, types);
        int dot = name.lastIndexOf('.');
        String owner = dot < 0 ? "" : SynthJarBuilder.legacyName(version, name.substring(0, dot).replace('.', '/')) + ".";
        return owner + name.substring(dot + 1) + member.substring(types).replace('.', '/');
    }

    private static void softLinks(JsonObject audit, TreeSet<String> counted, TreeSet<String> notCounted) {
        JsonElement kinds = audit == null ? null : audit.get("kinds");
        if (kinds == null || !kinds.isJsonObject()) return;
        for (String kind : new String[] {TranslationAudit.SOFT_LINK, TranslationAudit.SOFT_HOT}) {
            JsonElement found = kinds.getAsJsonObject().get(kind);
            if (found == null || !found.isJsonArray()) continue;
            for (JsonElement e : found.getAsJsonArray()) {
                String member = e.getAsJsonObject().get("member").getAsString();   // "symbol  [treatment]"
                int end = member.lastIndexOf("  [");
                if (end < 0) continue;
                (member.startsWith("ignored", end + 3) ? notCounted : counted).add(member.substring(0, end).replace('/', '.'));
            }
        }
        notCounted.removeAll(counted);
    }

    private static JsonArray array(TreeSet<String> members) {
        JsonArray a = new JsonArray();
        members.forEach(a::add);
        return a;
    }
}
