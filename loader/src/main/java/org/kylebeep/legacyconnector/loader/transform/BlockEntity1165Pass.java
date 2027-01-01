package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forward stage A1 (1.16.5 to 1.17.1): block entities got their place in the constructor. On the translated class (host names); the runtime side is
 * {@code org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165} (see there for the whole picture).
 * <ul>
 *   <li><b>Constructors.</b> A call of a Minecraft block entity constructor whose 1.16 descriptor 1.21.1 no longer has ({@code super(TYPE)},
 *       {@code new ChestBlockEntity()}, {@code super(type, recipeType)}) becomes the 1.21.1 constructor with the same parameters plus a position and a
 *       block state, wherever 1.21.1 puts them (after the type, first, or last). The two values come from {@code BlockEntity1165.pos/state}: the place
 *       the factory recorded, else a stand-in that the type accepts.</li>
 *   <li><b>Blocks.</b> 1.21.1 makes a block entity only for a block that is an {@code EntityBlock}, through {@code newBlockEntity(BlockPos, BlockState)}.
 *       A 1.16 block made it through Forge's {@code hasTileEntity(BlockState)} and {@code createTileEntity(BlockState, IBlockReader)}, or through
 *       {@code ITileEntityProvider.newBlockEntity(IBlockReader)}. A class that declares one of those gets the interface and the 1.21.1 method, which records
 *       the place and calls the mod's method (with the world {@code BlockEntity1165.world} knows from the chunk that asks). A mod's interface below the provider that declares
 *       the 1.16 method (a default its blocks inherit) gets the 1.21.1 one as a default.</li>
 * </ul>
 */
final class BlockEntity1165Pass {
    static final String HELPER = "org/kylebeep/legacyconnector/v1_16_5/migrate/BlockEntity1165";
    static final String BE = "net/minecraft/world/level/block/entity/BlockEntity";
    static final String BET = "net/minecraft/world/level/block/entity/BlockEntityType";
    static final String POS = "net/minecraft/core/BlockPos";
    static final String STATE = "net/minecraft/world/level/block/state/BlockState";
    static final String GETTER = "net/minecraft/world/level/BlockGetter";
    static final String ENTITY_BLOCK = "net/minecraft/world/level/block/EntityBlock";
    static final String NEW_DESC = "(L" + POS + ";L" + STATE + ";)L" + BE + ";";
    static final String CREATE_DESC = "(L" + STATE + ";L" + GETTER + ";)L" + BE + ";";
    static final String OLD_NEW_DESC = "(L" + GETTER + ";)L" + BE + ";";
    static final String HAS_DESC = "(L" + STATE + ";)Z";

