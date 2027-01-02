package org.kylebeep.legacyconnector.loader.transform.compat;

import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * MOD-SPECIFIC (Tinkers' Construct 1.7.10, Tool Station and Tool Forge): the stations only make 1.7.10's own tool classes. Before they work out or hand
 * over a result, the runtime's {@code compat.tinkers.Tools1122On1710} is asked whether this is a tool of a 1.12.2 add-on; when it says no, which is
 * always the case unless the mod stands in for the 1.12.2 one, the original code runs as it is. The panel beside the result is asked the same way:
 * {@code compat.tinkers.ToolPanel1122} draws it for an add-on's tool, to which the original gives a name and no numbers.
 */
public final class TinkersStationHooks1710 {
    static final String HOOKS = "org/kylebeep/legacyconnector/compat/tinkers/Tools1122On1710";
    static final String STATION = "tconstruct/tools/logic/ToolStationLogic", FORGE = "tconstruct/tools/logic/ToolForgeLogic";
    static final String GUI = "tconstruct/tools/inventory/";
    static final String PANEL = "org/kylebeep/legacyconnector/compat/tinkers/ToolPanel1122", PANEL_OWNER = "tconstruct/tools/gui/ToolStationGuiHelper";

    private TinkersStationHooks1710() {}

    /** @return how many methods were changed */
    public static int apply(ClassNode node, LegacyVersion version) {
        if (version != LegacyVersion.V1_7_10 || !node.name.startsWith("tconstruct/tools/")) return 0;
        String mc = version.linkPrefix() + "net/minecraft/", stack = "L" + mc + "item/ItemStack;", inventory = "L" + mc + "inventory/IInventory;";
        int changed = 0;
        for (MethodNode m : node.methods) {
            InsnList first = new InsnList();
            if ((node.name.equals(STATION) || node.name.equals(FORGE)) && m.name.equals("buildTool") && m.desc.equals("(Ljava/lang/String;)V")) {
                field(first, node.name, "inventory", "[" + stack);
                first.add(new VarInsnNode(Opcodes.ALOAD, 1));
                first.add(new InsnNode(node.name.equals(FORGE) ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
                first.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "build", "([" + stack + "Ljava/lang/String;Z)Z", false));
            } else if ((node.name.equals(GUI + "SlotTool") || node.name.equals(GUI + "SlotToolForge")) && m.name.equals("onCrafting") && m.desc.equals("(" + stack + ")V")) {
                String player = "L" + mc + "entity/player/EntityPlayer;";
                field(first, node.name, "inventory", inventory);
                field(first, node.name, "player", player);
                taken(first, "(" + inventory + player + stack + ")Z");
            } else if ((node.name.equals(GUI + "ToolStationContainer") || node.name.equals(GUI + "ToolForgeContainer")) && m.name.equals("craftTool")
                    && m.desc.equals("(" + stack + ")V")) {
                String player = "L" + mc + "entity/player/InventoryPlayer;";
                field(first, node.name, "logic", "L" + STATION + ";");
                field(first, node.name, "invPlayer", player);
                taken(first, "(" + inventory + player + stack + ")Z");
            } else if (node.name.equals(PANEL_OWNER) && m.name.equals("drawToolStats") && m.desc.equals("(" + stack + "II)V")) {
                first.add(new VarInsnNode(Opcodes.ALOAD, 0));
                first.add(new VarInsnNode(Opcodes.ILOAD, 1));
                first.add(new VarInsnNode(Opcodes.ILOAD, 2));
                first.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PANEL, "draw", "(" + stack + "II)Z", false));
            } else {
                continue;
            }
            LabelNode original = new LabelNode();
            first.add(new JumpInsnNode(Opcodes.IFEQ, original));
            first.add(new InsnNode(Opcodes.RETURN));
            first.add(original);
            AbstractInsnNode old = m.instructions.getFirst();
            while (old != null && old.getOpcode() < 0 && !(old instanceof FrameNode)) old = old.getNext();
            if ((node.version & 0xFFFF) >= Opcodes.V1_6 && !(old instanceof FrameNode)) first.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            m.instructions.insert(first);
            m.maxStack = Math.max(m.maxStack, 3);
            changed++;
        }
        return changed;
    }

    private static void field(InsnList out, String owner, String name, String desc) {
        out.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.add(new FieldInsnNode(Opcodes.GETFIELD, owner, name, desc));
    }

    private static void taken(InsnList out, String desc) {
        out.add(new VarInsnNode(Opcodes.ALOAD, 1));
        out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "taken", desc, false));
    }
}
