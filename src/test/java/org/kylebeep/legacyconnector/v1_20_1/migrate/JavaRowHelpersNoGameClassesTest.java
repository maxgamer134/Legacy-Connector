package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.ForwardStage;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A row of the forward tables that rewrites a call of a JDK method every class makes ({@code toString}, {@code valueOf}, {@code hashCode},
 * {@code equals}, string concatenation) applies to all legacy code, mixin config plugins included, which run before the mixin configs are prepared.
 * A game class loaded there makes every mixin targeting it fail "loaded too early": the whole ATM7 1.18.2 pack stopped with
 * {@code SignalGetterHookMixin} when those rows pointed at {@code RoundCompat}, whose static state holds game classes.
 *
 * <p>So every layer class such a row (or the string concatenation bootstrap) reaches must name no game class in its constant pool (which covers
 * its static init and what the verifier resolves when it links the class), and so must every layer class its static init reaches.
 *
 * <p>The same holds for rows on mod metadata ({@code net/neoforged/neoforgespi/}): mods read it from their mixin config plugins. Armourer's
 * Workshop 1.16.5 asks its own version there; when that row pointed at {@code MiscCompat}, whose static init loaded {@code TemptGoal}, Mixin
 * reported re-entrance, the item and block entity classes were loaded too early, and the game stopped with Iris's {@code MixinItem}.
 */
class JavaRowHelpersNoGameClassesTest {
    /** The JDK methods every class calls; rows on them run in any legacy class, at any time. */
    private static final Set<String> EVERYWHERE = Set.of("toString", "valueOf", "hashCode", "equals", "concat", "append", "format");

