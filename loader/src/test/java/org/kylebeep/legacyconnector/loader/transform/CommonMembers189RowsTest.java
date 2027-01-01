package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Packet getters, the data watcher and the running tasks of 1.8.9: the rows of forward/1.8.9 on the calls of a jar. */
class CommonMembers189RowsTest {
    private static final String NM = "legacyconnector/v1_12_2/net/minecraft/", BRIDGE = "org/kylebeep/legacyconnector/v1_8_9/bridge/";

    private static String after(AbstractInsnNode insn) {
        ClassNode node = new ClassNode();
        node.name = "my/Mod";
        node.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        m.instructions.add(insn);
        node.methods.add(m);
        Hierarchy h = new Hierarchy(ShimIndex.empty(), null, Map.of(), LegacyVersion.V1_8_9);
        h.addLocal(new ClassInfo("my/Mob", NM + "entity/Entity", List.of(), Opcodes.ACC_PUBLIC));
        ForwardCalls.apply(node, h, LegacyVersion.V1_8_9);
        AbstractInsnNode now = m.instructions.getFirst();
        return now instanceof MethodInsnNode c ? c.getOpcode() + " " + c.owner + "." + c.name + c.desc : now instanceof FieldInsnNode f ? f.owner + "." + f.name + ":" + f.desc : "" + now;
    }

    private static MethodInsnNode call(String owner, String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, NM + owner, name, desc, false);
    }

    @Test
    void aPacketsNumbersAreWhole() {
        String teleport = "network/play/server/SPacketEntityTeleport";
        assertEquals("184 " + BRIDGE + "Packets189.teleportX(L" + NM + teleport + ";)I", after(call(teleport, "getX", "()I")));
        assertEquals("182 " + NM + teleport + ".getX()D", after(call(teleport, "getX", "()D")));
        String object = "network/play/server/SPacketSpawnObject", worn = "network/play/server/SPacketEntityEquipment", sign = "network/play/client/CPacketUpdateSign";
        assertEquals("184 " + BRIDGE + "Packets189.objectX(L" + NM + object + ";)I", after(call(object, "getX", "()I")));
        assertEquals("184 " + BRIDGE + "Packets189.equipmentSlot(L" + NM + worn + ";)I", after(call(worn, "getEquipmentSlot", "()I")));
        String lines = "[L" + NM + "util/text/ITextComponent;";
        assertEquals("184 " + BRIDGE + "Packets189.signLines(L" + NM + sign + ";)" + lines, after(call(sign, "getLines", "()" + lines)));
        assertEquals("184 " + BRIDGE + "Packets189.keepAliveKey(L" + NM + "network/play/client/CPacketKeepAlive;)I",
                after(call("network/play/client/CPacketKeepAlive", "getKey", "()I")));
    }

    @Test
    void thePacketsListsAreOfWatchedObjectsAndStacks() {
        String mob = "network/play/server/SPacketSpawnMob", window = "network/play/server/SPacketWindowItems", stacks = "()[L" + NM + "item/ItemStack;";
        assertEquals("184 " + BRIDGE + "Packets189.watched(L" + NM + mob + ";)Ljava/util/List;", after(call(mob, "getDataManagerEntries", "()Ljava/util/List;")));
        assertEquals("184 " + BRIDGE + "Packets189.itemStacks(L" + NM + window + ";)[L" + NM + "item/ItemStack;", after(call(window, "getItemStacks", stacks)));
        assertEquals("182 " + NM + window + ".getItemStacks()Ljava/util/List;", after(call(window, "getItemStacks", "()Ljava/util/List;")));
    }

    /** Since 1.9 the default is read first; a mod with a decimal default and a whole number in the file got that number in 1.8.9. */
    @Test
    void aSettingsNumberIsReadBeforeItsDefault() {
        String setting = "legacyconnector/v1_12_2/net/minecraftforge/common/config/Property";
        assertEquals("184 " + BRIDGE + "Redirects189.settingNumber(L" + setting + ";)I", after(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, setting, "getInt", "()I", false)));
        assertEquals("184 " + BRIDGE + "Redirects189.settingComment(L" + setting + ";)Ljava/lang/String;", after(new FieldInsnNode(Opcodes.GETFIELD, setting, "comment", "Ljava/lang/String;")));
        assertEquals("182 " + setting + ".getInt(I)I", after(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, setting, "getInt", "(I)I", false)));
    }

    @Test
    void aWatcherAModPutsIntoAnEntity() {
        String watcher = "L" + NM + "entity/DataWatcher;";
        assertEquals("184 " + BRIDGE + "Redirects189.setDataWatcher(L" + NM + "entity/Entity;" + watcher + ")V",
                after(new FieldInsnNode(Opcodes.PUTFIELD, "my/Mob", "dataWatcher", watcher)));
        assertEquals("184 " + BRIDGE + "TaskList189.running(L" + NM + "entity/ai/EntityAITasks;)Ljava/util/List;",
                after(new FieldInsnNode(Opcodes.GETFIELD, NM + "entity/ai/EntityAITasks", "executingTaskEntries", "Ljava/util/List;")));
    }
}
