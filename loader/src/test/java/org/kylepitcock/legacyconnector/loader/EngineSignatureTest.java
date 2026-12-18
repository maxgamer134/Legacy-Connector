package org.kylepitcock.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** EngineSignature: engine patches are flagged; gameplay tweaks, content mods and jars with gameplay data are not. */
class EngineSignatureTest implements Opcodes {
    private static byte[] mixin(String name, String target) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_ABSTRACT, name, null, "java/lang/Object", null);
        AnnotationVisitor a = cw.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor v = a.visitArray("value");
        v.visit(null, Type.getObjectType(target));
        v.visitEnd();
        a.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] plain(String name, String... refs) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC, name, null, "java/lang/Object", null);
        for (int i = 0; i < refs.length; i++) cw.visitField(ACC_PUBLIC | ACC_STATIC, "f" + i, "L" + refs[i] + ";", null, null).visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A jar with a mixin config naming three mixins into {@code targets}, plus one plain class. */
    private static Map<String, byte[]> jar(String... targets) {
        Map<String, byte[]> m = new TreeMap<>();
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < targets.length; i++) {
            m.put("t/mixin/M" + i + ".class", mixin("t/mixin/M" + i, targets[i]));
            list.append(i == 0 ? "" : ",").append("\"M").append(i).append('"');
        }
        m.put("t/Main.class", plain("t/Main"));
        m.put("t.mixins.json", ("{\"package\":\"t.mixin\",\"mixins\":[" + list + "]}").getBytes(StandardCharsets.UTF_8));
        return m;
    }

    @Test
    void anEnginePatchIsFlagged() {
        EngineSignature.Result r = EngineSignature.check(jar("net/minecraft/client/renderer/LevelRenderer", "net/minecraft/network/Connection",
                "net/minecraft/client/gui/screens/ChatScreen"));
        assertNotNull(r);
        assertEquals(3, r.mixins());
        assertEquals(3, r.engineMixins());
        assertTrue(r.reason().contains("engine-mods.tsv"));
    }

    @Test
    void aGameplayTweakIsNotFlagged() {
        assertNull(EngineSignature.check(jar("net/minecraft/world/entity/Mob", "net/minecraft/world/level/block/NetherPortalBlock",
                "net/minecraft/world/item/ItemStack")));
    }

    @Test
    void aModThatRegistersContentIsNotFlagged() {
        Map<String, byte[]> m = jar("net/minecraft/client/renderer/LevelRenderer", "net/minecraft/network/Connection", "net/minecraft/core/BlockPos");
        m.put("t/Registry.class", plain("t/Registry", "net/minecraftforge/registries/DeferredRegister"));
        assertNull(EngineSignature.check(m));
    }

    @Test
    void aModWithGameplayDataIsNotFlagged() {
        Map<String, byte[]> m = jar("net/minecraft/client/renderer/LevelRenderer", "net/minecraft/network/Connection", "net/minecraft/core/BlockPos");
        m.put("data/t/recipes/x.json", new byte[0]);
        assertNull(EngineSignature.check(m));
    }

    @Test
    void oneEngineMixinIsTooThinEvenInATinyJar() {
        // a two-class client convenience: one mixin into the game renderer and its entry point
        assertNull(EngineSignature.check(jar("net/minecraft/client/renderer/GameRenderer")));
    }

    @Test
    void oneEngineMixinInALargerJarIsTooThin() {
        Map<String, byte[]> m = jar("net/minecraft/network/Connection");
        for (int i = 0; i < 4; i++) m.put("t/C" + i + ".class", plain("t/C" + i));
        assertNull(EngineSignature.check(m));
    }
}
