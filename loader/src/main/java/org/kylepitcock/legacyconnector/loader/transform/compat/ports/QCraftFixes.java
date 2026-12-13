package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: qCraft 1.2.x (1.7.10). */
final class QCraftFixes {
    private static final String P = "dan200/qcraft/shared/";
    private static final String HOOKS = "QCraftHooks";

    private QCraftFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "TileEntityQBlock", "An entangled quantum block reads its twin's forced side with the twin's own index (it used its own, -1 when unforced: crash)", (c, a) -> {
                    MethodNode m = a.method("getObservationResult");
                    // the twin is a local; the block's own check (this.m_forceObserved[this.m_currentlyForcedSide]) follows and stays
                    AbstractInsnNode[] r = one(m, i -> i.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) i).var != 0, field(Opcodes.GETFIELD, "m_forceObserved"),
                            load(Opcodes.ALOAD, 0), field(Opcodes.GETFIELD, "m_currentlyForcedSide"), op(Opcodes.BALOAD));
                    if (r == null) return false;
                    replace(m, r[2], aload(((VarInsnNode) r[0]).var));
                    return true;
                }),
                PortFix.of(P + "BlockQBlock", "Every falling block a quantum block shows falls (only sand did: gravel hung in the air)", (c, a) -> {
                    MethodNode m = a.method("updateTick");
                    AbstractInsnNode[] r = one(m, type(Opcodes.INSTANCEOF, "/block/BlockSand"));
                    if (r == null) return false;
                    String sand = ((TypeInsnNode) r[0]).desc;
                    replace(m, r[0], new TypeInsnNode(Opcodes.INSTANCEOF, sand.substring(0, sand.length() - "BlockSand".length()) + "BlockFalling"));
                    return true;
                }),
                PortFix.of(P + "BlockQBlock", "A quantum block mines like the block it shows (tool speed and the wrong-tool penalty; it took the sand material, so no tool helped)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    String access = a.mcDesc("net/minecraft/world/IBlockAccess");
                    String block = a.mcDesc("net/minecraft/block/Block");
                    String desc = "(" + player + world + "III)F";
                    if (a.method("getPlayerRelativeBlockHardness", desc) != null) return false;
                    MethodNode impostor = a.method("getImpostorBlock", "(" + access + "III)" + block);
                    MethodNode damage = a.method("getImpostorDamage", "(" + access + "III)I");
                    if (impostor == null || damage == null || (damage.access & Opcodes.ACC_STATIC) != 0 || (impostor.access & Opcodes.ACC_STATIC) != 0) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getPlayerRelativeBlockHardness", desc, null, null);
                    m.instructions.add(aload(0));
                    m.instructions.add(aload(2));
                    m.instructions.add(iload(3));
                    m.instructions.add(iload(4));
                    m.instructions.add(iload(5));
                    m.instructions.add(new MethodInsnNode((impostor.access & Opcodes.ACC_PRIVATE) != 0 ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL,
                            c.name, impostor.name, impostor.desc, false));
                    m.instructions.add(aload(0));
                    m.instructions.add(aload(2));
                    m.instructions.add(iload(3));
                    m.instructions.add(iload(4));
                    m.instructions.add(iload(5));
                    m.instructions.add(new MethodInsnNode((damage.access & Opcodes.ACC_PRIVATE) != 0 ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL,
                            c.name, damage.name, damage.desc, false));
                    m.instructions.add(aload(0));
                    m.instructions.add(aload(1));
                    m.instructions.add(aload(2));
                    m.instructions.add(iload(3));
                    m.instructions.add(iload(4));
                    m.instructions.add(iload(5));
                    m.instructions.add(hook(HOOKS, "qblockStrength", "(" + block + "I" + block + player + world + "III)F"));
                    m.instructions.add(insn(Opcodes.FRETURN));
                    m.maxStack = 8;
                    m.maxLocals = 6;
                    c.methods.add(m);
                    return true;
                }),
                PortFix.of(P + "BlockQuantumLogic", "An Automatic Observer removed while powered resets what it observed (its target stayed observed)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    String block = a.mcDesc("net/minecraft/block/Block");
                    String desc = "(" + world + "III" + block + "I)V";
                    if (a.method("breakBlock", desc) != null || a.method("observe", "(" + world + "IIIIZ)V") == null) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "breakBlock", desc, null, null);
                    m.instructions.add(aload(0));
                    m.instructions.add(aload(1));
                    m.instructions.add(iload(2));
                    m.instructions.add(iload(3));
                    m.instructions.add(iload(4));
                    m.instructions.add(iload(6));
                    m.instructions.add(hook(HOOKS, "observerRemoved", "(Ljava/lang/Object;" + world + "IIII)V"));
                    m.instructions.add(aload(0));
                    for (int v = 1; v <= 6; v++) m.instructions.add(v == 1 || v == 5 ? aload(v) : iload(v));
                    m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.superName, "breakBlock", desc, false));
                    m.instructions.add(insn(Opcodes.RETURN));
                    m.maxStack = 7;
                    m.maxLocals = 7;
                    c.methods.add(m);
                    return true;
                }),
                PortFix.of(P + "TileEntityQuantumComputer", "An area teleport notifies the blocks past its min-z edge too (that edge was notified twice and the outer one never)", (c, a) -> {
                    MethodNode m = a.method("notifyEdgeBlocks");
                    AbstractInsnNode[] min = one(m, field(Opcodes.GETFIELD, "m_zMin"), op(Opcodes.ISTORE));
                    if (min == null) return false;
                    int v = ((VarInsnNode) min[1]).var;
                    List<AbstractInsnNode[]> hits = find(m, field(Opcodes.GETFIELD, "zCoord"), load(Opcodes.ILOAD, v), op(Opcodes.IADD), call("notifyBlockOfNeighborChange"));
                    if (hits.size() != 2) return false;
                    after(m, hits.get(1)[1], insn(Opcodes.ICONST_1), insn(Opcodes.ISUB));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "TileEntityQuantumComputer", "Each quantum computer keeps its own \"too many portals\" state (it was one static flag shared by every computer)", (c, a) -> staticToInstance(c, a, "tooManyPossiblePortals")),
                PortFix.of(P + "PortalRegistry", "The teleporter's server picker works with an empty server list (it read entry 0 of the empty list: crash)", (c, a) -> {
                    MethodNode m = a.method("getServerAddressAfter");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "m_servers"), call("size"), op(Opcodes.IFLT));
                    if (r == null) return false;
                    replace(m, r[2], new JumpInsnNode(Opcodes.IFLE, ((JumpInsnNode) r[2]).label));
                    return true;
                }),
                PortFix.of(P + "BlockQuantumOre", "Quantum ore sparkles show under the block too (the lower y bound was compared with 0, so the bottom face never sparkled)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        if (!m.desc.startsWith("(" + a.mcDesc("net/minecraft/world/World") + "III)")) continue;
                        AbstractInsnNode[] r = one(m, op(Opcodes.DLOAD), op(Opcodes.DCONST_0), op(Opcodes.DCMPG), op(Opcodes.IFLT));
                        if (r == null) continue;
                        replace(m, r[1], iload(2), insn(Opcodes.I2D));
                        return true;
                    }
                    return false;
                }),
                PortFix.of("dan200/QCraft", "The player who travelled is told the server link was verified (the admin who verified it got the message twice)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), type(Opcodes.NEW, "/util/ChatComponentText"), op(Opcodes.DUP), ldc("Portal Link verified"));
                        if (r == null) continue;
                        AbstractInsnNode[] first = one(m, load(Opcodes.ALOAD, 0), type(Opcodes.NEW, "/util/ChatComponentText"), op(Opcodes.DUP), ldc("Portal Link verified."));
                        AbstractInsnNode[] guard = one(m, load(Opcodes.ALOAD, 0), load(Opcodes.ALOAD, 1), op(Opcodes.IF_ACMPEQ));
                        if (first == null || guard == null) return false;
                        replace(m, r[0], aload(1));
                        return true;
                    }
                    return false;
                }),
                PortFix.of("dan200/QCraft", "Luggage waiting for a server link to be verified is kept once (the set compared byte arrays by identity, so repeats piled up)", (c, a) -> {
                    MethodNode m = a.method("addUnverifiedLuggage");
                    AbstractInsnNode[] r = one(m, i -> i instanceof MethodInsnNode mi && mi.name.equals("contains") && mi.owner.equals("java/util/Set"));
                    if (r == null) return false;
                    replace(m, r[0], hook(HOOKS, "containsBytes", "(Ljava/util/Set;Ljava/lang/Object;)Z"));
                    return true;
                }),
                PortFix.of(P + "BlockQuantumPortal", "A deployed quantum portal no longer breaks itself on neighbour changes (it ran the Nether portal's glass-frame check, which a quantum frame never passes; the computer deploys and removes it)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    String block = a.mcDesc("net/minecraft/block/Block");
                    MethodNode m = a.method("onNeighborBlockChange", "(" + world + "III" + block + ")V");
                    if (m == null || find(m, call("setBlockToAir")).size() < 3 || find(m, field(Opcodes.GETSTATIC, "glass")).isEmpty()) return false;
                    m.instructions.clear();
                    m.instructions.add(insn(Opcodes.RETURN));
                    m.tryCatchBlocks.clear();
                    if (m.localVariables != null) m.localVariables.clear();
                    m.maxStack = 0;
                    return true;
                }),
                PortFix.of("dan200/QCraft", "Energizing a quantum teleporter needs the portal-creation permission (anybody could; a computer that is not a teleporter still energizes for everyone)", (c, a) -> {
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    MethodNode m = serverPacketHandler(c, player);
                    AbstractInsnNode[] r = one(m, call("tryEnergize"), op(Opcodes.POP));
                    if (r == null) return false;
                    before(m, r[0], aload(1));
                    replace(m, r[0], hook(HOOKS, "energize", "(Ljava/lang/Object;" + player + ")Ljava/lang/Object;"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of("dan200/QCraft", "Quantum computer packets are checked: well-formed, a loaded computer within 8 blocks of the player, and a remote trip confirmed only after the server asked (any coordinates, distance and confirmation were taken)", (c, a) -> {
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    MethodNode handler = serverPacketHandler(c, player);
                    MethodNode query = null;
                    for (MethodNode m : c.methods) {
                        if (m.name.equals("requestQueryGoToServer") && (m.access & Opcodes.ACC_STATIC) != 0 && m.desc.startsWith("(" + player + "L")) query = m;
                    }
                    if (handler == null || query == null || !handler.name.equals("handleServerPacket") || find(handler, field(Opcodes.GETFIELD, "dataInt")).isEmpty()) return false;
                    head(query, aload(0), aload(1), hook(HOOKS, "queryAsked", "(" + player + "Ljava/lang/Object;)V"));
                    grow(query, 2, 0);
                    return Wrap.method(c, handler, HOOKS, "serverPacket", "(Ljava/lang/Class;Ljava/lang/Object;" + player + ")V", true);
                }),
                PortFix.of("dan200/QCraft", "A server key is trusted with /qcraft verify only when the luggage's signature checks out (it was trusted first, and a bad signature found only afterwards)", (c, a) -> {
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    MethodNode m = a.method("verifyIncomingLuggage", "(" + player + player + "[BZ)" + "L" + c.name + "$LuggageVerificationResult;");
                    if (m == null || (m.access & Opcodes.ACC_STATIC) == 0 || find(m, call("verifyData")).isEmpty() || find(m, call("getVerifiedPublicKeys")).isEmpty()) return false;
                    return Wrap.method(c, m, HOOKS, "verifyLuggage", "(Ljava/lang/Class;" + player + player + "[BZ)Ljava/lang/Object;", true);
                }));
    }

    /** QCraft.handleServerPacket(QCraftPacket, EntityPlayer), or the original it wraps once the packet check is in front of it. */
    private static MethodNode serverPacketHandler(ClassNode c, String player) {
        for (MethodNode m : c.methods) {
            if (m.name.equals("handleServerPacket" + Wrap.SUFFIX) && m.desc.endsWith(player + ")V")) return m;
        }
        for (MethodNode m : c.methods) {
            if (m.name.equals("handleServerPacket") && (m.access & Opcodes.ACC_STATIC) != 0 && m.desc.endsWith(player + ")V")) return m;
        }
        return null;
    }

    /** Turns a static field of {@code c} that only instance methods use into an instance field (the static initialiser's default write goes). */
    private static boolean staticToInstance(ClassNode c, Asm a, String name) {
        FieldNode f = c.fields.stream().filter(x -> x.name.equals(name)).findFirst().orElse(null);
        if (f == null || (f.access & Opcodes.ACC_STATIC) == 0) return false;
        MethodNode clinit = a.method("<clinit>");
        for (MethodNode m : c.methods) {
            if (m == clinit || (m.access & Opcodes.ACC_STATIC) == 0) continue;
            for (AbstractInsnNode i : code(m)) if (i instanceof FieldInsnNode fi && fi.owner.equals(c.name) && fi.name.equals(name)) return false;
        }
        List<AbstractInsnNode[]> writes = new java.util.ArrayList<>();
        if (clinit != null) {
            for (AbstractInsnNode i : code(clinit)) {
                if (!(i instanceof FieldInsnNode fi) || !fi.owner.equals(c.name) || !fi.name.equals(name)) continue;
                // the static initialiser may only write the default value (false), which an instance field has anyway
                AbstractInsnNode p = prev(fi);
                if (fi.getOpcode() != Opcodes.PUTSTATIC || p == null || p.getOpcode() != Opcodes.ICONST_0) return false;
                writes.add(new AbstractInsnNode[] {p, fi});
            }
        }
        for (AbstractInsnNode[] w : writes) remove(clinit, w);
        f.access &= ~Opcodes.ACC_STATIC;
        for (MethodNode m : c.methods) {
            if (m == clinit) continue;
            int n = 0;
            for (AbstractInsnNode i : code(m)) {
                if (!(i instanceof FieldInsnNode fi) || !fi.owner.equals(c.name) || !fi.name.equals(name)) continue;
                if (fi.getOpcode() == Opcodes.GETSTATIC) {
                    replace(m, fi, aload(0), new FieldInsnNode(Opcodes.GETFIELD, fi.owner, fi.name, fi.desc));
                    n++;
                } else if (fi.getOpcode() == Opcodes.PUTSTATIC) {
                    replace(m, fi, aload(0), insn(Opcodes.SWAP), new FieldInsnNode(Opcodes.PUTFIELD, fi.owner, fi.name, fi.desc));
                    n++;
                }
            }
            if (n > 0) grow(m, 1, 0);
        }
        return true;
    }
}