    @Test
    void helpersOfRowsOnMethodsEveryClassCallsNameNoGameClass() throws Exception {
        Set<String> roots = new TreeSet<>();
        for (ForwardStage stage : ForwardStage.ALL) {
            roots.addAll(helpersOfEverywhereRows(stage));
            roots.addAll(helpersOfModMetadataRows(stage));
        }
        // the bootstrap that string concatenation sites of legacy code are pointed at (Mc1201Migration.concatOfItems)
        var concat = Class.forName("org.kylebeep.legacyconnector.loader.transform.Mc1201Migration").getDeclaredField("ITEM_CONCAT");
        concat.setAccessible(true);
        roots.add(((Handle) concat.get(null)).getOwner());
        assertFalse(roots.isEmpty());

        List<String> problems = new ArrayList<>();
        Set<String> checked = new LinkedHashSet<>();
        Deque<String> todo = new ArrayDeque<>(roots);
        while (!todo.isEmpty()) {
            String name = todo.poll();
            if (!checked.add(name)) continue;
            ClassNode node = read(name);
            for (String game : gameClassesOf(name)) problems.add(name + " names " + game);
            if (node.superName != null && isLayer(node.superName)) todo.add(node.superName);
            for (MethodNode m : node.methods) {
                if (!m.name.equals("<clinit>")) continue;
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    String owner = switch (in) {
                        case MethodInsnNode call -> call.owner;
                        case FieldInsnNode field -> field.owner;
                        case TypeInsnNode type -> type.desc;
                        case LdcInsnNode ldc when ldc.cst instanceof Type t && t.getSort() == Type.OBJECT -> t.getInternalName();
                        case InvokeDynamicInsnNode indy -> indy.bsm.getOwner();
                        default -> null;
                    };
                    if (owner != null && isLayer(owner)) todo.add(owner);
                }
            }
        }
        assertEquals(List.of(), problems, "classes checked: " + checked);
    }

    @Test
    void theCheckFlagsTheHelperTheRowsUsedToNameAndSeesTheRowsAndTheBootstrap() throws Exception {
        // RoundCompat, where these rows pointed when the pack stopped, is what the check must catch
        assertFalse(gameClassesOf("org/kylebeep/legacyconnector/v1_20_1/migrate/RoundCompat").isEmpty());
        assertEquals(Set.of("org/kylebeep/legacyconnector/v1_20_1/migrate/ObjectNames1201"), helpersOfEverywhereRows(ForwardStage.D_1201));
    }

    @Test
    void theModMetadataRowsAreSeen() throws Exception {
        assertEquals(true, helpersOfModMetadataRows(ForwardStage.D_1201).contains("org/kylebeep/legacyconnector/v1_20_1/migrate/ModInfo1201"));
        // MiscCompat, where the IModInfo.getVersion row pointed when the game stopped, is what the check must catch
        assertFalse(gameClassesOf("org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat").isEmpty());
        // and so is the class the rows of the second table pointed at when it stopped the same way again (2026-12-21)
        assertEquals(true, helpersOfModMetadataRows(ForwardStage.D_1201).contains("legacyconnector/v1_20_1/Early1201"));
        assertFalse(gameClassesOf("legacyconnector/v1_20_1/ForgeApiTail1201").isEmpty());
        // and the class the row on a version's text pointed at (2026-12-25)
        assertFalse(gameClassesOf("legacyconnector/v1_20_1/ForgeApi1201").isEmpty());
    }

    /** The helpers of rows on mod metadata types, which mods read from mixin config plugins (before Mixin has prepared its configs). */
    private static Set<String> helpersOfModMetadataRows(ForwardStage stage) throws Exception {
        Set<String> out = new TreeSet<>();
        try (InputStream in = ForwardStage.class.getResourceAsStream("/legacyconnector/forward/" + stage.dir() + "/mc-calls.tsv")) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t");
                if (f.length < 5 || !f[0].startsWith("net/neoforged/neoforgespi/") || f[3].startsWith("=")) continue;
                out.add(f[3].contains("/") ? f[3] : stage.helperPackage() + f[3]);
            }
        }
        // the second table of call rows (it wins over the first): on mod metadata, the mod list, FML's loading classes and the text of a mod's version, which plugins ask as well
        try (InputStream in = ForwardStage.class.getResourceAsStream("/legacyconnector/forward/" + stage.dir() + "/forge-call-rewrites.tsv")) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                String[] f = line.split("\t");
                if (line.startsWith("#") || f.length < 2 || !(f[0].startsWith("net/neoforged/neoforgespi/") || f[0].startsWith("net/neoforged/fml/ModList.")
                        || f[0].startsWith("net/neoforged/fml/loading/") || f[0].contains("/MavenVersionStringHelper."))) continue;
                String helper = f[1].substring(0, Math.max(0, f[1].lastIndexOf('.')));
                out.add(helper.contains("/") ? helper : "legacyconnector/v1_20_1/" + switch (helper) {
                    case "Early" -> "Early1201";
                    case "Tail" -> "ForgeApiTail1201";
                    case "TailClient" -> "ForgeApiTailClient1201";
                    default -> "ForgeApi1201";
                });
            }
        }
        return out;
    }

    private static Set<String> helpersOfEverywhereRows(ForwardStage stage) throws Exception {
        Set<String> out = new TreeSet<>();
        try (InputStream in = ForwardStage.class.getResourceAsStream("/legacyconnector/forward/" + stage.dir() + "/mc-calls.tsv")) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t");
                if (f.length < 5 || !f[0].startsWith("java/") || !EVERYWHERE.contains(f[1]) || f[3].startsWith("=")) continue;
                out.add(f[3].contains("/") ? f[3] : stage.helperPackage() + f[3]);
            }
        }
        return out;
    }

    private static boolean isLayer(String internalName) {
        return internalName.startsWith("org/kylebeep/") || internalName.startsWith("legacyconnector/");
    }

    private static ClassNode read(String internalName) throws Exception {
        ClassNode node = new ClassNode();
        new ClassReader(bytes(internalName)).accept(node, 0);
        return node;
    }

    private static byte[] bytes(String internalName) throws Exception {
        try (InputStream in = JavaRowHelpersNoGameClassesTest.class.getClassLoader().getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, "no class " + internalName + " (a table row names a helper that does not exist)");
            return in.readAllBytes();
        }
    }

    /** The Minecraft and NeoForge classes a class's constant pool names (class entries and descriptors). */
    private static Set<String> gameClassesOf(String internalName) throws Exception {
        byte[] bytes = bytes(internalName);
        ClassReader r = new ClassReader(bytes);
        char[] buf = new char[r.getMaxStringLength()];
        Set<String> game = new TreeSet<>();
        for (int i = 1; i < r.getItemCount(); i++) {
            int at = r.getItem(i);
            if (at == 0) continue;
            int tag = bytes[at - 1];
            if (tag != 7 && tag != 16) continue; // CONSTANT_Class, CONSTANT_MethodType
            String text = r.readUTF8(at, buf);
            for (String part : text.split("[;()\\[]")) {
                String n = part.startsWith("L") && !part.contains("/") ? part : part.startsWith("L") ? part.substring(1) : part;
                if (n.startsWith("net/minecraft/") || n.startsWith("net/neoforged/neoforge/")) game.add(n);
            }
        }
        return game;
    }
}
