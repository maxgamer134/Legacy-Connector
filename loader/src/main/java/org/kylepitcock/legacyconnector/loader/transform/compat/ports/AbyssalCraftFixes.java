package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: AbyssalCraft 1.9.1.x (1.7.10). */
final class AbyssalCraftFixes {
    private static final String P = "com/shinoow/abyssalcraft/common/";
    private static final String HOOKS = "AbyssalCraftHooks";
    /** Holds the first {@code super.attackEntityAsMob} result of a mob that asked twice. */
    private static final String ATTACKED = "lc$portAttacked";

    private AbyssalCraftFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>(List.of(
                PortFix.of(P + "entity/EntitySacthoth", "Sacthoth's immunity lines reach the players near him from the server (1.7.10 printed them on the client only, the explosion line never)", (c, a) -> {
                    MethodNode m = a.method("attackEntityFrom");
                    List<AbstractInsnNode[]> lines = find(m, field(Opcodes.GETFIELD, "isRemote"), op(Opcodes.IFEQ), i -> i instanceof LdcInsnNode l && l.cst instanceof String,
                            call("translateToLocal"), call("SacthothText"));
                    if (lines.size() != 2) return false;
                    String source = org.objectweb.asm.Type.getArgumentTypes(m.desc)[0].getDescriptor();
                    for (AbstractInsnNode[] r : lines) {
                        replace(m, r[0], insn(Opcodes.POP), insn(Opcodes.ICONST_1));
                        remove(m, r[3]);
                        replace(m, r[4], aload(0), aload(1), hook(HOOKS, "sacthothText", "(Ljava/lang/String;Ljava/lang/Object;" + source + ")V"));
                    }
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "items/ItemDreadiumKatana", "The Dreadium Hilt and Katana repair with a Dreadium Crystal (a new stack compared with ==)", (c, a) -> {
                    MethodNode m = a.method("getIsRepairable");
                    AbstractInsnNode[] r = one(m, call("<init>"), op(Opcodes.ALOAD), op(Opcodes.IF_ACMPNE));
                    if (r == null) return false;
                    replace(m, r[2], hook("PortHooks", "sameStack", "(Ljava/lang/Object;Ljava/lang/Object;)Z"),
                            new JumpInsnNode(Opcodes.IFEQ, ((JumpInsnNode) r[2]).label));
                    return true;
                }),
                PortFix.of(P + "items/ItemPortalPlacerDL", "Asorah's Dreaded Gateway Key checks the frame for space (the check asked isRemote on the server)", (c, a) -> {
                    MethodNode m = a.method("onItemUse");
                    List<AbstractInsnNode[]> checks = find(m, op(Opcodes.IF_ACMPEQ), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "isRemote"), op(Opcodes.IFEQ));
                    if (checks.size() != 2) return false;
                    for (AbstractInsnNode[] r : checks) replace(m, r[2], insn(Opcodes.POP), insn(Opcodes.ICONST_1));
                    return true;
                }),
                PortFix.of(P + "blocks/BlockRitualAltar", "Ritual altars drop their material block (the drop looked up the fortune level instead of the metadata)", (c, a) -> {
                    MethodNode m = a.method("getItemDropped");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETSTATIC, "blockMeta"), load(Opcodes.ILOAD, 3));
                    if (r == null) return false;
                    ((VarInsnNode) r[1]).var = 1;
                    return true;
                }),
                PortFix.of(P + "entity/anti/EntityAntiCow", "The Anti-Cow fills the last bucket with Anti-matter too (it gave milk)", (c, a) -> {
                    MethodNode m = a.method("interact");
                    AbstractInsnNode[] milk = one(m, field(Opcodes.GETSTATIC, "milk_bucket"));
                    List<AbstractInsnNode[]> anti = find(m, field(Opcodes.GETSTATIC, "antibucket"));
                    if (milk == null || anti.isEmpty()) return false;
                    FieldInsnNode f = (FieldInsnNode) anti.get(0)[0];
                    replace(m, milk[0], new FieldInsnNode(Opcodes.GETSTATIC, f.owner, f.name, f.desc));
                    return true;
                }),
                PortFix.of(P + "entity/EntityDragonBoss", "Hits on the dragon's main box go to its body, as on LC's vanilla dragon (the box took melee and arrows and ignored them)",
                        (c, a) -> dragonHits(c, a)),
                PortFix.of(P + "entity/EntityDragonMinion", "Hits on the dragon minion's main box go to its body (the box took melee and arrows and ignored them)",
                        (c, a) -> dragonHits(c, a)),
                PortFix.of(P + "entity/EntityLesserDreadbeast", "The Lesser Dreadbeast keeps its melee task (it removed and re-added its tasks every tick; the ranged one never fired)", (c, a) -> {
                    MethodNode m = a.method("setAttackMode", "(Z)V");
                    if (m == null || find(m, call("removeTask")).size() != 2) return false;
                    clear(m);
                    m.instructions.add(insn(Opcodes.RETURN));
                    m.maxStack = 0;
                    return true;
                }),
                PortFix.of(P + "entity/EntityRemnant", "An angry Remnant keeps one target task and drops it when it calms down (it added one per tick and removed a fresh instance)", (c, a) -> {
                    String tasks = a.mc("net/minecraft/entity/ai/EntityAITasks");
                    String base = a.mcDesc("net/minecraft/entity/ai/EntityAIBase");
                    List<AbstractInsnNode[]> adds = new ArrayList<>(), removes = new ArrayList<>();
                    List<MethodNode> addIn = new ArrayList<>(), removeIn = new ArrayList<>();
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, i -> i instanceof MethodInsnNode n && n.name.equals("<init>") && n.owner.endsWith("EntityAINearestAttackableTarget"),
                                callOn("EntityAITasks", "addTask"))) {
                            adds.add(r);
                            addIn.add(m);
                        }
                        for (AbstractInsnNode[] r : find(m, i -> i instanceof MethodInsnNode n && n.name.equals("<init>") && n.owner.endsWith("EntityAINearestAttackableTarget"),
                                callOn("EntityAITasks", "removeTask"))) {
                            removes.add(r);
                            removeIn.add(m);
                        }
                    }
                    if (adds.size() != 2 || removes.size() != 1) return false;
                    for (int k = 0; k < adds.size(); k++) {
                        MethodNode m = addIn.get(k);
                        replace(m, adds.get(k)[1], aload(0), hook(HOOKS, "remnantAddTarget", "(L" + tasks + ";I" + base + "Ljava/lang/Object;)V"));
                        grow(m, 1, 0);
                    }
                    MethodNode m = removeIn.get(0);
                    replace(m, removes.get(0)[1], aload(0), hook(HOOKS, "remnantRemoveTarget", "(L" + tasks + ";" + base + "Ljava/lang/Object;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "entity/EntityDreadguard", "Dreadguards step like zombies (their step sound had the 1.6.4 signature, which 1.7.10 never calls)", (c, a) -> {
                    String block = a.mcDesc("net/minecraft/block/Block");
                    if (a.method("playStepSound", "(IIII)V") == null || a.method("playStepSound", "(III" + block + ")V") != null) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PROTECTED, "playStepSound", "(III" + block + ")V", null, null);
                    m.instructions.add(aload(0));
                    m.instructions.add(iload(1));
                    m.instructions.add(iload(2));
                    m.instructions.add(iload(3));
                    m.instructions.add(insn(Opcodes.ICONST_0));
                    m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, "playStepSound", "(IIII)V", false));
                    m.instructions.add(insn(Opcodes.RETURN));
                    m.maxStack = 5;
                    m.maxLocals = 5;
                    c.methods.add(m);
                    return true;
                }),
                PortFix.of(P + "entity/anti/EntityAntiGhoul", "The Anti-Ghoul's death sound exists (ghoul.normal.death is not in the sounds.json; ghoul.death is)", (c, a) -> {
                    MethodNode m = a.method("getDeathSound");
                    AbstractInsnNode[] r = one(m, ldc("abyssalcraft:ghoul.normal.death"));
                    if (r == null) return false;
                    ((LdcInsnNode) r[0]).cst = "abyssalcraft:ghoul.death";
                    return true;
                }),
                PortFix.of(P + "entity/EntityCoraliumArrow", "The Coralium arrow moves once per tick and plagues on every hit (it ran a second arrow pass that plagued only its own hits)", (c, a) -> {
                    MethodNode m = a.method("onUpdate", "()V");
                    if (m == null) return false;
                    List<AbstractInsnNode> code = code(m);
                    if (code.size() < 3 || code.get(0).getOpcode() != Opcodes.ALOAD || !(code.get(1) instanceof MethodInsnNode sup)
                            || sup.getOpcode() != Opcodes.INVOKESPECIAL || !sup.name.equals("onUpdate") || find(m, call("addPotionEffect")).isEmpty()) return false;
                    clear(m);
                    m.instructions.add(aload(0));
                    m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, sup.owner, "onUpdate", "()V", false));
                    m.instructions.add(hook(HOOKS, "coraliumArrowTick", "()V"));
                    m.instructions.add(insn(Opcodes.RETURN));
                    m.maxStack = 1;
                    m.maxLocals = 1;
                    return true;
                }),
                PortFix.of(P + "blocks/tile/TileEntityCrystallizer", "The Crystallizer's outputs stack only with their own item and up to the stack limit, both of them", (c, a) -> {
                    MethodNode m = a.method("canCrystallize", "()Z");
                    if (m == null) return false;
                    delegate(m, HOOKS, "crystallizerCanRun", "(Ljava/lang/Object;)Z");
                    return true;
                }),
                PortFix.of(P + "inventory/ContainerCrystallizer", "Shift-click in the Crystallizer knows its fourth slot (the second output counted as the player's)",
                        (c, a) -> transfer(a, "crystallizerTransfer")),
                PortFix.of(P + "inventory/ContainerMaterializer", "Shift-click in the Materializer knows its 20 slots (it used the furnace's numbers)",
                        (c, a) -> transfer(a, "materializerTransfer")),
                PortFix.of(P + "inventory/ContainerCrystalBag", "The open Crystal Bag cannot be moved with a number key or the offhand key", (c, a) -> {
                    MethodNode m = a.method("slotClick");
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    if (m == null || !m.desc.equals("(III" + player + ")" + a.mcDesc("net/minecraft/item/ItemStack"))) return false;
                    head(m, iload(1), iload(2), iload(3), aload(4), aload(0), hook(HOOKS, "crystalBagSlot", "(III" + player + "Ljava/lang/Object;)I"),
                            new VarInsnNode(Opcodes.ISTORE, 1));
                    grow(m, 5, 0);
                    return true;
                }),
                PortFix.of(P + "entity/EntityAbyssalZombie", "The Abyssal Zombie's burning-fist bonus applies (it hit twice and the second hit failed on hurt resistance)",
                        (c, a) -> attackOnce(c, a)),
                PortFix.of(P + "entity/EntityDepthsGhoul", "The Depths Ghoul's burning-fist bonus applies (it hit twice and the second hit failed on hurt resistance)",
                        (c, a) -> attackOnce(c, a))));
        for (String odb : new String[] {"entity/EntityODBPrimed", "entity/EntityODBcPrimed"}) {
            all.add(PortFix.of(P + odb, "The ODB fuse is saved as a short (a byte wrapped 200 to -56 and a reloaded ODB went off at once)", (c, a) -> {
                MethodNode w = a.method("writeEntityToNBT"), r = a.method("readEntityFromNBT");
                AbstractInsnNode[] write = one(w, ldc("Fuse"), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "fuse"), op(Opcodes.I2B), call("setByte"));
                AbstractInsnNode[] read = one(r, ldc("Fuse"), call("getByte"));
                if (write == null || read == null) return false;
                replace(w, write[3], insn(Opcodes.I2S));
                MethodInsnNode set = (MethodInsnNode) write[4];
                set.name = "setShort";
                set.desc = "(Ljava/lang/String;S)V";
                MethodInsnNode get = (MethodInsnNode) read[1];
                get.name = "getShort";
                get.desc = "(Ljava/lang/String;)S";
                return true;
            }));
        }
        for (String block : new String[] {"BlockEnergyPedestal", "BlockSacrificialAltar", "BlockTieredEnergyPedestal", "BlockTieredSacrificialAltar",
                "BlockRitualAltar", "BlockRitualPedestal"}) {
            all.add(PortFix.of(P + "blocks/" + block, "Taking the item off with a full inventory drops it (it was deleted)", (c, a) -> {
                MethodNode m = a.method("onBlockActivated");
                List<AbstractInsnNode[]> adds = find(m, call("addItemStackToInventory"), op(Opcodes.POP));
                if (adds.size() != 1) return false;
                MethodInsnNode add = (MethodInsnNode) adds.get(0)[0];
                replace(m, add, hook("PortHooks", "addOrDrop", "(L" + add.owner + ";" + add.desc.substring(1)));
                return true;
            }));
        }
        return all;
    }

    private static void clear(MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
    }

    /** attackEntityFrom (which returned false) hits the body part, so the boss can be hurt while LC has no hit boxes for the parts. */
    private static boolean dragonHits(org.objectweb.asm.tree.ClassNode c, Asm a) {
        MethodNode m = a.method("attackEntityFrom");
        MethodNode part = a.method("attackEntityFromPart");
        List<AbstractInsnNode> code = code(m == null ? new MethodNode() : m);
        if (m == null || part == null || code.size() != 2 || code.get(0).getOpcode() != Opcodes.ICONST_0) return false;
        FieldNode body = c.fields.stream().filter(f -> f.name.equals("dragonPartBody")).findFirst().orElse(null);
        if (body == null) return false;
        clear(m);
        InsnList l = m.instructions;
        l.add(aload(0));
        l.add(aload(0));
        l.add(new FieldInsnNode(Opcodes.GETFIELD, c.name, body.name, body.desc));
        l.add(aload(1));
        l.add(new VarInsnNode(Opcodes.FLOAD, 2));
        l.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, part.name, part.desc, false));
        l.add(insn(Opcodes.IRETURN));
        m.maxStack = 4;
        m.maxLocals = 3;
        return true;
    }

    private static boolean transfer(Asm a, String hookName) {
        MethodNode m = a.method("transferStackInSlot");
        if (m == null) return false;
        delegate(m, HOOKS, hookName, "(Ljava/lang/Object;" + m.desc.substring(1));
        return true;
    }

    /** The second {@code super.attackEntityAsMob(target)} reads the first one's result instead of hitting again. */
    private static boolean attackOnce(org.objectweb.asm.tree.ClassNode c, Asm a) {
        MethodNode m = a.method("attackEntityAsMob");
        List<AbstractInsnNode[]> calls = find(m, op(Opcodes.ALOAD), op(Opcodes.ALOAD), i -> i.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) i).name.equals("attackEntityAsMob"));
        if (calls.size() != 2 || a.hasField(ATTACKED)) return false;
        c.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, ATTACKED, "Z", null, null));
        after(m, calls.get(0)[2], insn(Opcodes.DUP), aload(0), insn(Opcodes.SWAP), new FieldInsnNode(Opcodes.PUTFIELD, c.name, ATTACKED, "Z"));
        AbstractInsnNode[] second = calls.get(1);
        remove(m, second[1]);
        replace(m, second[2], new FieldInsnNode(Opcodes.GETFIELD, c.name, ATTACKED, "Z"));
        grow(m, 2, 0);
        return true;
    }
}
