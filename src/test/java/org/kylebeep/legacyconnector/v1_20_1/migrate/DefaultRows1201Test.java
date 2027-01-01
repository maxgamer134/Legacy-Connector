package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/**
 * Every helper of an {@code mc-defaults.tsv} row exists in the form the loader calls: the receiver as Object, types of the game and the JDK as they are and a
 * library's types as Object. A helper written with the library's type failed only when the game asked the mod's item (Curios' equip sound, its looting).
 */
class DefaultRows1201Test {
    private static final String MIGRATE = "org/kylebeep/legacyconnector/v1_20_1/migrate/";

    private static String passed(Type t) {
        if (t.getSort() == Type.ARRAY) return "Ljava/lang/Object;";
        if (t.getSort() != Type.OBJECT) return t.getDescriptor();
        String n = t.getInternalName();
        boolean known = n.startsWith("net/minecraft/") || n.startsWith("com/mojang/") || n.startsWith("java/") || n.startsWith("net/neoforged/");
        return known ? t.getDescriptor() : "Ljava/lang/Object;";
    }

    private static String called(String desc) {
        StringBuilder out = new StringBuilder("(Ljava/lang/Object;");
        for (Type a : Type.getArgumentTypes(desc)) out.append(passed(a));
        return out.append(')').append(passed(Type.getReturnType(desc))).toString();
    }

    private static boolean has(String helper, String desc) throws Exception {
        int dot = helper.lastIndexOf('.');
        String owner = helper.substring(0, dot);
        if (owner.indexOf('/') < 0) owner = MIGRATE + owner;
        try (var in = DefaultRows1201Test.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            if (in == null) return false;
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
            return node.methods.stream().anyMatch(m -> (m.access & Opcodes.ACC_STATIC) != 0 && (m.access & Opcodes.ACC_PUBLIC) != 0
                    && m.name.equals(helper.substring(dot + 1)) && m.desc.equals(desc));
        }
    }

    @Test
    void everyHelperHasTheFormTheLoaderCalls() throws Exception {
        List<String> broken = new ArrayList<>();
        int asked = 0;
        for (String stage : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.19.2", "1.20.1", "fabric-1.16.5")) {
            for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/" + stage + "/mc-defaults.tsv"), StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t");
                String desc = called(f[2]);
                asked++;
                if (!has(f[3], desc)) broken.add(stage + " " + f[3] + desc);
                if (f.length > 6 && !f[6].equals("-") && !f[6].equals("none") && !has(f[6], desc)) broken.add(stage + " super " + f[6] + desc);
            }
        }
        broken.forEach(b -> System.out.println("BROKEN " + b));
        assertTrue(asked > 100, "rows: " + asked);
        assertEquals(List.of(), broken);
    }
}
