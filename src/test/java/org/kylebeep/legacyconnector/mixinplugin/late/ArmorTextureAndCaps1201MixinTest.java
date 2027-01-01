package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.mixinplugin.late.armor.OldArmor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Two places of Forge 1.16.5 to 1.20.1, made again by the layer's mixins and applied by the real Mixin to the game's own classes. */
class ArmorTextureAndCaps1201MixinTest {
    private static int at(List<String> calls, String part) {
        for (int i = 0; i < calls.size(); i++) if (calls.get(i).contains(part)) return i;
        return -1;
    }

    /** A mod's injection into the armor layer's {@code getArmorResource} lands, and the layer asks that method for the texture of what it draws. */
    @Test
    void aModsHookOnTheArmourTextureIsAsked(@TempDir Path dir) throws Exception {
        ClassNode n = PutBackHooks1165MixinTest.applied(dir, List.of("HumanoidArmorLayerResource1201Mixin", "HumanoidArmorResourceLegacy1201Mixin",
                "HumanoidArmorLayerDyed1201Mixin"), "net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer", OldArmor.class, "OldModArmorMixin");
        assertTrue(n.interfaces.contains("org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyArmorResource"), n.interfaces.toString());
        List<MethodNode> put = n.methods.stream().filter(m -> m.name.equals("getArmorResource")).toList();
        assertEquals(1, put.size());
        assertTrue((put.get(0).access & Opcodes.ACC_PUBLIC) != 0);
        List<String> calls = PutBackHooks1165MixinTest.calls(put.get(0));
        assertTrue(at(calls, "oldmod$texture") >= 0 && at(calls, "oldmod$texture") < calls.indexOf("answer"), calls.toString());
        for (String part : List.of("legacyconnector$ownTexture", "legacyconnector$overlay")) {
            MethodNode handler = n.methods.stream().filter(m -> m.name.endsWith(part)).findFirst().orElseThrow(() -> new AssertionError("no " + part));
            assertTrue(PutBackHooks1165MixinTest.calls(handler).contains("ask"), part + " " + PutBackHooks1165MixinTest.calls(handler));
        }
        MethodNode drawn = n.methods.stream().filter(m -> m.name.equals("renderArmorPiece") && m.desc.endsWith("FFFFFF)V")).findFirst().orElseThrow();
        List<String> draw = PutBackHooks1165MixinTest.calls(drawn);
        assertTrue(at(draw, "legacyconnector$ownTexture") >= 0 && !draw.contains("getArmorTexture"), draw.toString());
    }

    private static List<String> putBackWith(Path dir, String modMixin) throws Exception {
        ClassNode n = PutBackHooks1165MixinTest.applied(dir, List.of("HumanoidArmorLayerResource1201Mixin", "HumanoidArmorResourceLegacy1201Mixin"),
                "net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer", OldArmor.class, modMixin);
        return PutBackHooks1165MixinTest.method(n, "getArmorResource");
    }

    /**
     * Why the loader renames a mod's own copy of a put-back method: Mixin lets the later one (999 after 100) take its place without a word. Under its new name
     * the put-back stays the layer's; an overwrite the mod means still takes it.
     */
    @Test
    void aCopyTakesThePlaceOfThePutBackUnlessItHasItsOwnName(@TempDir Path dir) throws Exception {
        assertEquals(List.of("withDefaultNamespace"), putBackWith(Files.createDirectory(dir.resolve("a")), "OldModArmorCopyMixin"));
        assertEquals(List.of("answer"), putBackWith(Files.createDirectory(dir.resolve("b")), "OldModArmorRenamedMixin"));
        assertEquals(List.of("withDefaultNamespace"), putBackWith(Files.createDirectory(dir.resolve("c")), "OldModArmorOverwriteMixin"));
    }

    /** Forge gathered an entity's capabilities last in {@code Entity}'s constructor: after {@code defineSynchedData} and the constructing event. */
    @Test
    void anEntityCountsAsBuiltAtTheEndOfItsBaseConstructor(@TempDir Path dir) throws Exception {
        ClassNode n = PutBackHooks1165MixinTest.applied(dir, "EntityForgeCapsMixin", "net.minecraft.world.entity.Entity");
        List<MethodNode> made = n.methods.stream().filter(m -> m.name.equals("<init>")).toList();
        assertEquals(1, made.size());
        List<String> calls = PutBackHooks1165MixinTest.calls(made.get(0));
        int built = at(calls, "legacyconnector$built");
        assertTrue(calls.contains("defineSynchedData") && calls.contains("post"), calls.toString());
        assertEquals(calls.size() - 1, built, calls.toString());
    }
}
