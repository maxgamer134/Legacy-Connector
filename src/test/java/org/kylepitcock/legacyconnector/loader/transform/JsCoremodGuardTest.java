package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import javax.script.Invocable;
import javax.script.ScriptEngine;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory;

/** The script guard of translated coremods ({@link JsCoremods1201#GUARD}) run by Nashorn, as NeoForge's coremod engine runs it. */
class JsCoremodGuardTest {
    /** A coremod in the shape of Twilight Forest's 1.19.2 book hook: before the ARETURN, load slot 2 and pass it to a static hook. */
    private static final String SCRIPT = """
            var Opcodes = Java.type('org.objectweb.asm.Opcodes');
            var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
            var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');
            function initializeCoreMod() {
              return {
                'book': {
                  'target': { 'type': 'METHOD', 'class': 'net.minecraft.world.item.WrittenBookItem', 'methodName': 'getName', 'methodDesc': 'x' },
                  'transformer': function (m) {
                    var ret = null;
                    var list = m.instructions.toArray();
                    for (var i = 0; i < list.length; i++) if (list[i].getOpcode() === Opcodes.ARETURN) ret = list[i];
                    m.instructions.insertBefore(ret, new VarInsnNode(Opcodes.ALOAD, 2));
                    m.instructions.insertBefore(ret, new MethodInsnNode(Opcodes.INVOKESTATIC, 'mod/Hooks', 'book',
                        '(Lnet/minecraft/network/chat/Component;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/network/chat/Component;', false));
                    return m;
                  }
                }
              };
            }
            """;

