package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** MOD-SPECIFIC FIXES: Artifice 1.1.x (1.7.10). */
final class ArtificeFixes {
    private static final String P = "shukaro/artifice/";

    private ArtificeFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "block/functional/ItemBlockAttunedRedstone", "A named attuned receiver's tooltip reads its language entry (the key was misspelt, so the raw key showed)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] r = one(m, ldc("tooltip.artifice.attunedreciever"));
                        if (r == null) continue;
                        replace(m, r[0], new LdcInsnNode("tooltip.artifice.attunedreceiver"));
                        return true;
                    }
                    return false;
                }),
                PortFix.of(P + "block/decorative/ItemBlockSlabArtifice", "Paver and antipaver slabs show their \"connected\" tooltip (they were looked up by unlocalized name in a table keyed by registry name)", (c, a) -> {
                    MethodNode m = a.method("addInformation");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), i -> i instanceof MethodInsnNode mi && mi.name.equals("getUnlocalizedName") && mi.desc.equals("()Ljava/lang/String;"),
                            op(Opcodes.ALOAD), i -> i instanceof MethodInsnNode mi && mi.desc.equals("()I"), i -> i instanceof MethodInsnNode mi && mi.name.equals("<init>") && mi.owner.endsWith("/NameMetaPair")
                                    && mi.desc.equals("(Ljava/lang/String;I)V"));
                    if (r == null) return false;
                    MethodInsnNode name = (MethodInsnNode) r[1];
                    MethodInsnNode init = (MethodInsnNode) r[4];
                    String item = a.mcDesc("net/minecraft/item/Item");
                    replace(m, name, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, name.owner, "getItem", "()" + item, false));
                    replace(m, init, new MethodInsnNode(Opcodes.INVOKESPECIAL, init.owner, "<init>", "(" + item + "I)V", false));
                    return true;
                }),
                PortFix.of(P + "block/world/BlockNiter", "A niter block drops itself wherever its drops are asked (getDrops read the world's metadata, gone after removal: sand and niter)", (c, a) -> {
                    MethodNode m = a.method("getDrops");
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 1), load(Opcodes.ILOAD, 2), load(Opcodes.ILOAD, 3), load(Opcodes.ILOAD, 4), call("getBlockMetadata"));
                    if (r == null || !m.desc.endsWith("IIIII)Ljava/util/ArrayList;")) return false;
                    remove(m, r[0], r[1], r[2], r[3]);
                    replace(m, r[4], iload(5));
                    return true;
                }),
                PortFix.of(P + "block/world/BlockSulfur", "A sulfur block mined with Silk Touch gives the sulfur block (the stacked block ignored the metadata and gave the ore)", (c, a) -> {
                    MethodNode m = a.method("createStackedBlock", "(I)" + a.mcDesc("net/minecraft/item/ItemStack"));
                    String block = a.mcDesc("net/minecraft/block/Block");
                    AbstractInsnNode[] r = one(m, op(Opcodes.GETSTATIC), i -> i instanceof MethodInsnNode mi && mi.name.equals("<init>") && mi.desc.equals("(" + block + ")V"));
                    if (r == null) return false;
                    MethodInsnNode init = (MethodInsnNode) r[1];
                    replace(m, init, insn(Opcodes.ICONST_1), iload(1), new MethodInsnNode(Opcodes.INVOKESPECIAL, init.owner, "<init>", "(" + block + "II)V", false));
                    grow(m, 2, 0);
                    return true;
                }));
    }
}
