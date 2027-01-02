package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

/** A jar mod's copy of the game's RenderGlobal ({@code bav}) with a particle name of its own: the name makes the mod's particle. */
class EditedParticlesTest {
    /** Stands for the run time's table. */
    public static final class Table {
        static final Map<String, Object[]> MADE = new LinkedHashMap<>();

        public static void register(String name, Class<?> holder, String method) {
            MADE.put(name, new Object[] {holder, method});
        }
    }

    private static ClassWriter begin(String name, String of) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, of, null);
        return w;
    }

    private static void constructor(ClassWriter w, String of) {
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, of, "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
    }

    private static Map<String, byte[]> jar() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        ClassWriter world = begin("yc", "java/lang/Object");
        constructor(world, "java/lang/Object");
        classes.put("yc", world.toByteArray());

        // the particle keeps what it was made with
        ClassWriter fx = begin("mod/Fog", "java/lang/Object");
        for (String field : new String[] {"world:Lyc;", "y:D", "vz:D", "size:F"}) {
            fx.visitField(Opcodes.ACC_PUBLIC, field.split(":")[0], field.split(":")[1], null, null);
        }
        MethodVisitor m = fx.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Lyc;DDDDDDF)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        int[][] loads = {{Opcodes.ALOAD, 1}, {Opcodes.DLOAD, 4}, {Opcodes.DLOAD, 12}, {Opcodes.FLOAD, 14}};
        String[] fields = {"world:Lyc;", "y:D", "vz:D", "size:F"};
        for (int i = 0; i < loads.length; i++) {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitVarInsn(loads[i][0], loads[i][1]);
            m.visitFieldInsn(Opcodes.PUTFIELD, "mod/Fog", fields[i].split(":")[0], fields[i].split(":")[1]);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        classes.put("mod/Fog", fx.toByteArray());

        ClassWriter renderer = begin("bav", "java/lang/Object");
        // the client's world, a subclass of the one the particle takes
        renderer.visitField(Opcodes.ACC_PRIVATE, "h", "Layp;", null, null);
        m = renderer.visitMethod(Opcodes.ACC_PUBLIC, "b", "(Ljava/lang/String;DDDDDD)Ljava/lang/Object;", null, null);
        m.visitCode();
        Label no = new Label();
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitLdcInsn("myfog");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false);
        m.visitJumpInsn(Opcodes.IFEQ, no);
        m.visitTypeInsn(Opcodes.NEW, "mod/Fog");
        m.visitInsn(Opcodes.DUP);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, "bav", "h", "Layp;");
        for (int slot = 2; slot <= 12; slot += 2) m.visitVarInsn(Opcodes.DLOAD, slot);
        m.visitLdcInsn(4.5F);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "mod/Fog", "<init>", "(Lyc;DDDDDDF)V", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitLabel(no);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        classes.put("bav", renderer.toByteArray());

        ClassWriter mod = begin("mod_Fog", "BaseMod");
        constructor(mod, "BaseMod");
        classes.put("mod_Fog", mod.toByteArray());
        return classes;
    }

    @Test
    void theNameMakesTheModsParticle() throws Exception {
        Map<String, byte[]> classes = jar();
        List<String> notes = EditedParticles.apply(classes, n -> n.equals("bav") || n.equals("yc") || n.equals("ayp"));
        assertTrue(notes.get(0).contains("myfog"), notes.toString());
        ClassWriter base = begin("BaseMod", "java/lang/Object");
        constructor(base, "java/lang/Object");
        classes.put("BaseMod", base.toByteArray());
        classes.remove("bav");

        var remapper = new SimpleRemapper(Opcodes.ASM9, Map.of(EditedParticles.RUNTIME, Table.class.getName().replace('.', '/')));
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = classes.get(name.replace('.', '/'));
                if (bytes == null) throw new ClassNotFoundException(name);
                ClassWriter w = new ClassWriter(0);
                new ClassReader(bytes).accept(new ClassRemapper(w, remapper), 0);
                byte[] out = w.toByteArray();
                return defineClass(name, out, 0, out.length);
            }
        };
        loader.loadClass("mod_Fog").getConstructor().newInstance();
        Object[] made = Table.MADE.get("myfog");
        Object world = loader.loadClass("yc").getConstructor().newInstance();
        var make = java.util.Arrays.stream(((Class<?>) made[0]).getMethods()).filter(m -> m.getName().equals(made[1])).findFirst().orElseThrow();
        Object fog = make.invoke(null, world, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0);
        List<Object> got = new ArrayList<>();
        for (String field : new String[] {"world", "y", "vz", "size"}) got.add(fog.getClass().getField(field).get(fog));
        assertEquals(List.of(world, 2.0, 6.0, 4.5F), got);
    }
}
