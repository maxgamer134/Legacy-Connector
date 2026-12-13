package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: The Lord of the Rings Mod, Legacy 36.15 (1.7.10). */
final class LotrFixes {
    private static final String P = "lotr/common/";
    private static final String HOOKS = "LotrHooks";

    private LotrFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "LOTREventHandler", "Vanilla leather armour keeps the Near Harad sun off, as LOTR's leather does (the check read the Forge crafting material, which vanilla leather has not)", (c, a) -> {
                    String material = a.mc("net/minecraft/item/ItemArmor$ArmorMaterial");
                    List<MethodNode> in = new ArrayList<>();
                    List<AbstractInsnNode[]> reads = new ArrayList<>();
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, field(Opcodes.GETFIELD, "customCraftingMaterial"), field(Opcodes.GETSTATIC, "leather"))) {
                            in.add(m);
                            reads.add(r);
                        }
                    }
                    if (reads.size() != 1) return false;
                    replace(in.get(0), reads.get(0)[0], new MethodInsnNode(Opcodes.INVOKEVIRTUAL, material, "getBaseItemForRepair", "()" + a.mcDesc("net/minecraft/item/Item"), false));
                    return true;
                }),
                PortFix.of(P + "LOTREventHandler", "When a player kills an NPC, its friends within 8 blocks say so (the squared distance was compared with 8: only 2.8 blocks)", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode[] found = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, call("getDistanceSqToEntity"), op(Opcodes.DLOAD), op(Opcodes.DCMPG), op(Opcodes.IFGE))) {
                            if (found != null) return false;
                            in = m;
                            found = r;
                        }
                    }
                    if (found == null || find(in, ldc("speech")).size() + find(in, call("sendSpeechBank")).size() == 0) return false;
                    after(in, found[1], new VarInsnNode(Opcodes.DLOAD, ((VarInsnNode) found[1]).var), insn(Opcodes.DMUL));
                    grow(in, 2, 0);
                    return true;
                }),
                PortFix.of(P + "world/structure2/LOTRWorldGenGondorSmithy", "Gondor smithies no longer change block metadata near 0, 0 (building coordinates were passed as world coordinates)", (c, a) -> {
                    MethodNode in = null;
                    List<AbstractInsnNode[]> writes = null;
                    for (MethodNode m : c.methods) {
                        List<AbstractInsnNode[]> r = find(m, load(Opcodes.ALOAD, 1), any(), any(), any(), any(), any(), call("setBlockMetadataWithNotify"), op(Opcodes.POP));
                        if (r.isEmpty()) continue;
                        if (in != null) return false;
                        in = m;
                        writes = r;
                    }
                    if (in == null || writes.size() != 4) return false;
                    for (AbstractInsnNode[] w : writes) {
                        for (int k = 1; k <= 5; k++) if (intValue(w[k]) == null) return false;
                    }
                    for (AbstractInsnNode[] w : writes) {
                        replace(in, w[6], insn(Opcodes.POP2), insn(Opcodes.POP2), insn(Opcodes.POP), insn(Opcodes.POP));
                        remove(in, w[7]);
                    }
                    return true;
                }),
                PortFix.of(P + "world/map/LOTRWorldGenIsengardWalls", "Isengard's walls get their ladders (the ladder column's dz was measured from centreX)", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode[] found = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, op(Opcodes.ILOAD), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "centreX"), op(Opcodes.ISUB), op(Opcodes.ISTORE),
                                op(Opcodes.ILOAD), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "centreX"), op(Opcodes.ISUB), op(Opcodes.ISTORE))) {
                            if (found != null) return false;
                            in = m;
                            found = r;
                        }
                    }
                    if (found == null || !a.hasField("centreZ")) return false;
                    ((FieldInsnNode) found[7]).name = "centreZ";
                    return true;
                }),
                PortFix.of(P + "network/LOTRPacketEditNPCRespawner$Handler", "Only a creative player's packet can destroy an NPC respawner (its edit was already creative-only)", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode[] destroy = null, creative = null;
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] d = one(m, field(Opcodes.GETFIELD, "destroy"), op(Opcodes.IFEQ));
                        AbstractInsnNode[] cr = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "capabilities"), field(Opcodes.GETFIELD, "isCreativeMode"));
                        if (d == null || cr == null) continue;
                        if (in != null) return false;
                        in = m;
                        destroy = d;
                        creative = cr;
                    }
                    if (in == null) return false;
                    after(in, destroy[0], aload(((VarInsnNode) creative[0]).var),
                            hook(HOOKS, "respawnerDestroy", "(Z" + a.mcDesc("net/minecraft/entity/player/EntityPlayer") + ")Z"));
                    grow(in, 1, 0);
                    return true;
                }),
                PortFix.of("lotr/client/gui/LOTRGuiNPCRespawner", "A mistyped NPC respawner class keeps the old one (1.7.10 cleared it)", (c, a) -> {
                    MethodNode m = a.method("sendSpawnerData");
                    if (m == null) return false;
                    List<AbstractInsnNode[]> sets = find(m, call("getClassFromString"), op(Opcodes.ASTORE), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "theSpawner"), op(Opcodes.ALOAD),
                            i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTFIELD && f.name.startsWith("spawnClass"));
                    if (sets.size() != 2) return false;
                    for (AbstractInsnNode[] s : sets) {
                        FieldInsnNode f = (FieldInsnNode) s[5];
                        replace(m, f, cst(f.name), hook(HOOKS, "respawnerClass", "(Ljava/lang/Object;Ljava/lang/Class;Ljava/lang/String;)V"));
                    }
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "network/LOTRPacketMobSpawner$Handler", "Only a creative player within reach can edit a LOTR mob spawner (the packet trusted any client)", (c, a) -> {
                    String world = a.mc("net/minecraft/world/World");
                    String context = a.mc("cpw/mods/fml/common/network/simpleimpl/MessageContext");
                    MethodNode in = null;
                    AbstractInsnNode[] get = null;
                    for (MethodNode m : c.methods) {
                        if (!m.desc.contains("L" + context + ";") || m.desc.contains("simpleimpl/IMessage;L")) continue;
                        AbstractInsnNode[] g = one(m, callOn("World", "getTileEntity"));
                        if (g == null) continue;
                        if (in != null) return false;
                        in = m;
                        get = g;
                    }
                    if (in == null) return false;
                    int ctx = 0;
                    for (org.objectweb.asm.Type t : org.objectweb.asm.Type.getArgumentTypes(in.desc)) {
                        if (t.getInternalName().equals(context)) break;
                        ctx += t.getSize();
                    }
                    if ((in.access & Opcodes.ACC_STATIC) == 0) ctx++;
                    MethodInsnNode n = (MethodInsnNode) get[0];
                    replace(in, n, aload(ctx), hook(HOOKS, "spawnerToEdit", "(L" + world + ";IIIL" + context + ";)" + n.desc.substring(n.desc.indexOf(')') + 1)));
                    grow(in, 1, 0);
                    return true;
                }),
                PortFix.of(P + "command/LOTRCommandInvasion", "/lotr_invasion prints its coordinates (doubles in a %d message failed to format); they are whole numbers", (c, a) -> {
                    MethodNode m = a.method("processCommand");
                    if (m == null) return false;
                    List<AbstractInsnNode[]> boxes = find(m, call("valueOf", "(D)Ljava/lang/Double;"));
                    if (boxes.size() != 3 || find(m, ldc("commands.lotr.invasion.start")).size() != 1) return false;
                    for (AbstractInsnNode[] b : boxes) {
                        replace(m, b[0], new MethodInsnNode(Opcodes.INVOKESTATIC, a.mc("net/minecraft/util/MathHelper"), "floor_double", "(D)I", false),
                                new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false));
                    }
                    return true;
                }),
                PortFix.of(P + "entity/npc/LOTREntityBreeInnkeeper", "Bree innkeepers drop a Bree drink (they dropped a Bree food given a strength)", (c, a) -> breeDrink(c, a)),
                PortFix.of(P + "entity/npc/LOTREntityBreeHobbitInnkeeper", "Bree hobbit innkeepers drop a Bree drink (they dropped a Bree food given a strength)", (c, a) -> breeDrink(c, a)),
                PortFix.of(P + "entity/npc/LOTREntityMallornEnt$LeafHealInfo", "A reloaded Mallorn Ent keeps healing (the heal time was saved as Time and read as healTime)", (c, a) -> {
                    MethodNode read = a.method("readFromNBT");
                    MethodNode write = a.method("writeToNBT");
                    if (read == null || write == null || one(write, ldc("Time")) == null) return false;
                    AbstractInsnNode[] r = one(read, ldc("healTime"));
                    if (r == null) return false;
                    ((LdcInsnNode) r[0]).cst = "Time";
                    return true;
                }),
                PortFix.of(P + "entity/npc/LOTREntityMarshWraith", "Marsh wraiths die to /kill (only bane weapons hurt them, so /kill left them standing)", (c, a) -> {
                    String source = a.mcDesc("net/minecraft/util/DamageSource");
                    MethodNode m = a.method("attackEntityFrom", "(" + source + "F)Z");
                    if (m == null) return false;
                    List<AbstractInsnNode> code = code(m);
                    if (code.size() < 2 || code.get(0).getOpcode() != Opcodes.ICONST_0 || code.get(1).getOpcode() != Opcodes.ISTORE) return false;
                    replace(m, code.get(0), aload(1), hook(HOOKS, "wraithKilled", "(" + source + ")Z"));
                    return true;
                }),
                PortFix.of("lotr/client/render/entity/LOTRRenderSaruman", "Saruman's twitch alternates every 60 ticks (it flipped on every frame drawn in such a tick)", (c, a) -> {
                    MethodNode m = a.method("preRenderCallback");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), field(Opcodes.GETFIELD, "twitch"), op(Opcodes.IFEQ));
                    if (r == null) return false;
                    replace(m, r[0], aload(1));
                    replace(m, r[1], hook(HOOKS, "sarumanTwitch", "(" + a.mcDesc("net/minecraft/entity/Entity") + ")Z"));
                    return true;
                }),
                PortFix.of(P + "block/LOTRBlockChest", "Chests keep the facing a structure gave them (onBlockAdded turned every new chest toward open air; a placed chest still faces the player)", (c, a) -> {
                    MethodNode m = a.method("onBlockAdded");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), load(Opcodes.ALOAD, 1), load(Opcodes.ILOAD, 2), load(Opcodes.ILOAD, 3), load(Opcodes.ILOAD, 4),
                            call("setDefaultDirection"));
                    if (r == null || a.method("onBlockPlacedBy") == null) return false;
                    for (int k = 0; k < 5; k++) remove(m, r[k]);
                    remove(m, r[5]);
                    return true;
                }),
                PortFix.of(P + "tileentity/LOTRTileEntityKebabStand", "The kebab stand leaves a fuel's container (a lava bucket left nothing; now the empty bucket, as in a furnace)", (c, a) -> {
                    MethodNode m = a.method("takeFuelFromBelow");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "stackSize"), op(Opcodes.IFGT), op(Opcodes.ALOAD), op(Opcodes.ILOAD), op(Opcodes.ACONST_NULL),
                            call("setInventorySlotContents"));
                    if (r == null) return false;
                    String stack = a.mcDesc("net/minecraft/item/ItemStack");
                    replace(m, r[5], aload(((VarInsnNode) r[0]).var), hook("PortHooks", "containerLeft", "(" + stack + ")" + stack));
                    return true;
                }),
                PortFix.of(P + "block/LOTRBlockMudGrass", "Mud grass in the dark decays to mud, and bone meal on it walks across mud grass too (1.7.10 ran vanilla grass's tick and walk: vanilla dirt, one tuft)", (c, a) -> {
                    String block = a.mcDesc("net/minecraft/block/Block");
                    String grass = a.mcDesc("net/minecraft/block/BlockGrass");
                    String world = a.mcDesc("net/minecraft/world/World");
                    MethodNode tick = a.method("updateTick");
                    MethodNode grow = a.method("fertilize");
                    if (tick == null || grow == null) return false;
                    AbstractInsnNode[] t = one(tick, callOn("BlockGrass", "updateTick"));
                    AbstractInsnNode[] g = one(grow, callOn("BlockGrass", "fertilize"));
                    AbstractInsnNode[] mud = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC && f.name.equals("mud") && f.desc.equals(block))) {
                            mud = r;
                        }
                    }
                    if (t == null || g == null || mud == null) return false;
                    FieldInsnNode mf = (FieldInsnNode) mud[0];
                    replace(tick, t[0], new FieldInsnNode(Opcodes.GETSTATIC, mf.owner, mf.name, mf.desc),
                            hook(HOOKS, "mudGrassTick", "(" + grass + world + "IIILjava/util/Random;" + block + ")V"));
                    replace(grow, g[0], aload(0), hook(HOOKS, "mudGrassFertilize", "(" + grass + world + "Ljava/util/Random;III" + block + ")V"));
                    grow(tick, 1, 0);
                    grow(grow, 1, 0);
                    return true;
                }),
                PortFix.of("lotr/client/render/entity/LOTRRenderBird", "A perched bird's stolen item stays at its beak (the head's tilt swung it back over the bird's shoulders)", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode[] found = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, field(Opcodes.GETFIELD, "head"), ldc(0.0625F), callOn("ModelRenderer", "postRender"))) {
                            if (found != null) return false;
                            in = m;
                            found = r;
                        }
                    }
                    if (found == null || find(in, call("getStolenItem")).isEmpty()) return false;
                    replace(in, found[2], hook(HOOKS, "birdHeadPivot", "(" + a.mcDesc("net/minecraft/client/model/ModelRenderer") + "F)V"));
                    return true;
                }),
                PortFix.of("lotr/client/render/LOTRRenderBlocks", "The command table item is drawn at half size (its two-block-wide top spilled over the next slots)", (c, a) -> {
                    MethodNode m = a.method("renderInvCommandTable");
                    if (m == null) return false;
                    head(m, hook(HOOKS, "commandTableItemStart", "()V"));
                    if (beforeReturns(m, () -> new AbstractInsnNode[] {hook(HOOKS, "commandTableItemEnd", "()V")}) != 1) return false;
                    return true;
                }),
                PortFix.of(P + "item/LOTRWeaponStats", "LOTR melee weapons use 1.21's attack cooldown: speed 1.6 x the LOTR speed factor, reach from the reach factor, damage 1 less as 1.9 did to swords (compat.lotr.modernCombat; LOTR's own cooldown and reach do not run under Legacy Connector)", (c, a) -> {
                    MethodNode m = a.method("<clinit>");
                    if (m == null || a.method("isMeleeWeapon") == null || a.method("getMeleeSpeed") == null || a.method("getMeleeReachFactor") == null) return false;
                    if (beforeReturns(m, () -> new AbstractInsnNode[] {new LdcInsnNode(org.objectweb.asm.Type.getObjectType(c.name)),
                            hook("LotrCombat", "install", "(Ljava/lang/Class;)V")}) != 1) return false;
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of("lotr/client/LOTRAttackTiming", "With 1.21's attack cooldown (compat.lotr.modernCombat), LOTR's own client attack timer is off: it swallowed attack clicks, drew its own meter over the vanilla one and slowed the player's swing", (c, a) -> {
                    MethodNode m = a.method("doAttackTiming");
                    if (m == null) return false;
                    // "if (mc.thePlayer == null) reset(); else { ...timing... }": with modern combat the player reads as null, so LOTR resets its timer
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "thePlayer"), op(Opcodes.IFNONNULL));
                    if (r == null || find(m, call("reset")).isEmpty()) return false;
                    after(m, r[0], hook("LotrCombat", "attackTimingPlayer", "(Ljava/lang/Object;)Ljava/lang/Object;"));
                    return true;
                }));
    }

    /** The drop method (dropFewItems, dropHobbitItems): the "drink" (the last Bree food roll, given a strength) is a Bree drink. */
    private static boolean breeDrink(org.objectweb.asm.tree.ClassNode c, Asm a) {
        AbstractInsnNode drink = null;
        for (MethodNode m : c.methods) {
            List<AbstractInsnNode[]> foods = find(m, i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC && f.name.equals("BREE") && f.owner.endsWith("LOTRFoods"));
            List<AbstractInsnNode[]> strength = find(m, i -> i instanceof MethodInsnNode n && n.name.equals("<init>") && n.owner.endsWith("item/ItemStack") && n.desc.endsWith("II)V"));
            if (foods.isEmpty()) continue;
            if (drink != null || foods.size() != 2 || strength.size() != 1) return false;
            drink = foods.get(1)[0];
        }
        if (drink == null) return false;
        ((FieldInsnNode) drink).name = "BREE_DRINK";
        return true;
    }
}