    /** getName(ItemStack): slot 2 is stored from a CHECKCAST to {@code slotType}, then a Component is returned. */
    private static MethodNode method(String slotType) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getName", "(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/network/chat/Component;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, slotType));
        m.instructions.add(new VarInsnNode(Opcodes.ASTORE, 2));
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        return m;
    }

    @SuppressWarnings("unchecked")
    private static Object transform(MethodNode m) throws Exception {
        ScriptEngine engine = new NashornScriptEngineFactory().getScriptEngine("--language=es6");
        engine.eval(JsCoremods1201.guarded(SCRIPT));
        Map<String, Object> map = (Map<String, Object>) ((Invocable) engine).invokeFunction("initializeCoreMod");
        Object entry = map.get("book");
        Object fn = ((Map<String, Object>) entry).get("transformer");
        return ((org.openjdk.nashorn.api.scripting.ScriptObjectMirror) fn).call(null, m);
    }

    @Test
    void patchForAnotherSlotTypeIsSkipped() throws Exception {
        MethodNode m = method("net/minecraft/world/item/component/WrittenBookContent");
        int before = m.instructions.size();
        transform(m);
        assertEquals(before, m.instructions.size(), "the patch loads a CompoundTag from a slot that holds WrittenBookContent");
    }

    @Test
    void patchThatFitsRuns() throws Exception {
        MethodNode m = method("net/minecraft/nbt/CompoundTag");
        int before = m.instructions.size();
        transform(m);
        assertEquals(before + 2, m.instructions.size());
        assertTrue(m.instructions.get(before - 1 + 0) instanceof VarInsnNode || m.instructions.get(before) instanceof MethodInsnNode);
    }

    /** A patch anchored on a call whose 1.20.1 signature 1.21.1 changed: its search finds nothing and {@code insertBefore(null, ...)} throws. */
    private static final String LOST_ANCHOR = """
            var Opcodes = Java.type('org.objectweb.asm.Opcodes');
            var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
            function initializeCoreMod() {
              return {
                'alpha': {
                  'target': { 'type': 'METHOD', 'class': 'net.minecraft.client.renderer.entity.LivingEntityRenderer', 'methodName': 'render', 'methodDesc': 'x' },
                  'transformer': function (m) {
                    var anchor = null;
                    var list = m.instructions.toArray();
                    for (var i = 0; i < list.length; i++) if (list[i].getOpcode() === Opcodes.INVOKEVIRTUAL && list[i].desc === '(FFFF)V') anchor = list[i];
                    m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    m.instructions.insertBefore(anchor, new VarInsnNode(Opcodes.ALOAD, 1));
                    return m;
                  }
                }
              };
            }
            """;

    @Test
    @SuppressWarnings("unchecked")
    void patchWhoseAnchorIsGoneIsSkippedWithoutThrowing() throws Exception {
        MethodNode m = method("net/minecraft/nbt/CompoundTag");
        int before = m.instructions.size();
        ScriptEngine engine = new NashornScriptEngineFactory().getScriptEngine("--language=es6");
        engine.eval(JsCoremods1201.guarded(LOST_ANCHOR));
        Map<String, Object> map = (Map<String, Object>) ((Invocable) engine).invokeFunction("initializeCoreMod");
        Object fn = ((Map<String, Object>) map.get("alpha")).get("transformer");
        Object out = ((org.openjdk.nashorn.api.scripting.ScriptObjectMirror) fn).call(null, m);
        assertEquals(m, out);
        assertEquals(before, m.instructions.size(), "the half-applied patch (the load it added before failing) must not reach the real method");
    }

    /** Apotheosis 1.16.5's hook in AttributeModifier.load: a UUID hook inserted before the first ASTORE, which keeps the UUID read from the tag. */
    private static final String STORED_VALUE = """
            var Opcodes = Java.type('org.objectweb.asm.Opcodes');
            var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');
            function initializeCoreMod() {
              return {
                'uuid': {
                  'target': { 'type': 'METHOD', 'class': 'net.minecraft.world.entity.ai.attributes.AttributeModifier', 'methodName': 'load', 'methodDesc': 'x' },
                  'transformer': function (m) {
                    var n = null;
                    var list = m.instructions.toArray();
                    for (var i = 0; i < list.length && n === null; i++) if (list[i].getOpcode() === Opcodes.ASTORE) n = list[i];
                    m.instructions.insertBefore(n, new MethodInsnNode(Opcodes.INVOKESTATIC, 'mod/Hooks', 'real', '(Ljava/util/UUID;)Ljava/util/UUID;', false));
                    return m;
                  }
                }
              };
            }
            """;

    /** load(CompoundTag): slot 1 is stored from a call returning {@code stored}. */
    private static MethodNode load(String stored) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "load", "(Lnet/minecraft/nbt/CompoundTag;)Ljava/lang/Object;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "x/Reader", "read", "(Lnet/minecraft/nbt/CompoundTag;)L" + stored + ";", false));
        m.instructions.add(new VarInsnNode(Opcodes.ASTORE, 1));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        return m;
    }

    @SuppressWarnings("unchecked")
    private static void transformUuid(MethodNode m) throws Exception {
        ScriptEngine engine = new NashornScriptEngineFactory().getScriptEngine("--language=es6");
        engine.eval(JsCoremods1201.guarded(STORED_VALUE));
        Map<String, Object> map = (Map<String, Object>) ((Invocable) engine).invokeFunction("initializeCoreMod");
        ((org.openjdk.nashorn.api.scripting.ScriptObjectMirror) ((Map<String, Object>) map.get("uuid")).get("transformer")).call(null, m);
    }

    @Test
    void hookOnAValueOfAnotherTypeIsSkipped() throws Exception {
        MethodNode m = load("com/mojang/serialization/DataResult");
        int before = m.instructions.size();
        transformUuid(m);
        assertEquals(before, m.instructions.size(), "the UUID hook would receive a DataResult");
    }

    @Test
    void hookOnTheValueItWantsRuns() throws Exception {
        MethodNode m = load("java/util/UUID");
        int before = m.instructions.size();
        transformUuid(m);
        assertEquals(before + 1, m.instructions.size());
    }

    @Test
    void scriptWithoutInitializerIsUntouched() throws Exception {
        ScriptEngine engine = new NashornScriptEngineFactory().getScriptEngine("--language=es6");
        engine.eval(JsCoremods1201.guarded("var x = 1;"));
        assertEquals(1, ((Number) engine.eval("x")).intValue());
    }
}
