package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code SlotArgument.SLOTS}, a field 1.21.1 lacks altogether: read through an accessor mixin it is answered by its {@code $get$} row. The accessor used to
 * stay in the interface without a body, and every call ended in an AbstractMethodError.
 */
class SlotNames1201RowsTest {
    private static final String TARGET = "net/minecraft/commands/arguments/SlotArgument", ACC = "test/mixin/SlotsAccessor", HELPER = "SlotNames1201";

    private static ClassNode accessor(String field, String desc) {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        c.name = ACC;
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "namesOfSlots", desc, null, null);
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
        a.values = new ArrayList<>(List.of("value", field));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        c.methods.add(m);
        return c;
    }

    @Test
    void theAccessorsCallersReachTheHelperInEveryVersion() {
        for (String version : List.of("1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1")) {
            ClassNode c = accessor("SLOTS", "()Ljava/util/Map;");
            Mixin1201.Stats st = new Mixin1201.Stats();
            assertEquals(1, Mixin1201.standInRetypedAccessors(c, TARGET, new Mc1201Hierarchy(), Mc1201Tables.forSource(version), st), version);
            assertTrue(c.methods.isEmpty(), version);
            ClassNode caller = new ClassNode();
            caller.version = Opcodes.V17;
            caller.name = "test/Mod";
            caller.superName = "java/lang/Object";
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "names", "(L" + TARGET + ";)Ljava/util/Map;", null, null);
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, ACC));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, ACC, "namesOfSlots", "()Ljava/util/Map;", true));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            caller.methods.add(m);
            assertEquals(1, Mixin1201.redirectRetypedAccessors(List.of(caller), st), version);
            MethodInsnNode call = (MethodInsnNode) m.instructions.getLast().getPrevious();
            assertEquals(Opcodes.INVOKESTATIC, call.getOpcode(), version);
            assertTrue(call.owner.endsWith(HELPER), version);
            assertEquals("slots(L" + TARGET + ";)Ljava/util/Map;", call.name + call.desc, version);
        }
    }

    @Test
    void aFieldThatIsGoneWithoutARowIsLeftAlone() {
        ClassNode c = accessor("NO_SUCH_FIELD", "()Ljava/util/Map;");
        assertEquals(0, Mixin1201.standInRetypedAccessors(c, TARGET, new Mc1201Hierarchy(), Mc1201Tables.get(), new Mixin1201.Stats()));
        assertEquals(1, c.methods.size());
    }

    /** Opened by an access transformer, the field is read where it stands. */
    @Test
    void aStaticReadReachesTheHelper() {
        ClassNode c = new ClassNode();
        c.version = Opcodes.V17;
        c.access = Opcodes.ACC_PUBLIC;
        c.name = "test/Mod";
        c.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "names", "()Ljava/util/Map;", null, null);
        m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, TARGET, "SLOTS", "Ljava/util/Map;"));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        c.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        MethodInsnNode call = (MethodInsnNode) m.instructions.getFirst();
        assertTrue(call.owner.endsWith(HELPER));
        assertEquals("names()Ljava/util/Map;", call.name + call.desc);
    }
}
