package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** MOD-SPECIFIC FIXES: DragonAPI (Reika, 1.7.10), shared by RotaryCraft, ReactorCraft and the other Reika mods. */
final class DragonAPIFixes {
    private static final String P = "Reika/DragonAPI/";
    private static final String HOOKS = "DragonAPIHooks";

    private DragonAPIFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        all.add(PortFix.of(P + "Auxiliary/DragonAPIEventWatcher", "GRASSMEAL takes one bone meal: the biome foliage grows only where vanilla grass growth cannot (no air above)", (c, a) -> {
            MethodNode m = a.method("doCorrectBiomeFoliage");
            AbstractInsnNode[] r = one(m, call("generate", "(" + a.mcDesc("net/minecraft/world/World") + "Ljava/util/Random;III)Z"));
            if (r == null || r[0].getOpcode() != Opcodes.INVOKEVIRTUAL) return false;
            replace(m, r[0], hook(HOOKS, "grassMeal", "(Ljava/lang/Object;" + a.mcDesc("net/minecraft/world/World") + "Ljava/util/Random;III)Z"));
            return true;
        }));
        all.add(PortFix.of(P + "Auxiliary/DragonAPIEventWatcher", "CTRLCOLLECT fills the 36 main player slots (not the armour slots), keeps the chat and reports on the action bar", (c, a) -> {
            MethodNode m = a.method("collectAll");
            AbstractInsnNode[] clear = one(m, call("clearChat"));
            AbstractInsnNode[] add = one(m, field(Opcodes.GETFIELD, "inventory"), call("addToIInv"));
            AbstractInsnNode[] send = one(m, call("sendStringPacket"));
            AbstractInsnNode[] done = one(m, load(Opcodes.ALOAD, 1), op(Opcodes.ICONST_1), call("setCanceled"));
            if (clear == null || add == null || send == null || done == null) return false;
            MethodInsnNode addCall = (MethodInsnNode) add[1];
            String iinv = a.mcDesc("net/minecraft/inventory/IInventory");
            String stack = a.mcDesc("net/minecraft/item/ItemStack");
            if (!addCall.desc.equals("(" + stack + iinv + ")Z")) return false;
            replace(m, clear[0], insn(Opcodes.POP));
            before(m, addCall, insn(Opcodes.ICONST_0), new IntInsnNode(Opcodes.BIPUSH, 36));
            replace(m, addCall, new MethodInsnNode(Opcodes.INVOKESTATIC, addCall.owner, "addToIInv", "(" + stack + iinv + "II)Z", false));
            replace(m, send[0], hook(HOOKS, "collected", "(Ljava/lang/String;ILjava/lang/String;Ljava/lang/Object;)V"));
            before(m, done[0], aload(1), hook(HOOKS, "collectDone", "(Ljava/lang/Object;)V"));
            grow(m, 2, 0);
            return true;
        }));
        all.add(PortFix.of(P + "Instantiable/Data/BlockStruct/AbstractSearch$FoundPath", "A found path with no path list returns no path (getPath threw a NullPointerException; dragonfixes)", (c, a) -> {
            MethodNode m = a.method("getPath");
            FieldInsnNode path = null;
            for (var f : c.fields) {
                if (f.name.equals("path") && f.desc.equals("Ljava/util/LinkedList;")) path = new FieldInsnNode(Opcodes.GETFIELD, c.name, "path", f.desc);
            }
            if (m == null || path == null || one(m, type(Opcodes.NEW, "java/util/LinkedList")) == null) return false;
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            if (m.localVariables != null) m.localVariables.clear();
            m.instructions.add(aload(0));
            m.instructions.add(path);
            m.instructions.add(hook(HOOKS, "copyPath", "(Ljava/util/LinkedList;)Ljava/util/LinkedList;"));
            m.instructions.add(insn(Opcodes.ARETURN));
            m.maxStack = 1;
            m.maxLocals = 1;
            return true;
        }));
        all.add(PortFix.of(P + "Instantiable/IO/ControlledConfig", "Config keys are the same on every machine (user-specific options got a per-user hash in their key; dragonfixes)", (c, a) -> {
            MethodNode m = a.method("getLabel");
            AbstractInsnNode[] r = one(m, call("isUserSpecific"));
            if (r == null) return false;
            replace(m, r[0], insn(Opcodes.POP), insn(Opcodes.ICONST_0));
            return true;
        }));
        all.add(PortFix.of(P + "Libraries/Java/ReikaJavaLibrary", "The recursion limit is a fixed 1000 (it was measured once by recursing into a StackOverflowError, on whatever thread asked first; dragonfixes)", (c, a) -> {
            MethodNode m = a.method("getMaximumRecursiveDepth", "()I");
            if (m == null || one(m, call("recurse")) == null) return false;
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            if (m.localVariables != null) m.localVariables.clear();
            m.instructions.add(new IntInsnNode(Opcodes.SIPUSH, 1000));
            m.instructions.add(insn(Opcodes.IRETURN));
            m.maxStack = 1;
            m.maxLocals = 0;
            return true;
        }));
        all.add(PortFix.of(P + "Libraries/ReikaEntityHelper", "Machine hits never throw away armour that cannot take damage (maximum damage 0 or the Unbreakable tag counted as broken; BUGS.md #2996)", (c, a) -> {
            MethodNode m = a.method("damageArmorItem");
            AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), call("getItemDamage", "()I"), op(Opcodes.ALOAD), call("getMaxDamage", "()I"), op(Opcodes.IF_ICMPGT));
            if (r == null) return false;
            replace(m, r[1], hook(HOOKS, "armorDamage", "(" + a.mcDesc("net/minecraft/item/ItemStack") + ")I"));
            return true;
        }));
        all.add(PortFix.of(P + "Auxiliary/Trackers/RetroGenController", "A retrogen cache file is rewritten only when chunks were added, in one write (every world save rewrote every file and froze large servers; BUGS.md #3277)", (c, a) -> {
            String world = a.mcDesc("net/minecraft/world/World");
            MethodNode m = a.method("updateFile", "(" + world + "L" + c.name + "$GeneratorEntry;)V");
            if (m == null || one(m, call("writeLinesToFile")) == null || a.method("getFile") == null || a.method("getOrCreateCache") == null) return false;
            delegate(m, HOOKS, "retrogenSave", "(Ljava/lang/Object;" + world + "Ljava/lang/Object;)V");
            return true;
        }));
        for (String owner : new String[] {"Reika/RotaryCraft/Base/BlockBasicMultiTE", "Reika/ReactorCraft/Blocks/BlockReactorTile", "Reika/ChromatiCraft/Base/BlockChromaTile"}) {
            all.add(PortFix.of(owner, "WAILA/Jade bodies leave out the tank lines Jade already shows from the fluid capability (dragonfixes disableWailaPlugins; compat.reika.wailaTankLines=true keeps them)", (c, a) -> {
                MethodNode m = a.method("getWailaBody");
                AbstractInsnNode[] r = one(m, type(Opcodes.INSTANCEOF, "net/minecraftforge/fluids/IFluidHandler"));
                if (r == null) return false;
                after(m, r[0], hook(HOOKS, "wailaTankLines", "(Z)Z"));
                return true;
            }));
        }
        return all;
    }
}
