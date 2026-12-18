package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import javax.script.Invocable;
import javax.script.ScriptEngine;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A 1.20.1 coremod that replaces {@code enchantment.getMaxLevel()} with a call to its own hook taking the 1.20.1 {@code Enchantment}: translated code holds
 * the layer's {@code LegacyEnchantment} there and the translated hook takes that, so the inserted call takes it too; in a 1.21.1 game class the value is the
 * new {@code Enchantment}, which the hook cannot take, and the patch is undone (it would fail when that code runs). Runs the converted script in Nashorn, the
 * engine of NeoForge's coremods.
 */
class JsCoremodCallGuard1201Test {
    private static final String OLD = "net/minecraft/world/item/enchantment/Enchantment";
    private static final String STAND = "org/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyEnchantment";
    private static final String SCRIPT = """
            var Opcodes = Java.type('org.objectweb.asm.Opcodes');
            var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');
            function initializeCoreMod() {
                return { 'redirect': { 'target': { 'type': 'CLASS', 'names': function (l) { return ['x']; } },
                    'transformer': function (cn) {
                        for (var i = 0; i < cn.methods.size(); i++) {
                            var instr = cn.methods.get(i).instructions;
                            for (var ix = 0; ix < instr.size(); ix++) {
                                var node = instr.get(ix);
                                if (node.getOpcode() == Opcodes.INVOKEVIRTUAL && node.name == 'getMaxLevel')
                                    instr.set(node, new MethodInsnNode(Opcodes.INVOKESTATIC, 'mod/EnchHooks', 'getMaxLevel', '(Lnet/minecraft/world/item/enchantment/Enchantment;)I', false));
                            }
                        }
                        return cn;
                    } } };
            }
            """;

    private static ClassNode classWith(String receiver) {
        ClassNode cn = new ClassNode();
        cn.name = "mod/Patched";
        cn.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "level", "(Ljava/lang/Object;)I", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, receiver));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, receiver, "getMaxLevel", "()I", false));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        cn.methods.add(m);
        return cn;
    }

    private static MethodInsnNode call(ClassNode cn) {
        for (AbstractInsnNode in : cn.methods.get(0).instructions) if (in instanceof MethodInsnNode c) return c;
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void transform(ClassNode cn) throws Exception {
        String converted = JsCoremods1201.convert(SCRIPT, s -> s, Map.of());
        assertTrue(converted.contains("\"" + OLD + "\":\"" + STAND + "\""), converted);
        ScriptEngine engine = new org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory().getScriptEngine();
        engine.eval(converted);
        Object mods = ((Invocable) engine).invokeFunction("initializeCoreMod");
        Object mod = ((Map<String, Object>) mods).get("redirect");
        Object transformer = ((Map<String, Object>) mod).get("transformer");
        ((org.openjdk.nashorn.api.scripting.ScriptObjectMirror) transformer).call(null, cn);
    }

    @Test
    void theHookCallTakesTheStandInInTranslatedCode() throws Exception {
        ClassNode cn = classWith(STAND);
        transform(cn);
        MethodInsnNode c = call(cn);
        assertEquals("mod/EnchHooks", c.owner);
        assertEquals("(L" + STAND + ";)I", c.desc);
    }

    @Test
    void thePatchIsUndoneWhereTheValueIsTheNewGameClass() throws Exception {
        ClassNode cn = classWith(OLD);
        transform(cn);
        MethodInsnNode c = call(cn);
        assertEquals(OLD, c.owner, "the game's own call stays");
        assertEquals("getMaxLevel", c.name);
    }
}
