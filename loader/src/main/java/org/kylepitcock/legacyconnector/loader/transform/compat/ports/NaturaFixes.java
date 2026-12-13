package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** MOD-SPECIFIC FIXES: Natura 2.2.x (1.7.10). */
final class NaturaFixes {
    private static final String P = "mods/natura/";
    private static final String HOOKS = "NaturaHooks";

    private NaturaFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "items/BoneBag", "The bone bag uses one bag per use (it took another for every grass block it fertilised)", (c, a) -> {
                    MethodNode m = a.method("applyBonemeal");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.DUP), field(Opcodes.GETFIELD, "stackSize"), op(Opcodes.ICONST_1),
                            op(Opcodes.ISUB), field(Opcodes.PUTFIELD, "stackSize"));
                    if (r == null) return false;
                    remove(m, r);
                    return true;
                }),
                PortFix.of(P + "entity/NitroCreeper", "Nitro creepers save their fuse under their own key (a reloaded one got the vanilla creeper's fuse)", (c, a) -> {
                    int n = 0;
                    for (String name : new String[] {"writeEntityToNBT", "readEntityFromNBT"}) {
                        MethodNode m = a.method(name);
                        if (m == null) continue;
                        for (AbstractInsnNode[] r : find(m, ldc("Fuse"))) {
                            ((LdcInsnNode) r[0]).cst = "NitroFuse";
                            n++;
                        }
                    }
                    return n >= 2;
                }),
                PortFix.of(P + "blocks/GrassBlock", "Topiary, blue and autumn grass drop their own kind (every kind dropped the first)", (c, a) -> {
                    if (a.method("damageDropped", "(I)I") != null) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "damageDropped", "(I)I", null, null);
                    m.instructions.add(iload(1));
                    m.instructions.add(insn(Opcodes.IRETURN));
                    m.maxStack = 1;
                    m.maxLocals = 2;
                    c.methods.add(m);
                    return true;
                }),
                PortFix.of(P + "blocks/tech/RespawnObelisk", "The obelisk's message has its space back (\"PlayerSpawn point set!\")", (c, a) -> {
                    int n = 0;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, ldc("Spawn point set!"))) {
                            ((LdcInsnNode) r[0]).cst = " Spawn point set!";
                            n++;
                        }
                    }
                    return n > 0;
                }),
                PortFix.of(P + "entity/HeatscarSpider", "Heatscar spiders release their babies only when they die (also when they despawned)", (c, a) -> {
                    MethodNode m = a.method("setDead", "()V");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "worldObj"), field(Opcodes.GETFIELD, "isRemote"));
                    if (r == null) return false;
                    replace(m, r[1], aload(0), hook(HOOKS, "skipDeathSpawn", "(" + a.mcDesc("net/minecraft/world/World") + "Ljava/lang/Object;)Z"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "items/tools/NaturaKama", "The kama cuts every leaves block fast (only the first vanilla leaves block counted)", (c, a) -> {
                    MethodNode m = a.method("getStrVsBlock");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETSTATIC, "leaves"), op(Opcodes.IF_ACMPEQ));
                    if (r == null) return false;
                    replace(m, r[1], hook(HOOKS, "isLeaves", "(Ljava/lang/Object;)Z"));
                    replace(m, r[2], new JumpInsnNode(Opcodes.IFNE, ((JumpInsnNode) r[2]).label));
                    return true;
                }),
                PortFix.of(P + "entity/ImpEntity", "Imps breed with glowshroom stews only (the fusewood-bowl mushroom stew also counted)", (c, a) -> {
                    MethodNode m = a.method("isBreedingItem");
                    AbstractInsnNode[] r = one(m, call("getItemDamage"), intConst(13), op(Opcodes.IF_ICMPLT));
                    if (r == null) return false;
                    replace(m, r[1], new IntInsnNode(Opcodes.BIPUSH, 14)); // stews are bowl + 14 * kind: 14.. are glowshroom
                    return true;
                }),
                PortFix.of(P + "common/PHNatura", "The 'drop barley/cotton seeds from grass' options each drive their own seed (the labels were swapped)", (c, a) -> {
                    LdcInsnNode cotton = null, barley = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, ldc("Drop cotton seeds from grass"))) cotton = (LdcInsnNode) r[0];
                        for (AbstractInsnNode[] r : find(m, ldc("Drop barley seeds from grass"))) barley = (LdcInsnNode) r[0];
                    }
                    if (cotton == null || barley == null) return false;
                    // only when each label is followed by the other seed's field, as in 2.2.0.1
                    if (!storesTo(cotton, "dropBarley") || !storesTo(barley, "dropCotton")) return false;
                    cotton.cst = "Drop barley seeds from grass";
                    barley.cst = "Drop cotton seeds from grass";
                    return true;
                }),
                PortFix.of(P + "worldgen/BaseCloudWorldgen", "Medium dark clouds are dark (a typo generated a white cloud)", (c, a) -> {
                    MethodNode m = a.method("generate");
                    if (m == null || !a.hasField("mediumdarkcloud")) return false;
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "smalldarkcloud"));
                    if (r == null) return false;
                    for (AbstractInsnNode i = r[0]; i != null; i = i.getNext()) {
                        if (!(i instanceof FieldInsnNode f) || f.getOpcode() != Opcodes.GETFIELD) continue;
                        if (f.name.equals("largedarkcloud")) return false;
                        if (f.name.equals("mediumcloud")) {
                            f.name = "mediumdarkcloud";
                            return true;
                        }
                    }
                    return false;
                }),
                PortFix.of(P + "common/NContent", "Mushroom stew in Natura bowls takes a red mushroom (it asked for a red mushroom block)", (c, a) -> {
                    FieldInsnNode block = null, mushroom = null;
                    MethodNode in = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, field(Opcodes.GETSTATIC, "red_mushroom_block"))) {
                            if (block != null) return false;
                            block = (FieldInsnNode) r[0];
                            in = m;
                        }
                        for (AbstractInsnNode[] r : find(m, field(Opcodes.GETSTATIC, "red_mushroom"))) mushroom = (FieldInsnNode) r[0];
                    }
                    if (block == null || mushroom == null || !block.owner.equals(mushroom.owner)) return false;
                    // the stew recipe: brown mushroom, then the red one, in the same shapeless recipe
                    AbstractInsnNode[] r = one(in, field(Opcodes.GETSTATIC, "brown_mushroom"), any(), any(), any(), any(), any(), any(),
                            field(Opcodes.GETSTATIC, "red_mushroom_block"));
                    if (r == null) return false;
                    replace(in, r[7], new FieldInsnNode(Opcodes.GETSTATIC, mushroom.owner, mushroom.name, mushroom.desc));
                    return true;
                }),
                PortFix.of(P + "gui/NGuiHandler", "A Natura workbench's crafting screen knows where its workbench is (it had no position, so it never closed)", (c, a) -> {
                    MethodNode m = a.method("getServerGuiElement");
                    AbstractInsnNode[] r = one(m, i -> i.getOpcode() == Opcodes.INVOKESPECIAL && i instanceof MethodInsnNode mi
                            && mi.owner.equals(P + "gui/WorkbenchContainer") && mi.name.equals("<init>"), op(Opcodes.ARETURN));
                    if (r == null || !m.desc.endsWith("III)Ljava/lang/Object;")) return false;
                    String world = a.mcDesc("net/minecraft/world/World");
                    if (!m.desc.contains(world + "III)")) return false;
                    int worldVar = (m.access & Opcodes.ACC_STATIC) != 0 ? 2 : 3; // (int id, EntityPlayer, World, x, y, z)
                    after(m, r[0], iload(worldVar + 1), iload(worldVar + 2), iload(worldVar + 3), aload(worldVar),
                            hook(HOOKS, "workbenchAt", "(Ljava/lang/Object;III" + world + ")Ljava/lang/Object;"));
                    grow(m, 4, 0);
                    return true;
                }),
                PortFix.of(P + "gui/WorkbenchContainer", "A Natura workbench's crafting screen closes like vanilla's (workbench gone or more than 8 blocks away; it stayed usable anywhere)", (c, a) -> {
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    MethodNode m = a.method("canInteractWith", "(" + player + ")Z");
                    List<AbstractInsnNode> code = m == null ? List.of() : code(m);
                    if (code.size() != 2 || code.get(0).getOpcode() != Opcodes.ICONST_1 || code.get(1).getOpcode() != Opcodes.IRETURN) return false;
                    delegate(m, HOOKS, "workbenchUsable", "(Ljava/lang/Object;" + player + ")Z");
                    return true;
                }),
                PortFix.of(P + "Natura", "Cows and sheep follow barley only (every Natura plant item tempted them: flour, cotton, sulfur, string...)", (c, a) -> {
                    MethodNode m = a.method("spawnEvent");
                    AbstractInsnNode[] r = one(m, type(Opcodes.NEW, "/entity/ai/EntityAITempt"), op(Opcodes.DUP), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "entity"),
                            type(Opcodes.CHECKCAST, "/entity/EntityCreature"), op(Opcodes.LDC), field(Opcodes.GETSTATIC, "plantItem"), op(Opcodes.ICONST_0),
                            i -> i.getOpcode() == Opcodes.INVOKESPECIAL && i instanceof MethodInsnNode mi && mi.owner.endsWith("/entity/ai/EntityAITempt"),
                            call("addTask"));
                    if (r == null) return false;
                    MethodInsnNode init = (MethodInsnNode) r[8];
                    MethodInsnNode addTask = (MethodInsnNode) r[9];
                    org.objectweb.asm.Type[] taskArgs = org.objectweb.asm.Type.getArgumentTypes(addTask.desc); // (int priority, EntityAIBase task)
                    if (taskArgs.length != 2) return false;
                    String base = taskArgs[1].getDescriptor();
                    remove(m, r[0], r[1]);
                    replace(m, init, hook(HOOKS, "barleyTempt", init.desc.substring(0, init.desc.indexOf(')') + 1) + base));
                    return true;
                }),
                PortFix.of(P + "blocks/trees/NSaplingBlock", "A redwood grows only from its grove: 40 redwood saplings in the 7x7 around it, all used up (one sapling or bone meal grew a whole redwood, and a ripe grove lost its saplings without growing)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    String block = a.mcDesc("net/minecraft/block/Block");
                    MethodNode grow = a.method("growTree", "(" + world + "IIILjava/util/Random;)V");
                    MethodNode tick = a.method("updateTick", "(" + world + "IIILjava/util/Random;)V");
                    // the grove's own clearing (setBlock(x, y, z, air, 0, 4) before it grows the marked sapling): the tree's grove check clears instead
                    AbstractInsnNode[] r = one(tick, field(Opcodes.GETSTATIC, "air"), op(Opcodes.ICONST_0), op(Opcodes.ICONST_4),
                            call("setBlock", "(III" + block + "II)Z"), op(Opcodes.POP));
                    if (grow == null || r == null || find(grow, i -> i instanceof MethodInsnNode mi && mi.owner.endsWith("RedwoodTreeGen")).isEmpty()) return false;
                    replace(tick, r[3], hook(HOOKS, "keepGroveSapling", "(" + world + "III" + block + "II)Z"));
                    return Wrap.method(c, grow, HOOKS, "growSapling", "(Ljava/lang/Object;" + world + "IIILjava/util/Random;)V", false);
                }),
                PortFix.of(P + "worldgen/WhiteTreeGen", "Ghostwood generates in the Nether and its saplings grow on Nether soil (it looked for grass or dirt, so it never did)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    MethodNode ground = a.method("findGround", "(" + world + "III)I");
                    MethodNode valid = a.method("validTreeLocation", "()Z");
                    AbstractInsnNode[] r = one(valid, field(Opcodes.GETSTATIC, "UP"), field(Opcodes.GETSTATIC, "sapling"), op(Opcodes.CHECKCAST), call("canSustainPlant"));
                    if (ground == null || r == null || (ground.access & Opcodes.ACC_STATIC) != 0) return false;
                    MethodInsnNode sustain = (MethodInsnNode) r[3];
                    replace(valid, sustain, hook(HOOKS, "netherSoil", receiverFirst(sustain, "")));
                    delegate(ground, HOOKS, "ghostwoodGround", "(Ljava/lang/Object;" + world + "III)I");
                    return true;
                }),
                saplingSoil("DarkwoodGen", "darkwood"),
                saplingSoil("FusewoodGen", "fusewood"),
                PortFix.of(P + "blocks/trees/SaguaroBlock", "Saguaro fruit stays while its trunk does (fruit over air fell off at the next neighbour update)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    MethodNode m = a.method("canBlockStay", "(" + world + "III)Z");
                    // 1.7.10: saguaro, sand or nothing under it
                    if (one(m, field(Opcodes.GETSTATIC, "sand")) == null || code(m).size() > 32) return false;
                    delegate(m, HOOKS, "saguaroStays", "(Ljava/lang/Object;" + world + "III)Z");
                    return true;
                }),
                PortFix.of(P + "blocks/tech/BlazeRailPowered", "Blaze rails: the powered rail's push off a wall runs along the rail (it pushed sideways, doing nothing) and the blaze activator rail activates carts (it never did)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    String cart = a.mcDesc("net/minecraft/entity/item/EntityMinecart");
                    MethodNode m = a.method("onMinecartPass", "(" + world + cart + "III)V");
                    if (m == null || !a.hasField("activator") || find(m, call("isNormalCube")).size() != 4) return false;
                    delegate(m, HOOKS, "blazeRailPass", "(Ljava/lang/Object;" + world + cart + "III)V");
                    return true;
                }));
    }

    /** DarkwoodGen / FusewoodGen: a sapling (not worldgen) grows on soul sand and tainted soil too, where it can be planted. */
    private static PortFix saplingSoil(String gen, String wood) {
        return PortFix.of(P + "worldgen/" + gen, "A " + wood + " sapling grows on soul sand and tainted soil, where it can be planted (it never grew there)", (c, a) -> {
            MethodNode m = a.method("generate");
            if (m == null || !a.hasField("seekGround")) return false;
            AbstractInsnNode[] r = one(m, field(Opcodes.GETSTATIC, "UP"), field(Opcodes.GETSTATIC, "floraSapling"), call("canSustainPlant"));
            if (r == null) return false;
            MethodInsnNode sustain = (MethodInsnNode) r[2];
            before(m, sustain, aload(0));
            replace(m, sustain, hook(HOOKS, "saplingSoil", receiverFirst(sustain, "Ljava/lang/Object;")));
            grow(m, 1, 0);
            return true;
        });
    }

    /** The descriptor of a static stand-in for {@code call}: its receiver, its arguments, then {@code extra}. */
    private static String receiverFirst(MethodInsnNode call, String extra) {
        int close = call.desc.indexOf(')');
        return "(L" + call.owner + ";" + call.desc.substring(1, close) + extra + call.desc.substring(close);
    }

    /** Whether the configuration value read after {@code label} goes to static field {@code name}. */
    private static boolean storesTo(AbstractInsnNode label, String name) {
        for (AbstractInsnNode i = label.getNext(); i != null; i = i.getNext()) {
            if (i instanceof LdcInsnNode) return false;
            if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTSTATIC) return f.name.equals(name);
        }
        return false;
    }
}
