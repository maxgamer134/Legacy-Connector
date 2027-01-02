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
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * {@code Camera.rotation} kept name and type, its frame is half a turn from 1.20.1's; the camera's angles turned the view by themselves. Every way old code has to these
 * fields goes to {@code OldCameraFrame}: a mixin's shadow (a guided missile's camera), an accessor, an access a mod widened.
 */
class CameraFields1201Test {
    private static final String CAMERA = "net/minecraft/client/Camera", DISPATCHER = "net/minecraft/client/renderer/entity/EntityRenderDispatcher";
    private static final String Q = "Lorg/joml/Quaternionf;";
    private static final List<String> SOURCES = List.of("1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1");
    private static final String[][] FIELDS = {{CAMERA, "rotation", Q, "OldCameraFrame.rotation", "OldCameraFrame.setRotation"},
            {CAMERA, "xRot", "F", "OldCameraFrame.xRot", "OldCameraFrame.setXRot"}, {CAMERA, "yRot", "F", "OldCameraFrame.yRot", "OldCameraFrame.setYRot"},
            {DISPATCHER, "cameraOrientation", Q, "Round10ClientCompat.cameraOrientation", "Round10ClientCompat.overrideCameraOrientation"}};

    private static List<String> helpers(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (var in : m.instructions) {
            assertTrue(!(in instanceof FieldInsnNode), "no access of the game's field is left");
            if (in instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        }
        return out;
    }

    /** Reads the field of {@code owner} and writes it back. */
    private static MethodNode readAndWrite(String owner, String name, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "hook", "()V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, owner, name, desc));
        m.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, owner, name, desc));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        return m;
    }

    @Test
    void aShadowGoesToTheOldFrame() {
        for (String source : SOURCES) for (String[] c : FIELDS) {
            assertTrue(Mixin1201.REKEYED_FIELDS.contains(c[0] + "." + c[1]), c[1]);
            ClassNode n = new ClassNode();
            n.name = "mod/CameraMixin";
            FieldNode f = new FieldNode(Opcodes.ACC_PRIVATE, c[1], c[2], null, null);
            f.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode("Lorg/spongepowered/asm/mixin/Shadow;"), new AnnotationNode("Lorg/spongepowered/asm/mixin/Final;")));
            n.fields.add(f);
            MethodNode m = readAndWrite(n.name, c[1], c[2]);
            n.methods.add(m);
            assertTrue(Mixin1201.plainShadow(f.invisibleAnnotations, f.visibleAnnotations));
            assertTrue(Mixin1201.rerouteShadowedField(n, f, c[0], Mc1201Tables.forSource(source)), source + " " + c[1]);
            assertEquals(List.of(c[3], c[4]), helpers(m), source);
        }
    }

    /** An access transformer opened the field: a plain access from any class of the mod. */
    @Test
    void aWidenedAccessGoesToTheOldFrame() {
        for (String source : SOURCES) for (String[] c : FIELDS) {
            ClassNode n = new ClassNode();
            n.version = Opcodes.V17;
            n.access = Opcodes.ACC_PUBLIC;
            n.name = "mod/Shake";
            n.superName = "java/lang/Object";
            MethodNode m = readAndWrite(c[0], c[1], c[2]);
            m.desc = "(L" + c[0] + ";)V";
            m.access |= Opcodes.ACC_STATIC;
            n.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(n);
            Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
            assertEquals(List.of(c[3], c[4]), helpers(m), source);
        }
    }

    @Test
    void anAccessorGoesToTheOldFrame() {
        for (String source : SOURCES) for (String[] c : FIELDS) {
            ClassNode n = new ClassNode();
            n.version = Opcodes.V17;
            n.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
            n.name = "mod/CameraAccessor";
            n.superName = "java/lang/Object";
            for (String desc : List.of("()" + c[2], "(" + c[2] + ")V")) {
                MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "mod$field", desc, null, null);
                AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/gen/Accessor;");
                a.values = new ArrayList<>(List.of("value", c[1]));
                m.visibleAnnotations = new ArrayList<>(List.of(a));
                n.methods.add(m);
            }
            Mixin1201.Stats st = new Mixin1201.Stats();
            assertEquals(2, Mixin1201.standInRetypedAccessors(n, c[0], new Mc1201Hierarchy(), Mc1201Tables.forSource(source), st), source + " " + c[1]);
            String names = st.retypedAccessors.toString();
            for (int i = 3; i <= 4; i++) assertTrue(names.contains(c[i].substring(c[i].indexOf('.') + 1)), names);
        }
    }
}
