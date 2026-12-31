package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.script.Invocable;
import javax.script.ScriptEngine;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory;
import org.openjdk.nashorn.api.scripting.ScriptObjectMirror;

/**
 * A coremod whose mod works out the armour of a hurt player itself (powered armour that loses energy): its hook takes the place of the armour call of
 * the 1.21.1 method, which subtracts the answer ({@link JsCoremods1201#ADAPTERS}).
 */
class JsCoremodArmor1201Test {
    private static final String PLAYER = "net/minecraft/world/entity/player/Player";
    private static final String HOOK = "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/damagesource/DamageSource;F)F";

    /** The shape of such a patch: the hook, its answer kept, and a return when nothing is left; {@code desc} is the hook's. */
    private static String script(String desc) {
        return """
                function initializeCoreMod() {
                  return {
                    'armor': {
                      'target': { 'type': 'METHOD', 'class': 'net.minecraft.world.entity.player.Player', 'methodName': 'actuallyHurt',
                        'methodDesc': '(Lnet/minecraft/world/damagesource/DamageSource;F)V' },
                      'transformer': function (method) {
                        var Opcodes = Java.type('org.objectweb.asm.Opcodes'), T = 'org.objectweb.asm.tree.';
                        var InsnList = Java.type(T + 'InsnList'), VarInsnNode = Java.type(T + 'VarInsnNode'), JumpInsnNode = Java.type(T + 'JumpInsnNode');
                        var LabelNode = Java.type(T + 'LabelNode'), InsnNode = Java.type(T + 'InsnNode'), MethodInsnNode = Java.type(T + 'MethodInsnNode');
                        var call = null;
                        for (var n = method.instructions.getFirst(); n !== method.instructions.getLast(); n = n.getNext()) {
                          if (n.getOpcode() === Opcodes.INVOKEVIRTUAL && n.name === 'getDamageAfterArmorAbsorb') { call = n; break; }
                        }
                        var add = new InsnList();
                        add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, 'mod/Hooks', 'armor', 'DESC', false));
                        add.add(new VarInsnNode(Opcodes.FSTORE, 2));
                        add.add(new VarInsnNode(Opcodes.FLOAD, 2));
                        add.add(new InsnNode(Opcodes.FCONST_0));
                        add.add(new InsnNode(Opcodes.FCMPG));
                        add.add(new JumpInsnNode(Opcodes.IFGT, new LabelNode(call.getNext().getNext().getLabel())));
                        add.add(new InsnNode(Opcodes.RETURN));
                        method.instructions.remove(call.getNext());
                        method.instructions.insert(call, add);
                        method.instructions.remove(call);
                        return method;
                      }
                    }
                  };
                }
                """.replace("DESC", desc);
    }

    private static MethodNode hurt() throws Exception {
        try (InputStream in = JsCoremodArmor1201Test.class.getResourceAsStream("/" + PLAYER + ".class")) {
            ClassNode n = new ClassNode();
            new ClassReader(in.readAllBytes()).accept(n, ClassReader.EXPAND_FRAMES);
            return n.methods.stream().filter(m -> m.name.equals("actuallyHurt")).findFirst().orElseThrow();
        }
    }

    @SuppressWarnings("unchecked")
    private static Object run(String script, String version, MethodNode m) throws Exception {
        Mc1201Tables tables = Mc1201Tables.loadChain(ForwardStage.chainFrom(version));
        ScriptEngine engine = new NashornScriptEngineFactory().getScriptEngine("--language=es6");
        engine.eval(JsCoremods1201.guarded(JsCoremods1201.convert(script, n -> n, Map.of(), tables.classes), tables.coremodTargets));
        var patch = (Map<String, Object>) ((Map<String, Object>) ((Invocable) engine).invokeFunction("initializeCoreMod")).get("armor");
        return ((ScriptObjectMirror) patch.get("transformer")).call(null, m);
    }

    private static List<AbstractInsnNode> code(MethodNode m) {
        List<AbstractInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() >= 0) out.add(i);
        return out;
    }

    private static int call(List<AbstractInsnNode> code, String name) {
        for (int i = 0; i < code.size(); i++) if (code.get(i) instanceof MethodInsnNode c && c.name.equals(name)) return i;
        return -1;
    }

    @Test
    void theHookAnswersInThePlaceOfTheArmourCall() throws Exception {
        for (String version : List.of("1.19.2", "1.20.1")) {
            MethodNode m = hurt();
            List<AbstractInsnNode> before = code(m);
            int at = call(before, "getDamageAfterArmorAbsorb");
            assertEquals(Opcodes.FSUB, before.get(at + 1).getOpcode());
            assertSame(m, run(script(HOOK), version, m));
            List<AbstractInsnNode> code = code(m);
            assertEquals(-1, call(code, "getDamageAfterArmorAbsorb"));
            var hook = (MethodInsnNode) code.get(at);
            assertEquals("mod/Hooks.armor" + HOOK, hook.owner + "." + hook.name + hook.desc);
            // not below 0, then subtracted as the game's own answer was
            assertEquals(Opcodes.FCONST_0, code.get(at + 1).getOpcode());
            assertEquals("max", ((MethodInsnNode) code.get(at + 2)).name);
            assertEquals(Opcodes.FSUB, code.get(at + 3).getOpcode());
            assertEquals(before.size() + 2, code.size());
            m.maxStack += 2;
            new Analyzer<>(new BasicVerifier()).analyze(PLAYER, m);
        }
    }

    @Test
    void anotherPatchOfTheMethodGoesThroughTheGuard() throws Exception {
        MethodNode m = hurt();
        int before = code(m).size();
        // a hook that takes something else fails on the 1.21.1 method and is skipped, as before
        assertSame(m, run(script("(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;F)F"), "1.20.1", m));
        assertEquals(before, code(m).size());
        assertEquals(before > 0, call(code(m), "getDamageAfterArmorAbsorb") > 0);
    }
}
