package org.kylebeep.legacyconnector.loader.tools;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OpenAbstractsTest {
    private static byte[] type(String name, int access, String superName, List<String> interfaces, String... methods) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, access, name, null, superName, interfaces.toArray(String[]::new));
        for (String m : methods) {
            boolean abstract_ = m.startsWith("abstract ");
            String key = abstract_ ? m.substring(9) : m;
            int at = key.indexOf('(');
            var v = w.visitMethod(Opcodes.ACC_PUBLIC | (abstract_ ? Opcodes.ACC_ABSTRACT : 0), key.substring(0, at), key.substring(at), null, null);
            v.visitEnd();
        }
        return w.toByteArray();
    }

    private static final int IFACE = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;

    @Test
    void anImplementorOfTheOldShapeLeavesTodaysMethodOpen() {
        var host = java.util.Map.of(
                "java/lang/Object", type("java/lang/Object", Opcodes.ACC_PUBLIC, null, List.of()),
                "host/Saved", type("host/Saved", IFACE, "java/lang/Object", List.of(), "abstract save(I)V"),
                "host/Named", type("host/Named", IFACE, "java/lang/Object", List.of("host/Saved"), "save(I)V", "abstract name()V"));
        var others = OpenAbstracts.classpath(new ClassLoader(null) {
            @Override
            public java.io.InputStream getResourceAsStream(String n) {
                byte[] b = host.get(n.replace(".class", ""));
                return b == null ? null : new java.io.ByteArrayInputStream(b);
            }
        }, java.util.Map.of());
        byte[] old = type("mod/Old", Opcodes.ACC_PUBLIC, "java/lang/Object", List.of("host/Saved"), "save()V");
        byte[] withDefault = type("mod/Fine", Opcodes.ACC_PUBLIC, "java/lang/Object", List.of("host/Named"), "name()V");
        byte[] unknown = type("mod/Unknown", Opcodes.ACC_PUBLIC, "elsewhere/Base", List.of("host/Saved"));
        byte[] abstractOne = type("mod/Base", Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "java/lang/Object", List.of("host/Saved"));
        assertEquals(List.of("mod/Old does not implement host/Saved.save(I)V"), OpenAbstracts.find(List.of(old, withDefault, unknown, abstractOne), others));
    }
}
