package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** LayerEndermanEyes.doRenderLayer switches lighting back on before it draws; no GL can run here, so the order of the calls is read. */
class EndermanEyesLit1122Test {
    @Test
    void lightingIsOnForTheDraw() throws Exception {
        List<String> calls = new ArrayList<>();
        try (var in = LayerEndermanEyes.class.getResourceAsStream("LayerEndermanEyes.class")) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (!name.equals("doRenderLayer") || !desc.contains("EntityEnderman")) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean itf) {
                            calls.add(method);
                        }
                    };
                }
            }, 0);
        }
        int off = calls.indexOf("disableLighting"), on = calls.indexOf("enableLighting"), draw = calls.indexOf("render");
        assertTrue(off >= 0 && off < on && on < draw, calls.toString());
    }
}
