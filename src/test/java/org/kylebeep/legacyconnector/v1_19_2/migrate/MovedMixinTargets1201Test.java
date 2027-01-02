package org.kylebeep.legacyconnector.v1_19_2.migrate;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SimpleVerifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every C row of mixin-targets.tsv (a mixin method moved to another class) against the 1.21.1 bytecode: the new method exists once and stores the row's
 * local type exactly once, so a retargeted {@code @ModifyVariable} of that type cannot hook another local. A method the game's class lacks may be one
 * a mixin of the layer adds ({@code E} row with the flag {@code layer}): it is checked in that mixin.
 */
class MovedMixinTargets1201Test {
    @Test
    void eachMovedMethodStoresItsLocalTypeOnce() throws Exception {
        List<String[]> rows = new ArrayList<>();
        java.util.Map<String, String> reshaped = new java.util.HashMap<>();
        java.util.Set<String> layerAdded = new java.util.HashSet<>();
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"))) {
            if (l.startsWith("C\t")) rows.add(l.split("\t"));
            String[] f = l.split("\t");
            if (l.startsWith("E\t") && f.length > 4 && List.of(f).subList(4, f.length).contains("layer")) layerAdded.add(f[1] + "." + f[2] + f[3]);
            if (l.startsWith("M\t") && f.length > 4) reshaped.put(f[1] + "." + f[2] + f[3], f[4]);
        }
        assertFalse(rows.isEmpty());
        for (String[] row : rows) {
            // a row of one overload (name(desc)) names the method of that descriptor
            int paren = row[2].indexOf('(');
            String owner = row[3], type = row[4], named = row.length > 5 && !row[5].isBlank() ? row[5] : paren < 0 ? row[2] : row[2].substring(0, paren);
            // the new name may name one overload itself (createPackRepository(Path, DirectoryValidator))
            int namedParen = named.indexOf('(');
            String name = namedParen < 0 ? named : named.substring(0, namedParen);
            // the overload keeps its old descriptor on the new owner, where an M row of that owner gives the 1.21.1 one (NbtUtils.update -> DataFixTypes.update)
            String desc = namedParen > 0 ? named.substring(namedParen) : paren < 0 ? null : reshaped.getOrDefault(owner + "." + name + row[2].substring(paren), row[2].substring(paren));
            ClassNode node = new ClassNode();
            try (InputStream in = MovedMixinTargets1201Test.class.getClassLoader().getResourceAsStream(owner + ".class")) {
                assertNotNull(in, owner);
                new ClassReader(in).accept(node, 0);
            }
            // this=Class.method: a static (Object) -> old owner helper of the migrate package
            String receiver = row.length > 6 ? java.util.Arrays.stream(row[6].split(",")).filter(f -> f.startsWith("this=")).map(f -> f.substring(5)).findFirst().orElse(null) : null;
            if (receiver != null) {
                String helperOwner = "org/kylebeep/legacyconnector/v1_20_1/migrate/" + receiver.substring(0, receiver.lastIndexOf('.'));
                String helperName = receiver.substring(receiver.lastIndexOf('.') + 1);
                ClassNode helper = new ClassNode();
                try (InputStream in = MovedMixinTargets1201Test.class.getClassLoader().getResourceAsStream(helperOwner + ".class")) {
                    assertNotNull(in, helperOwner);
                    new ClassReader(in).accept(helper, ClassReader.SKIP_CODE);
                }
                assertTrue(helper.methods.stream().anyMatch(m -> m.name.equals(helperName) && (m.access & Opcodes.ACC_STATIC) != 0
                        && m.desc.equals("(Ljava/lang/Object;)L" + row[1] + ";")), receiver + " is a static (Object) -> " + row[1] + " helper");
            }
            List<MethodNode> methods = node.methods.stream().filter(m -> m.name.equals(name) && (desc == null || m.desc.equals(desc))).toList();
            if (methods.isEmpty()) methods = addedByTheLayer(owner, name, desc, row, layerAdded);
            // a constructor row: the injector keeps the old descriptor, and the class's M row picks the one constructor (no local to reach: "-")
            if (name.equals("<init>")) {
                assertFalse(methods.isEmpty(), owner + " constructors");
                assertEquals("-", type, owner + ".<init> rows store no local");
                continue;
            }
            // a method whose overloads all moved (IForgePlayer.canReach): a mod's overwrite brings its own descriptor, and there is no local to reach
            if (type.equals("-") && desc == null && row.length > 6 && List.of(row[6].split(",")).contains("overwrite")) {
                assertFalse(methods.isEmpty(), owner + "." + name);
                continue;
            }
            // a row of the name alone beside rows of its overloads (RecipeManager.fromJson): those rows name every method the new owner has of the name
            List<String> overloads = rows.stream().filter(r -> desc == null && r != row && r[1].equals(row[1]) && r[3].equals(owner) && r[2].startsWith(name + "(")
                    && (r.length <= 5 || r[5].equals(name))).map(r -> r[2].substring(name.length())).sorted().toList();
            if (overloads.size() > 1) assertEquals(overloads, methods.stream().map(x -> x.desc).sorted().toList(), owner + "." + name + " overloads");
            else assertEquals(1, methods.size(), owner + "." + name + (desc == null ? "" : desc) + " methods");
            for (MethodNode m : methods) {
            if (type.equals("=")) {
                // the body moved unchanged: every call or field access on the old class is on this and follows to the new owner (Mixin1201.moveAtOwners)
                for (AbstractInsnNode insn : m.instructions) {
                    String o = insn instanceof org.objectweb.asm.tree.MethodInsnNode c ? c.owner : insn instanceof org.objectweb.asm.tree.FieldInsnNode f ? f.owner : null;
                    assertFalse(row[1].equals(o), owner + "." + name + " still names " + row[1] + ": its @At owners would not all move");
                }
                continue;
            }
            // the layer's own method with the old locals in the old order: its test names them (DimensionMixins1165Test for the advancement reader)
            if (type.equals("locals")) {
                assertTrue(owner.startsWith("org/kylebeep/legacyconnector/"), owner + "." + name + " is not the layer's own method");
                continue;
            }
            if (type.equals("-")) continue;   // no local a @ModifyVariable may reach: such mixins are left out, not retargeted
            Frame<BasicValue>[] frames = new Analyzer<>(new SimpleVerifier()).analyze(owner, m);
            // several types (Type+Type): each stored once
            for (String one : type.split("\\+")) {
                int stores = 0;
                for (int i = 0; i < m.instructions.size(); i++) {
                    AbstractInsnNode insn = m.instructions.get(i);
                    if (!(insn instanceof VarInsnNode v) || v.getOpcode() != Opcodes.ASTORE || frames[i] == null) continue;
                    Type stored = frames[i].getStack(frames[i].getStackSize() - 1).getType();
                    if (stored != null && stored.getDescriptor().equals(one)) stores++;
                }
                assertEquals(1, stores, owner + "." + name + m.desc + " stores of " + one);
            }
            }
        }
    }

    /**
     * The method {@code name} that the layer's mixins add to {@code owner}. It has an E row (without one the translation takes it for absent and drops the
     * hook), its mixin's priority is below the default (Mixin refuses hooks of a mod's mixin in a method merged by one that is not lower), and it makes the
     * call the row's {@code at=} names exactly once.
     */
    private static List<MethodNode> addedByTheLayer(String owner, String name, String desc, String[] row, java.util.Set<String> layerAdded) throws Exception {
        List<MethodNode> out = new ArrayList<>();
        for (ClassNode mixin : layerMixins()) {
            org.objectweb.asm.tree.AnnotationNode at = mixinAnnotation(mixin);
            if (at == null || !(value(at, "value") instanceof List<?> targets) || !targets.contains(Type.getObjectType(owner))) continue;
            for (MethodNode m : mixin.methods) {
                if (!m.name.equals(name) || desc != null && !m.desc.equals(desc)) continue;
                String where = mixin.name + "." + m.name + m.desc;
                assertTrue(layerAdded.contains(owner + "." + m.name + m.desc), where + " has no E row with the flag layer");
                assertTrue(value(at, "priority") instanceof Integer p && p < 1000, where + ": the mixin's priority is not below the default");
                String call = row.length > 6 ? java.util.Arrays.stream(row[6].split(",")).filter(f -> f.startsWith("at=")).map(f -> f.substring(3)).findFirst().orElse(null) : null;
                if (call != null) {
                    int calls = 0;
                    for (AbstractInsnNode insn : m.instructions) {
                        if (insn instanceof org.objectweb.asm.tree.MethodInsnNode c && ("L" + c.owner + ";" + c.name + c.desc).contains(call)) calls++;
                    }
                    assertEquals(1, calls, where + " calls of " + call);
                }
                out.add(m);
            }
        }
        return out;
    }

    private static List<ClassNode> layerMixins() throws Exception {
        List<ClassNode> out = new ArrayList<>();
        ClassLoader loader = MovedMixinTargets1201Test.class.getClassLoader();
        com.google.gson.JsonObject config;
        try (InputStream in = loader.getResourceAsStream("legacyconnector.mixins.json")) {
            assertNotNull(in, "legacyconnector.mixins.json");
            config = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (String side : List.of("mixins", "client", "server")) {
            if (!config.has(side)) continue;
            for (com.google.gson.JsonElement e : config.getAsJsonArray(side)) {
                String file = (config.get("package").getAsString() + "." + e.getAsString()).replace('.', '/') + ".class";
                try (InputStream in = loader.getResourceAsStream(file)) {
                    assertNotNull(in, file);
                    ClassNode node = new ClassNode();
                    new ClassReader(in).accept(node, 0);
                    out.add(node);
                }
            }
        }
        return out;
    }

    private static org.objectweb.asm.tree.AnnotationNode mixinAnnotation(ClassNode node) {
        for (List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list != null) for (var a : list) if (a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) return a;
        }
        return null;
    }

    private static Object value(org.objectweb.asm.tree.AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }
}
