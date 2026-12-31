package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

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
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory;
import org.openjdk.nashorn.api.scripting.ScriptObjectMirror;

/** A 1.20.1 coremod that puts its own hook before the return of an enchantment level method, on the 1.21.1 method that takes the enchantment's holder. */
class JsCoremodHeldEnchantment1201Test {
    private static final String ENCHANTMENT = "Lnet/minecraft/world/item/enchantment/Enchantment;";
    private static final String LEGACY = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;";
    private static final String HOLDER = "Lnet/minecraft/core/Holder;";

    private static String script(String owner, String method, String desc, int enchantment) {
        return """
                var Opcodes = Java.type('org.objectweb.asm.Opcodes');
                var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
                var InsnList = Java.type('org.objectweb.asm.tree.InsnList');
                var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');
                function initializeCoreMod() {
                  return {
                    'patch': {
                      'target': { 'type': 'METHOD', 'class': 'OWNER', 'methodName': 'METHOD', 'methodDesc': 'TARGET' },
                      'transformer': function (method) {
                        var list = new InsnList();
                        list.add(new VarInsnNode(Opcodes.ALOAD, SLOT));
                        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, 'mod/Hooks', 'level', '(IENCHANTMENT)I', false));
                        for (var i = 0; i < method.instructions.size(); i++) {
                          if (method.instructions.get(i).getOpcode() === Opcodes.IRETURN) { method.instructions.insertBefore(method.instructions.get(i), list); break; }
                        }
                        return method;
                      }
                    }
                  };
                }
                """.replace("OWNER", owner).replace("'METHOD', 'methodDesc'", "'" + method + "', 'methodDesc'").replace("TARGET", desc)
                .replace("SLOT", String.valueOf(enchantment)).replace("ENCHANTMENT", ENCHANTMENT);
    }

    private static MethodInsnNode call(MethodNode m, String name) {
        for (AbstractInsnNode n : m.instructions) if (n instanceof MethodInsnNode c && c.name.equals(name)) return c;
        return null;
    }

    @SuppressWarnings("unchecked")
    private static void hooked(String oldOwner, String owner, String method, String desc, int slot) throws Exception {
        ScriptEngine engine = new NashornScriptEngineFactory().getScriptEngine("--language=es6");
        String converted = JsCoremods1201.convert(script(oldOwner, method, desc, slot), s -> s.replace("net/minecraftforge/common/extensions/IForgeItemStack", owner), Map.of(),
                Mc1201Tables.get().classes);
        engine.eval(JsCoremods1201.guarded(converted, Mc1201Tables.get().coremodTargets));
        var patch = (Map<String, Object>) ((Map<String, Object>) ((Invocable) engine).invokeFunction("initializeCoreMod")).get("patch");
        var target = (Map<String, Object>) patch.get("target");
        String now = desc.replace(ENCHANTMENT, HOLDER);
        assertEquals(now, target.get("methodDesc"));
        assertEquals(owner.replace('/', '.'), target.get("class"));
        ClassNode node = new ClassNode();
        try (var in = JsCoremodHeldEnchantment1201Test.class.getResourceAsStream("/" + owner + ".class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_FRAMES);
        }
        MethodNode m = node.methods.stream().filter(x -> x.name.equals(method) && x.desc.equals(now)).findFirst().orElse(null);
        assertNotNull(m, "1.21.1 has " + method + now);
        assertNull(call(m, "level"));
        ((ScriptObjectMirror) patch.get("transformer")).call(null, m);
        MethodInsnNode hook = call(m, "level"), legacy = call(m, "legacy");
        assertNotNull(hook, "the patch is applied");
        assertEquals("(I" + LEGACY + ")I", hook.desc);
        assertEquals("(" + HOLDER + ")" + LEGACY, legacy.desc);
        assertEquals(legacy, hook.getPrevious());
        assertEquals(slot, ((VarInsnNode) legacy.getPrevious()).var);
        m.maxStack += 4;
        assertDoesNotThrow(() -> new Analyzer<>(new BasicVerifier()).analyze(owner, m));
        int loads = 0;
        for (AbstractInsnNode n : m.instructions) if (n.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) n).name.equals("legacy")) loads++;
        assertEquals(1, loads, "the game's own loads of the holder stay");
    }

    @Test
    void aHookInForgesStackMethodGetsTheEnchantment() throws Exception {
        hooked("net.minecraftforge.common.extensions.IForgeItemStack", "net/neoforged/neoforge/common/extensions/IItemStackExtension", "getEnchantmentLevel",
                "(" + ENCHANTMENT + ")I", 1);
    }

    @Test
    void aHookInTheGamesStaticMethodsToo() throws Exception {
        String helper = "net/minecraft/world/item/enchantment/EnchantmentHelper";
        hooked(helper.replace('/', '.'), helper, "getItemEnchantmentLevel", "(" + ENCHANTMENT + "Lnet/minecraft/world/item/ItemStack;)I", 0);
        hooked(helper.replace('/', '.'), helper, "getEnchantmentLevel", "(" + ENCHANTMENT + "Lnet/minecraft/world/entity/LivingEntity;)I", 0);
    }
}
