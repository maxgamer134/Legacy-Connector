package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A 1.7.10 class that implements a mod's API as an {@code @Optional.Interface}, where the pack runs that mod's 1.12.2 release only: the
 * interface stays, and its 1.12.2 method (a position and a facing) calls the class's own (three coordinates and a direction), also in class
 * files too old for {@code invokedynamic}.
 */
class CrossVersionOptionalInterfaceTest {
    private static final String API = "somemod/api/IConnectable";
    private static final String V7 = "legacyconnector/v1_7_10/", V12 = "legacyconnector/v1_12_2/";
    private static final String OWN = "(L" + V7 + "net/minecraft/world/World;IIIL" + V7 + "net/minecraftforge/common/util/ForgeDirection;)Z";
    private static final String HOSTED = "(L" + V12 + "net/minecraft/world/World;L" + V12 + "net/minecraft/util/math/BlockPos;L" + V12
            + "net/minecraft/util/EnumFacing;)Z";

    private static CrossVersionFit.Result fit() {
        ClassNode api = new ClassNode();
        api.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, API, null, "java/lang/Object", null);
        api.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "connects", HOSTED.replace(V12, ""), null, null));
        return new CrossVersionFit.Result(Set.of(), Map.of(API, LegacyVersion.V1_12_2), List.of(), Set.of(API), CrossVersionFit.Classes.of(Map.of(API, api)), Map.of());
    }

    private static ClassNode block(int classVersion) {
        ClassNode c = new ClassNode();
        c.visit(classVersion, Opcodes.ACC_PUBLIC, "addon/Relay", null, "java/lang/Object", new String[] {API});
        AnnotationNode optional = new AnnotationNode("L" + V7 + "cpw/mods/fml/common/Optional$Interface;");
        optional.values = List.of("iface", API.replace('/', '.'), "modid", "SomeMod");
        c.visibleAnnotations = List.of(optional);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "connects", OWN, null, null);
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 1;
        m.maxLocals = 6;
        c.methods.add(m);
        return c;
    }

    private static Hierarchy hierarchy() {
        Map<String, ClassInfo> classes = new HashMap<>();
        for (String name : new String[] {V7 + "net/minecraft/world/World", V12 + "net/minecraft/world/World"}) {
            ClassNode n = new ClassNode();
            n.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
            classes.put(name, ClassInfo.of(n));
        }
        return new Hierarchy(new ShimIndex(classes), CrossVersionOptionalInterfaceTest.class.getClassLoader(), Map.of(), LegacyVersion.V1_7_10);
    }

    private static int strip(ClassNode c, CrossVersionFit.Result fit) {
        Hierarchy h = hierarchy();
        h.bundledElsewhere(fit.owners().keySet());
        return OptionalStripper.apply(c, V7, Set.of("somemod"), h, new HashSet<>(), fit.owners()::containsKey);
    }

    @Test
    void theInterfaceOfTheHostedReleaseStays() {
        ClassNode kept = block(Opcodes.V1_6);
        assertEquals(0, strip(kept, fit()));
        assertEquals(List.of(API), kept.interfaces);
        ClassNode absent = block(Opcodes.V1_6);
        assertEquals(1, strip(absent, CrossVersionFit.Result.NONE), "no jar holds it");
        assertTrue(absent.interfaces.isEmpty());
        ClassNode modAbsent = block(Opcodes.V1_6);
        assertEquals(1, OptionalStripper.apply(modAbsent, V7, Set.of(), hierarchy(), null, fit().owners()::containsKey), "its mod is not there");
    }

    /** {@code striprefs}: with the interface goes every method whose signature names it; without the word they stay. */
    @Test
    void theMethodsThatNameARemovedInterfaceGoWithIt() {
        for (boolean refs : new boolean[] {true, false}) {
            ClassNode c = block(Opcodes.V1_8);
            c.visibleAnnotations.getFirst().values = List.of("iface", API.replace('/', '.'), "modid", "SomeMod", "striprefs", refs);
            for (String desc : new String[] {"(L" + API + ";)V", "()L" + API + ";", "(I)V"}) {
                MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "link", desc, null, null);
                m.instructions.add(new InsnNode(desc.endsWith("V") ? Opcodes.RETURN : Opcodes.ACONST_NULL));
                if (!desc.endsWith("V")) m.instructions.add(new InsnNode(Opcodes.ARETURN));
                c.methods.add(m);
            }
            Set<String> removed = new HashSet<>();
            OptionalStripper.apply(c, V7, Set.of(), hierarchy(), removed, name -> false);
            assertTrue(c.interfaces.isEmpty());
            List<String> left = c.methods.stream().map(m -> m.name + m.desc).toList();
            assertEquals(refs ? List.of("connects" + OWN, "link(I)V") : List.of("connects" + OWN, "link(L" + API + ";)V", "link()L" + API + ";", "link(I)V"), left);
            assertEquals(refs, removed.contains("addon/Relay.link(L" + API + ";)V"), removed.toString());
            // an interface that stays keeps them
            ClassNode kept = block(Opcodes.V1_8);
            kept.visibleAnnotations.getFirst().values = List.of("iface", API.replace('/', '.'), "modid", "SomeMod", "striprefs", refs);
            kept.methods.add(new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "link", "(L" + API + ";)V", null, null));
            assertEquals(0, strip(kept, fit()));
            assertEquals(2, kept.methods.size());
        }
    }

    @Test
    void itsMethodCallsTheOwnShape() {
        for (int classVersion : new int[] {Opcodes.V1_6, Opcodes.V1_8}) {
            ClassNode c = block(classVersion);
            Hierarchy h = hierarchy();
            h.addLocal(ClassInfo.of(c));
            CrossVersionCalls.apply(c, LegacyVersion.V1_7_10, fit(), h, h.shim(), (v, d) -> d.replace("Lnet/", "L" + V12 + "net/"));
            MethodNode bridge = c.methods.stream().filter(m -> m.name.equals("connects") && m.desc.equals(HOSTED)).findFirst().orElse(null);
            assertNotNull(bridge, "class version " + classVersion);
            boolean indy = false, helper = false;
            for (var insn : bridge.instructions) {
                indy |= insn instanceof InvokeDynamicInsnNode;
                helper |= insn instanceof MethodInsnNode mi && mi.owner.equals(c.name) && c.methods.stream().anyMatch(m -> m.name.equals(mi.name) && m.desc.equals(mi.desc));
            }
            assertEquals(classVersion >= Opcodes.V1_7, indy);
            assertEquals(classVersion < Opcodes.V1_7, helper);
            assertFalse(indy && helper);
            c.accept(new ClassWriter(0)); // writes
        }
    }
}
