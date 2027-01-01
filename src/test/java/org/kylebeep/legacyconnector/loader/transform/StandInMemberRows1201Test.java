package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/**
 * A member row says what a later version calls the member, but an old class whose place one of our own classes takes has the members we gave it. A row whose
 * new name that class lacks ends in NoSuchFieldError or NoSuchMethodError in the mod.
 */
class StandInMemberRows1201Test {
    private static final Pattern CLASS = Pattern.compile("L([^;]+);");
    private static final String BOX = ":Lnet/minecraft/world/level/levelgen/structure/BoundingBox;";
    private static final String START = "net/minecraft/world/level/levelgen/structure/StructureStart";
    /**
     * Rows for members the class got after the versions whose class ours stands for, so no jar of those versions names them: Forge's getter of 1.19.3 (up to
     * 1.19.2 it is getBackgroundImage, which our tab has) and 1.17's constant of the largest download (1.16 has the bare number in its method).
     */
    private static final Set<String> YOUNGER = Set.of("net/minecraft/world/item/CreativeModeTab.getBackgroundLocation",
            "net/minecraft/client/resources/ClientPackSource.MAX_WEB_FILESIZE");
    private final Map<String, ClassNode> read = new HashMap<>();

    @Test
    void everyMemberARowNamesOnAClassOfOursIsThere() throws IOException {
        TreeSet<String> lacking = new TreeSet<>();
        int looked = 0;
        for (ForwardStage stage : ForwardStage.ALL) {
            Mc1201Tables t = Mc1201Tables.forSource(stage.source());
            Set<String> answered = answered(t);
            for (var row : t.members.entrySet()) {
                String key = row.getKey();
                int dot = key.indexOf('.');
                String owner = t.classes.getOrDefault(key.substring(0, dot), key.substring(0, dot));
                if (!owner.startsWith("org/kylebeep/") && !owner.startsWith("legacyconnector/")) continue;
                int end = dot + 1;
                while (end < key.length() && "(:*".indexOf(key.charAt(end)) < 0) end++;
                String desc = CLASS.matcher(key.substring(end)).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(
                        "L" + t.classes.getOrDefault(m.group(1), m.group(1)) + ";"));
                if (YOUNGER.contains(key.substring(0, end))) continue;
                looked++;
                String member = owner + "." + row.getValue() + desc;
                if (!answered.contains(member) && !has(owner, row.getValue(), desc)) lacking.add(stage.source() + ": " + key + " -> " + member);
            }
        }
        assertTrue(looked > 0, "no row names a class of ours: the test looks at nothing");
        assertTrue(lacking.isEmpty(), "rows of mc-members.tsv that name a member our class lacks (keep the old name with a hand row, or add it):\n"
                + String.join("\n", lacking));
    }

    /** One field serves the box up to 1.16 and 1.17's cache of it. */
    @Test
    void theBoxOfAStructureStartKeepsItsName() {
        for (String version : List.of("1.14.4", "1.15.2", "1.16.1", "1.16.5")) {
            assertEquals("boundingBox", Mc1201Tables.forSource(version).renamedMember(START, "boundingBox", BOX), version);
        }
        assertEquals("boundingBox", Mc1201Tables.forSource("1.17.1").renamedMember(START, "cachedBoundingBox", BOX));
    }

    /** A mod's accessor of a tab's background finds our tab's field. */
    @Test
    void theBackgroundOfATabKeepsItsName() {
        String picture = ":Lnet/minecraft/resources/ResourceLocation;";
        for (String version : List.of("1.16.5", "1.18.2", "1.19.2")) {
            assertEquals("backgroundLocation",
                    Mc1201Tables.forSource(version).renamedMember("net/minecraft/world/item/CreativeModeTab", "backgroundLocation", picture), version);
        }
        assertEquals("backgroundTexture",
                Mc1201Tables.forSource("1.20.1").renamedMember("net/minecraft/world/item/CreativeModeTab", "backgroundLocation", picture));
    }

    /** What a rule of the chain takes before the class is asked. */
    private static Set<String> answered(Mc1201Tables t) {
        Set<String> out = new HashSet<>();
        for (String call : t.calls.keySet()) out.add(call.replaceFirst("@[a-z]+$", ""));
        out.addAll(t.fields.keySet());
        for (Mc1201Tables.Bridge b : t.bridges) out.add(b.owner() + "." + b.oldName() + b.oldDesc());
        return out;
    }

    /** {@code desc}: a method's, a field's behind a colon; a star for any. */
    private boolean has(String owner, String name, String desc) throws IOException {
        ClassNode node = node(owner);
        if (node == null) return false;
        boolean any = desc.endsWith("*");
        if (desc.startsWith(":")) {
            for (var f : node.fields) if (f.name.equals(name) && (any || desc.equals(":" + f.desc))) return true;
        } else {
            for (var m : node.methods) if (m.name.equals(name) && (any || desc.equals(m.desc))) return true;
        }
        if (node.superName != null && has(node.superName, name, desc)) return true;
        for (String i : node.interfaces) if (has(i, name, desc)) return true;
        return false;
    }

    private ClassNode node(String name) throws IOException {
        if (read.containsKey(name)) return read.get(name);
        ClassNode node = null;
        try (var in = getClass().getClassLoader().getResourceAsStream(name + ".class")) {
            if (in != null) new ClassReader(in).accept(node = new ClassNode(), ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
        }
        read.put(name, node);
        return node;
    }
}
