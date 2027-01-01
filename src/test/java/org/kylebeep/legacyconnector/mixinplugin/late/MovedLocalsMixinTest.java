package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.transform.mixin1201.CaptureSurrogates;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** The real Mixin and a translated mod's handler that captures an iterator the method no longer has and a text it still has. */
class MovedLocalsMixinTest implements Opcodes {
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final String TARGET = "fixture/Target", CONFIG = "fixture.json";

    @Test
    void theHandlerRunsWithTheTextThatIsThere(@TempDir Path dir) throws Exception {
        assertEquals("there", answer(dir, mixin("Ljava/util/Iterator;Ljava/lang/String;", 3), true), () -> log(dir));
    }

    /** The reason for it: if Mixin finds such variables by itself one day, it can go. */
    @Test
    void withoutThePluginItIsSkipped(@TempDir Path dir) throws Exception {
        assertEquals("old", answer(dir, mixin("Ljava/util/Iterator;Ljava/lang/String;", 3), false));
    }

    @Test
    void aHandlerThatReadsWhatIsGoneStaysSkipped(@TempDir Path dir) throws Exception {
        assertEquals("old", answer(dir, mixin("Ljava/util/Iterator;Ljava/lang/String;", 2), true));
    }

    private static String log(Path dir) {
        try {
            return Files.readString(dir.resolve("log.txt"));
        } catch (java.io.IOException e) {
            return e.toString();
        }
    }

    private static Object answer(Path dir, ClassNode mixin, boolean plugin) throws Exception {
        assertEquals(1, CaptureSurrogates.add(mixin)); // as the loader leaves it
        String log = CaptureSurrogatesTest.run(dir, target(), List.of(), List.of(mixin), CONFIG, plugin);
        assertTrue(Files.exists(dir.resolve("out.class")), log);
        byte[] code = Files.readAllBytes(dir.resolve("out.class"));
        Class<?> made = new ClassLoader(MovedLocalsMixinTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass("fixture.Target", code, 0, code.length);
            }
        }.define();
        Object answer = made.getMethod("answer").invoke(made.getConstructor().newInstance());
        if (plugin) assertEquals(answer.equals("there"), log.contains("finds its local variables"), log);
        return answer;
    }

    /** {@code String text = "there"; int number = 3; return "old";} */
    private static ClassNode target() {
        ClassNode n = CaptureSurrogatesTest.type(TARGET, "java/lang/Object");
        var m = n.visitMethod(ACC_PUBLIC, "answer", "()Ljava/lang/Object;", null, null);
        Label start = new Label(), text = new Label(), number = new Label(), end = new Label();
        m.visitLabel(start);
        m.visitLdcInsn("there");
        m.visitVarInsn(ASTORE, 1);
        m.visitLabel(text);
        m.visitInsn(ICONST_3);
        m.visitVarInsn(ISTORE, 2);
        m.visitLabel(number);
        m.visitLdcInsn("old");
        m.visitInsn(ARETURN);
        m.visitLabel(end);
        m.visitLocalVariable("this", "L" + TARGET + ";", null, start, end, 0);
        m.visitLocalVariable("text", "Ljava/lang/String;", null, text, end, 1);
        m.visitLocalVariable("number", "I", null, number, end, 2);
        m.visitMaxs(1, 3);
        return n;
    }

    /** A handler that answers with the variable in this slot. */
    private static ClassNode mixin(String captured, int slot) {
        ClassNode n = CaptureSurrogatesTest.type("fixture/mixin/TheMixin", "java/lang/Object");
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(TARGET)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        var m = n.visitMethod(ACC_PRIVATE, "hook", "(" + CIR + captured + ")V", null, null);
        var a = m.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        var methods = a.visitArray("method");
        methods.visit(null, "answer");
        methods.visitEnd();
        var ats = a.visitArray("at");
        var at = ats.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", "RETURN");
        at.visitEnd();
        ats.visitEnd();
        a.visitEnum("locals", "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILSOFT");
        a.visit("cancellable", true);
        a.visit("require", 0);
        a.visitEnd();
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, slot);
        m.visitMethodInsn(INVOKEVIRTUAL, Type.getType(CIR).getInternalName(), "setReturnValue", "(Ljava/lang/Object;)V", false);
        m.visitInsn(RETURN);
        m.visitMaxs(2, 4);
        return n;
    }
}
