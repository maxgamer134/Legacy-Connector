package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** What mods of 1.8 to 1.10 save of a mob goes through the helper that notes its kind. */
class SavedMobRowsTest implements Opcodes {
    private static final String OLD = "org/kylebeep/legacyconnector/v1_9_4/bridge/Redirects194";

    private static ClassNode node(MethodNode m) {
        var c = new ClassNode();
        c.version = V1_8;
        c.name = "mod/Travel";
        c.superName = "java/lang/Object";
        c.methods.add(m);
        return c;
    }

    /** Ender Utilities and NotEnoughPets have builds for each of these; the data gave nothing back in 1.8. */
    @Test
    void savedDataInEveryVersionBefore111() {
        String p = "legacyconnector/v1_12_2/net/minecraft", tag = "L" + p + "/nbt/NBTTagCompound;";
        for (LegacyVersion v : new LegacyVersion[] {LegacyVersion.V1_8_9, LegacyVersion.V1_9_4, LegacyVersion.V1_10_2}) {
            for (String owner : new String[] {"Entity", "EntityLivingBase", "EntityLiving"}) {
                for (String back : new String[] {tag, "V"}) {
                    var m = new MethodNode(ACC_PUBLIC, "m", "()V", null, null);
                    m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, p + "/entity/" + owner, "writeToNBT", "(" + tag + ")" + back, false));
                    var c = node(m);
                    assertEquals(1, ForwardRedirects.apply(c, v), v.id());
                    var call = (MethodInsnNode) c.methods.get(0).instructions.getFirst();
                    assertEquals(OLD + (back.equals("V") ? ".writeToNBTOnly" : ".writeToNBT"), call.owner + "." + call.name);
                }
            }
            var m = new MethodNode(ACC_PUBLIC, "m", "()V", null, null);
            m.instructions.add(new MethodInsnNode(INVOKESTATIC, p + "/entity/EntityList", "createEntityFromNBT", "(" + tag + "L" + p + "/world/World;)L" + p + "/entity/Entity;", false));
            assertEquals(1, ForwardRedirects.apply(node(m), v), v.id());
        }
        var tile = new MethodNode(ACC_PUBLIC, "m", "()V", null, null);
        tile.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, p + "/tileentity/TileEntity", "writeToNBT", "(" + tag + ")" + tag, false));
        assertEquals(0, ForwardRedirects.apply(node(tile), LegacyVersion.V1_10_2), "a tile entity is no mob");
        var now = new MethodNode(ACC_PUBLIC, "m", "()V", null, null);
        now.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, p + "/entity/Entity", "writeToNBT", "(" + tag + ")" + tag, false));
        assertEquals(0, ForwardRedirects.apply(node(now), LegacyVersion.V1_11_2), "1.11 has a name for each");
    }
}