    private BlockEntity1165Pass() {}

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        return constructors(node, h) + factory(node, h);
    }

    // ---- constructors ---------------------------------------------------------------------------------------------------

    private static int constructors(ClassNode node, Mc1201Hierarchy h) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL || !call.name.equals("<init>")) continue;
                if (!h.isMinecraft(call.owner) || !(call.owner.equals(BE) || h.isSubclassOf(call.owner, BE))) continue;
                var members = McMembers1201.get(call.owner);
                if (members == null || members.methods().contains("<init>" + call.desc)) continue;
                String now = placed(call.desc, members.methods());
                if (now == null) continue;
                rewrite(m, call, now);
                n++;
            }
        }
        return n;
    }

    /** The 1.21.1 constructor descriptor that is {@code old} with a position and a state added (after a leading type, first, or last), or null. */
    static String placed(String old, java.util.Set<String> declared) {
        String args = old.substring(1, old.indexOf(')'));
        String place = "L" + POS + ";L" + STATE + ";";
        List<String> candidates = new ArrayList<>();
        String type = "L" + BET + ";";
        if (args.startsWith(type)) candidates.add("(" + type + place + args.substring(type.length()) + ")V");
        candidates.add("(" + place + args + ")V");
        candidates.add("(" + args + place + ")V");
        for (String c : candidates) if (declared.contains("<init>" + c)) return c;
        return null;
    }

    /** Whether {@code neu} is {@code old} with a position and a state put in at {@code at}. */
    private static boolean added(Type[] old, Type[] neu, int at) {
        if (!neu[at].getDescriptor().equals("L" + POS + ";") || !neu[at + 1].getDescriptor().equals("L" + STATE + ";")) return false;
        for (int i = 0; i < old.length; i++) if (!old[i].equals(neu[i < at ? i : i + 2])) return false;
        return true;
    }

    /**
     * Spills the old arguments and pushes the new ones: the old ones in order, the position and state where the new descriptor has them. The type the
     * stand-in state must fit is the type argument when the constructor has one, else the class being constructed ({@code BlockEntity1165} finds its type).
     */
    private static void rewrite(MethodNode m, MethodInsnNode call, String now) {
        Type[] old = Type.getArgumentTypes(call.desc);
        Type[] neu = Type.getArgumentTypes(now);
        int[] slot = new int[old.length];
        int next = m.maxLocals;
        for (int i = 0; i < old.length; i++) {
            slot[i] = next;
            next += old[i].getSize();
        }
        m.maxLocals = next;
        InsnList il = new InsnList();
        for (int i = old.length - 1; i >= 0; i--) il.add(new VarInsnNode(old[i].getOpcode(Opcodes.ISTORE), slot[i]));
        boolean typed = old.length > 0 && old[0].getInternalName() != null && old[0].getSort() == Type.OBJECT && old[0].getInternalName().equals(BET);
        // where the pair was put, not which types: a constructor can take a state of its own (the block a piston moves)
        int at = typed && added(old, neu, 1) ? 1 : added(old, neu, 0) ? 0 : old.length;
        for (int i = 0, o = 0; i < neu.length; i++) {
            if (i == at || i == at + 1) {
                if (typed) il.add(new VarInsnNode(Opcodes.ALOAD, slot[0]));
                else il.add(new LdcInsnNode(Type.getObjectType(call.owner)));
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, i == at ? "pos" : "state", "(Ljava/lang/Object;)" + neu[i].getDescriptor(), false));
            } else {
                il.add(new VarInsnNode(old[o].getOpcode(Opcodes.ILOAD), slot[o]));
                o++;
            }
        }
        m.instructions.insertBefore(call, il);
        call.desc = now;
        m.maxStack += 4;
    }

    // ---- blocks -----------------------------------------------------------------------------------------------------------

    private static int factory(ClassNode node, Mc1201Hierarchy h) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return providerInterface(node, h);
        if (find(node, "newBlockEntity", NEW_DESC) != null) return 0;
        boolean create = find(node, "createTileEntity", CREATE_DESC) != null;
        boolean legacyNew = find(node, "newBlockEntity", OLD_NEW_DESC) != null;
        if (!create && !legacyNew) return 0;
        // a subclass overriding the provider method of a block whose ancestor overrides Forge's createTileEntity: Forge called createTileEntity
        if (!create) create = h.declaredIn(node.superName, "createTileEntity", CREATE_DESC) == Mc1201Hierarchy.Origin.MOD;
        boolean has = find(node, "hasTileEntity", HAS_DESC) != null || h.declaredIn(node.superName, "hasTileEntity", HAS_DESC) == Mc1201Hierarchy.Origin.MOD;
        boolean entityBlock = h.isSubclassOf(node.name, ENTITY_BLOCK);
        // Forge 1.16's hasTileEntity answered "this instanceof ITileEntityProvider" unless overridden: such a block never made its block entity
        if (create && !has && !entityBlock) return 0;
        if (!entityBlock) node.interfaces.add(ENTITY_BLOCK);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "newBlockEntity", NEW_DESC, null, null);
        InsnList il = m.instructions;
        il.add(new VarInsnNode(Opcodes.ALOAD, 1));
        il.add(new VarInsnNode(Opcodes.ALOAD, 2));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "next", "(L" + POS + ";L" + STATE + ";)V", false));
        if (create) {
            if (has) {
                LabelNode yes = new LabelNode(new Label());
                il.add(new VarInsnNode(Opcodes.ALOAD, 0));
                il.add(new VarInsnNode(Opcodes.ALOAD, 2));
                il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "hasTileEntity", HAS_DESC, false));
                il.add(new JumpInsnNode(Opcodes.IFNE, yes));
                il.add(new InsnNode(Opcodes.ACONST_NULL));
                il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "done", "(L" + BE + ";)L" + BE + ";", false));
                il.add(new InsnNode(Opcodes.ARETURN));
                il.add(yes);
            }
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new VarInsnNode(Opcodes.ALOAD, 2));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "world", "()L" + GETTER + ";", false));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "createTileEntity", CREATE_DESC, false));
        } else {
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "world", "()L" + GETTER + ";", false));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "newBlockEntity", OLD_NEW_DESC, false));
        }
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "done", "(L" + BE + ";)L" + BE + ";", false));
        il.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 3;
        m.maxLocals = 3;
        node.methods.add(m);
        return 1;
    }

    /**
     * A mod's own interface below {@code ITileEntityProvider} that declares {@code newBlockEntity(IBlockReader)} (a default the mod's blocks inherit, or
     * an abstract one they implement): the blocks implementing it declare no provider method themselves, so they got no 1.21.1 one and were
     * {@code EntityBlock}s without {@code newBlockEntity(BlockPos, BlockState)} (AbstractMethodError when the block was placed). The interface gets a
     * default 1.21.1 method that records the place and calls the 1.16 one, as a block class gets.
     */
    private static int providerInterface(ClassNode node, Mc1201Hierarchy h) {
        if (find(node, "newBlockEntity", NEW_DESC) != null || find(node, "newBlockEntity", OLD_NEW_DESC) == null) return 0;
        if (!h.isSubclassOf(node.name, ENTITY_BLOCK)) return 0;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "newBlockEntity", NEW_DESC, null, null);
        InsnList il = m.instructions;
        il.add(new VarInsnNode(Opcodes.ALOAD, 1));
        il.add(new VarInsnNode(Opcodes.ALOAD, 2));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "next", "(L" + POS + ";L" + STATE + ";)V", false));
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "world", "()L" + GETTER + ";", false));
        il.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, node.name, "newBlockEntity", OLD_NEW_DESC, true));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "done", "(L" + BE + ";)L" + BE + ";", false));
        il.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 2;
        m.maxLocals = 3;
        node.methods.add(m);
        return 1;
    }

    private static MethodNode find(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc) && (m.access & Opcodes.ACC_STATIC) == 0) return m;
        return null;
    }
}
