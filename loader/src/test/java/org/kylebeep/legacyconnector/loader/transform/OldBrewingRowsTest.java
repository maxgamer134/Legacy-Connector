package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Questions about potions in the shapes of Forge 1.9 and 1.10: arrays of stacks, and a registry whose default was water. */
class OldBrewingRowsTest implements Opcodes {
    private static final String MC = "legacyconnector/v1_12_2/net/minecraft", STACK = "L" + MC + "/item/ItemStack;";
    private static final String BREWING = "legacyconnector/v1_12_2/net/minecraftforge/common/brewing/BrewingRecipeRegistry";

    private static String target(LegacyVersion version, String owner, String name, String desc) {
        var m = new MethodNode(ACC_PUBLIC, "m", "()V", null, null);
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, owner, name, desc, false));
        var c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/Stand";
        c.superName = "java/lang/Object";
        c.methods.add(m);
        ForwardRedirects.apply(c, version);
        var call = (MethodInsnNode) m.instructions.getFirst();
        return call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name;
    }

    @Test
    void oldShapesReachTheHelper() {
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2}) {
            assertEquals("Redirects194.canBrew", target(v, BREWING, "canBrew", "([" + STACK + STACK + "[I)Z"), v.id());
            assertEquals("Redirects194.brewPotions", target(v, BREWING, "brewPotions", "([" + STACK + STACK + "[I)V"), v.id());
            assertEquals("Redirects194.potionNamed", target(v, MC + "/potion/PotionType", "getPotionTypeForName", "(Ljava/lang/String;)L" + MC + "/potion/PotionType;"), v.id());
        }
        assertEquals("PotionType.getPotionTypeForName",
                target(LegacyVersion.V1_11_2, MC + "/potion/PotionType", "getPotionTypeForName", "(Ljava/lang/String;)L" + MC + "/potion/PotionType;"));
    }
}
