package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * The 0..255 build range that code up to Minecraft 1.17.1 hard-codes on a {@code BlockPos}: a multi-block's placement check
 * {@code level.getBlockState(pos).canBeReplaced(context) && pos.getY() < level.getMaxBuildHeight() && pos.getY() >= 0} refused every place below
 * y=0 of a modern overworld (-64 to 319), so on a flat world (surface at -60) nothing could be placed. {@link BuildHeightRewriter} is the same for
 * the {@code (world, x, y, z)} methods of 1.7.10.
 *
 * <p>{@code pos.getY()} directly followed by a comparison with 0, or one of less than 1 (the original falling block's), asks the caller's level for its
 * lowest height instead, and one with 255 or 256 for its highest. The runtime helper answers the old range for a world generation view, for a level that has it, and when no level is found.</p>
 *
 * <p>A {@code BlockPos} may be an offset (a multi-block's relative position, the difference of two positions), whose sign must not change meaning.
 * So the comparison is rewritten only when the method shows that this position is a place in a level, and that level is the one asked:</p>
 * <ul>
 * <li>the same local is an argument of a call on a level ({@code level.getBlockState(pos)}): the receiver of that call. A teleporter's
 * {@code entity.world} is the world the entity leaves while the search runs in {@code this.world}, so any level at hand will not do;</li>
 * <li>the position comes from an object that has a level ({@code context.getClickedPos().getY()}, {@code entity.blockPosition().getY()}): that
 * object.</li>
 * </ul>
 * <p>The old numbers stay where the real range would break the code or cost it time (each has a test):</p>
 * <ul>
 * <li>the height ends up in an array index ({@code heights[pos.getY()]}, {@code data[y << 8 | z << 4 | x]}), the method reads a chunk's section
 * array, or splits the height into sections: the check guards storage of 256 entries;</li>
 * <li>the method writes to a {@code ChunkPrimer}, which holds 0..255;</li>
 * <li>the height is narrowed to a byte ({@code (byte) pos.getY()}, {@code pos.getY() & 255}): a key or packet of the old range;</li>
 * <li>the method multiplies by 256: positions that pack a dimension or column into y ({@code pos.down(dimension * 256)}, then {@code 0..255} means
 * "of this dimension") would run into each other with a larger range;</li>
 * <li>the position may be the constant {@code BlockPos.ORIGIN} or {@code new BlockPos(0, -1, 0)}: the check means "not set";</li>
 * <li>a search that moves the position until the check ends it, in a method that runs every tick.</li>
 * </ul>
 * <p>1.12.2 also has the other shape, {@link #floors}: {@code if (world.isOutsideBuildHeight(new BlockPos(x, y, z))) y = 0;}.</p>
 * <p>And {@link #reaches}: {@code Math.max(0, Math.min(length, this.worldPosition.getY() - 1))}, how far something hangs or digs down.</p>
 * <p>The stack is empty below the operands' level loads, so the frames stay valid.</p>
 */
final class PosHeightChecks {
    /**
     * The names of one Minecraft version: position classes, levels, objects that have a level (a context, entity, block entity), the methods the game
     * runs every tick, and the helper.
     */
    record Names(Set<String> positions, Set<String> getY, Set<String> levels, Set<String> holders, Set<String> ticks, String helper, Set<String> outside) {}

    static final String HELPER_1165 = "org/kylebeep/legacyconnector/v1_16_5/migrate/BuildHeight1165";
    static final String HELPER_1122 = "org/kylebeep/legacyconnector/v1_12_2/bridge/BuildHeight1122";

    /** The in-place versions up to 1.17.1, by the host's names. */
    static final Names MODERN = modern();
    private static final Names V1122 = v1122(LegacyVersion.V1_12_2.linkPrefix());

    /** Getters that only hand out the level: {@code context.getLevel()}, {@code tile.getWorld()}, {@code entity.level()}. */
    private static final java.util.regex.Pattern GETTER = java.util.regex.Pattern.compile("(get)?(Server|Entity)?(World|Level|world|level)(Obj|In)?|getCommandSenderWorld|func_195991_k|func_145831_w|func_130014_f_|func_201672_e");

    private PosHeightChecks() {}

    private static Names modern() {
        Set<String> holders = Set.of("net/minecraft/world/item/context/UseOnContext", "net/minecraft/world/item/context/BlockPlaceContext",
                "net/minecraft/world/item/context/DirectionalPlaceContext", "net/minecraft/world/level/block/entity/BlockEntity",
                "net/minecraft/world/entity/Entity", "net/minecraft/world/entity/LivingEntity", "net/minecraft/world/entity/player/Player",
                "net/minecraft/server/level/ServerPlayer");
        Set<String> levels = new HashSet<>(LevelHeight1165Pass.LEVEL_LIKE);
        levels.removeAll(holders);
        return new Names(Set.of("net/minecraft/core/BlockPos", "net/minecraft/core/BlockPos$MutableBlockPos", "net/minecraft/core/Vec3i"),
                Set.of("getY"), Set.copyOf(levels), holders,
                Set.of("tick", "baseTick", "aiStep", "customServerAiStep", "inventoryTick", "onEntityItemUpdate", "onArmorTick"), HELPER_1165, Set.of());
    }

    private static Names v1122(String p) {
        return new Names(Set.of(p + "net/minecraft/util/math/BlockPos", p + "net/minecraft/util/math/BlockPos$MutableBlockPos",
                p + "net/minecraft/util/math/BlockPos$PooledMutableBlockPos", p + "net/minecraft/util/math/Vec3i"),
                Set.of("getY"),
                Set.of(p + "net/minecraft/world/World", p + "net/minecraft/world/WorldServer", p + "net/minecraft/world/IBlockAccess"),
                Set.of(p + "net/minecraft/tileentity/TileEntity", p + "net/minecraft/entity/Entity", p + "net/minecraft/entity/EntityLivingBase",
                        p + "net/minecraft/entity/player/EntityPlayer", p + "net/minecraft/entity/player/EntityPlayerMP"),
                Set.of("update", "onUpdate", "onEntityUpdate", "onLivingUpdate", "updateAITasks", "onEntityItemUpdate", "onArmorTick"), HELPER_1122,
                Set.of("isOutsideBuildHeight"));
    }

    /** The 1.12.2 family (jars of 1.8.9 to 1.12.2 on its shim); 0 for the others. */
    static int apply1122(ClassNode node, LegacyVersion version) {
        return version.family() == LegacyVersion.V1_12_2 ? apply(node, V1122) : 0;
    }

    /** Number of comparisons rewritten in the class. */
    static int apply(ClassNode node, Names names) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            n += floors(node, m, names) + reaches(node, m, names);
            if (!hasCheck(m, names) || oldStorage(m)) continue;
            n += apply(node, m, names);
        }
        return n;
    }

    /**
     * {@code if (world.isOutsideBuildHeight(new BlockPos(x, y, z))) y = 0;}: a height the mod asked the world about and found outside becomes the
     * lowest one, which was 0. The world answers for its real range, so its real bottom goes there: a quarry whose depth reached past the bottom of
     * the world stopped at 0, 64 blocks above it, while a smaller depth dug on below 0 (#259).
     */
    private static int floors(ClassNode node, MethodNode m, Names names) {
        List<AbstractInsnNode> zeros = new ArrayList<>();
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (!(in instanceof MethodInsnNode c) || c.getOpcode() == Opcodes.INVOKESTATIC || !names.outside.contains(c.name) || !names.levels.contains(c.owner)) continue;
            AbstractInsnNode jump = next(c), zero = jump == null ? null : nextLine(jump), store = zero == null ? null : next(zero);
            if (store == null || jump.getOpcode() != Opcodes.IFEQ || zero.getOpcode() != Opcodes.ICONST_0 || store.getOpcode() != Opcodes.ISTORE) continue;
            // nothing else is in the branch
            AbstractInsnNode after = store.getNext();
            while (after != null && after.getOpcode() < 0 && after != ((JumpInsnNode) jump).label) after = after.getNext();
            if (after == ((JumpInsnNode) jump).label) zeros.add(zero);
        }
        if (zeros.isEmpty()) return 0;
        Method method;
        try {
            method = new Method(node, m, names);
        } catch (AnalyzerException | RuntimeException e) {
            return 0;
        }
        if (method.usesHeightAsKey()) return 0;
        List<Runnable> edits = new ArrayList<>();
        for (AbstractInsnNode zero : zeros) {
            int local = ((VarInsnNode) next(zero)).var, call = method.at(zero) - 1;
            while (!(method.insns[call] instanceof MethodInsnNode)) call--;
            if (method.frames[call] == null || !method.heightOfNewPosition(call, local)) continue;
            InsnList load = method.load(method.stack(call, 1), call, method.at(zero), 0);
            if (load == null) continue;
            load.add(new MethodInsnNode(Opcodes.INVOKESTATIC, names.helper, "bottom", "(Ljava/lang/Object;)I", false));
            edits.add(() -> {
                m.instructions.insertBefore(zero, load);
                m.instructions.remove(zero);
            });
        }
        edits.forEach(Runnable::run);
        return edits.size();
    }

    /**
     * {@code Math.max(0, Math.min(length, this.worldPosition.getY() - 1))} in a block entity: a length that ends at the bottom of the world, which was 0. Below 1
     * it was 0, so a rope pulley (Create) let nothing down there, and one above stopped 64 blocks early. The bottom of the block entity's level is
     * subtracted too. Only with the floor of 0 around it, and only when the other number is a length: neither a constant ({@code min(255, y)} keeps a
     * height in its range) nor another height ({@code min(a.getY() - 1, b.getY() - 1)} is a box).
     */
    private static int reaches(ClassNode node, MethodNode m, Names names) {
        if ((m.access & Opcodes.ACC_STATIC) != 0 || m.name.equals("<init>")) return 0;
        List<MethodInsnNode> lowest = new ArrayList<>();
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) if (isMath(in, "min")) lowest.add((MethodInsnNode) in);
        if (lowest.isEmpty()) return 0;
        Method method;
        try {
            method = new Method(node, m, names);
        } catch (AnalyzerException | RuntimeException e) {
            return 0;
        }
        if (method.usesHeightAsKey()) return 0;
        List<AbstractInsnNode> depths = new ArrayList<>();
        for (MethodInsnNode min : lowest) {
            int i = method.at(min);
            if (method.frames[i] == null || !method.neverNegative(min)) continue;
            for (int a = 0; a < 2; a++) {
                AbstractInsnNode depth = method.depthOfThis(method.stack(i, a));
                if (depth != null && method.isLength(method.stack(i, 1 - a)) && !depths.contains(depth)) depths.add(depth);
            }
        }
        for (AbstractInsnNode depth : depths) {
            InsnList rest = new InsnList();
            rest.add(new VarInsnNode(Opcodes.ALOAD, 0));
            rest.add(new MethodInsnNode(Opcodes.INVOKESTATIC, names.helper, "bottom", "(Ljava/lang/Object;)I", false));
            rest.add(new InsnNode(Opcodes.ISUB));
            m.instructions.insert(depth, rest);
            m.maxStack += 1;
        }
        return depths.size();
    }

    private static boolean isMath(AbstractInsnNode in, String name) {
        return in instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESTATIC && c.owner.equals("java/lang/Math") && c.name.equals(name) && c.desc.equals("(II)I");
    }

    private static boolean isGetY(AbstractInsnNode in, Names names) {
        return in instanceof MethodInsnNode c && c.desc.equals("()I") && names.getY.contains(c.name) && names.positions.contains(c.owner);
    }

    private static AbstractInsnNode next(AbstractInsnNode in) {
        AbstractInsnNode n = in.getNext();
        while (n != null && n.getOpcode() < 0) {
            if (n.getType() == AbstractInsnNode.LABEL || n.getType() == AbstractInsnNode.FRAME) return null;
            n = n.getNext();
        }
        return n;
    }

    /** The next instruction, of the next source line too (a label for its number); null where another path joins (a stack map frame). */
    private static AbstractInsnNode nextLine(AbstractInsnNode in) {
        AbstractInsnNode n = in.getNext();
        while (n != null && n.getOpcode() < 0) {
            if (n.getType() == AbstractInsnNode.FRAME) return null;
            n = n.getNext();
        }
        return n;
    }

    /** The comparison that directly follows a getY() call: the zero test's jump, or the push of 255/256 before an int comparison; else null. */
    private static AbstractInsnNode check(AbstractInsnNode getY) {
        AbstractInsnNode n = next(getY);
        if (n == null) return null;
        if (n.getOpcode() >= Opcodes.IFLT && n.getOpcode() <= Opcodes.IFLE) return n;
        if (n.getOpcode() == Opcodes.ICONST_1) {
            AbstractInsnNode jump = next(n);
            return jump != null && (jump.getOpcode() == Opcodes.IF_ICMPLT || jump.getOpcode() == Opcodes.IF_ICMPGE) ? n : null;
        }
        if (n.getOpcode() != Opcodes.SIPUSH || (((IntInsnNode) n).operand != 255 && ((IntInsnNode) n).operand != 256)) return null;
        AbstractInsnNode jump = next(n);
        return jump != null && jump.getOpcode() >= Opcodes.IF_ICMPLT && jump.getOpcode() <= Opcodes.IF_ICMPLE ? n : null;
    }

    private static boolean hasCheck(MethodNode m, Names names) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (isGetY(in, names) && check(in) != null) return true;
        }
        return false;
    }

    /** The method works on storage of the old height whatever its index looks like: a chunk's section array, a ChunkPrimer. */
    private static boolean oldStorage(MethodNode m) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (!(in instanceof MethodInsnNode c)) continue;
            if (c.owner.endsWith("/ChunkPrimer")) return true;
            if (c.desc.contains(")[") && (c.desc.endsWith("ExtendedBlockStorage;") || c.desc.endsWith("LevelChunkSection;"))) return true;
        }
        return false;
    }

    private static int apply(ClassNode node, MethodNode m, Names names) {
        Method method;
        try {
            method = new Method(node, m, names);
        } catch (AnalyzerException | RuntimeException e) {
            return 0;
        }
        if (method.usesHeightAsKey()) return 0;
        AbstractInsnNode[] insns = method.insns;
        // the rewrites are collected first: every question is about the code as it was
        List<Runnable> edits = new ArrayList<>();
        for (int i = 0; i < insns.length; i++) {
            if (!isGetY(insns[i], names) || method.frames[i] == null) continue;
            AbstractInsnNode at = insns[i], check = check(at);
            if (check == null) continue;
            InsnList load = method.levelOf(i);
            if (load == null || (names.ticks.contains(m.name) && method.isSearch(i))) continue;
            edits.add(() -> {
                String helper = "bottom";
                if (check.getOpcode() == Opcodes.ICONST_1) {
                    load.add(new MethodInsnNode(Opcodes.INVOKESTATIC, names.helper, helper, "(Ljava/lang/Object;)I", false));
                    load.add(new org.objectweb.asm.tree.InsnNode(Opcodes.IADD));
                    m.instructions.insert(check, load);
                    return;
                }
                if (check instanceof JumpInsnNode jump) {
                    jump.setOpcode(jump.getOpcode() - Opcodes.IFLT + Opcodes.IF_ICMPLT);
                } else {
                    helper = ((IntInsnNode) check).operand == 256 ? "top" : "lastY";
                    m.instructions.remove(check);
                }
                load.add(new MethodInsnNode(Opcodes.INVOKESTATIC, names.helper, helper, "(Ljava/lang/Object;)I", false));
                m.instructions.insert(at, load);
            });
        }
        edits.forEach(Runnable::run);
        if (!edits.isEmpty()) m.maxStack += 2;
        return edits.size();
    }

    /** One method with the sources of its values. */
    private static final class Method {
        final MethodNode m;
        final Names names;
        final AbstractInsnNode[] insns;
        final Frame<SourceValue>[] frames;
        final Frame<BasicValue>[] types;
        final boolean isStatic;
        /** The code {@link #load} gave last ends before the level: the rest might fail where it would run. */
        private boolean cut;

        Method(ClassNode node, MethodNode m, Names names) throws AnalyzerException {
            this.m = m;
            this.names = names;
            this.isStatic = (m.access & Opcodes.ACC_STATIC) != 0;
            this.frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m);
            this.types = new Analyzer<>(new LevelHeight1165Pass.TypedInterpreter()).analyze(node.name, m);
            this.insns = m.instructions.toArray();
        }

        private int at(AbstractInsnNode in) {
            return m.instructions.indexOf(in);
        }

        private SourceValue stack(int i, int fromTop) {
            return frames[i].getStack(frames[i].getStackSize() - 1 - fromTop);
        }

        /** Whether the argument of the call at {@code k} is a position made for it whose height is just the int local. */
        boolean heightOfNewPosition(int k, int local) {
            int made = k - 1;
            while (made >= 0 && insns[made].getOpcode() < 0) made--;
            if (made < 0 || !(insns[made] instanceof MethodInsnNode c) || c.getOpcode() != Opcodes.INVOKESPECIAL || !c.desc.equals("(III)V")
                    || !names.positions.contains(c.owner) || frames[made] == null) return false;
            Set<AbstractInsnNode> y = stack(made, 1).insns;
            return y.size() == 1 && y.iterator().next() instanceof VarInsnNode v && v.getOpcode() == Opcodes.ILOAD && v.var == local;
        }

        /** Whether the number goes straight into {@code Math.max(0, number)}. */
        boolean neverNegative(AbstractInsnNode number) {
            for (int k = 0; k < insns.length; k++) {
                if (!isMath(insns[k], "max") || frames[k] == null) continue;
                for (int a = 0; a < 2; a++) {
                    Set<AbstractInsnNode> zero = stack(k, 1 - a).insns;
                    if (stack(k, a).insns.equals(Set.of(number)) && zero.size() == 1 && zero.iterator().next().getOpcode() == Opcodes.ICONST_0) return true;
                }
            }
            return false;
        }

        /** The subtraction in {@code this.worldPosition.getY() - 1} (any small number); null for anything else. */
        AbstractInsnNode depthOfThis(SourceValue v) {
            if (v.insns.size() != 1) return null;
            AbstractInsnNode sub = v.insns.iterator().next();
            int k = at(sub);
            if (sub.getOpcode() != Opcodes.ISUB || frames[k] == null) return null;
            Set<AbstractInsnNode> less = stack(k, 0).insns, height = stack(k, 1).insns;
            if (less.size() != 1 || height.size() != 1) return null;
            int op = less.iterator().next().getOpcode();
            AbstractInsnNode getY = height.iterator().next();
            if (op < Opcodes.ICONST_0 || op > Opcodes.ICONST_5 || !isGetY(getY, names) || frames[at(getY)] == null) return null;
            Set<AbstractInsnNode> pos = stack(at(getY), 0).insns;
            if (pos.size() != 1 || !(pos.iterator().next() instanceof FieldInsnNode f) || f.getOpcode() != Opcodes.GETFIELD) return null;
            return (f.name.equals("worldPosition") || f.name.equals("pos")) && f.desc.startsWith("L") && names.positions.contains(f.desc.substring(1, f.desc.length() - 1))
                    && isThis(stack(at(f), 0)) ? sub : null;
        }

        /** An int the method is given or asks for: no constant, and not computed from a height. */
        boolean isLength(SourceValue v) {
            if (v.insns.isEmpty() || fromHeight(v, new HashSet<>())) return false;
            for (AbstractInsnNode s : v.insns) if (!(s instanceof MethodInsnNode) && !(s instanceof FieldInsnNode) && !(s instanceof VarInsnNode)) return false;
            return true;
        }

        /** Loads the level the position asked at getY() call {@code i} is a place in; null when the method does not show one. */
        InsnList levelOf(int i) {
            InsnList found = null;
            Set<AbstractInsnNode> sources = stack(i, 0).insns;
            if (sources.isEmpty()) return null;
            for (AbstractInsnNode s : sources) {
                if (s.getOpcode() == Opcodes.ALOAD) {
                    int local = ((VarInsnNode) s).var;
                    if (maybeUnset(local)) return null;
                    if (found == null) found = levelReading(local, i);
                } else if (s instanceof MethodInsnNode c && c.getOpcode() != Opcodes.INVOKESTATIC && Type.getArgumentTypes(c.desc).length == 0
                        && (names.holders.contains(c.owner) || names.levels.contains(c.owner))) {
                    if (found == null) found = load(stack(at(c), 0), at(c), i, 0);
                } else {
                    return null;
                }
                if (found == null) return null;
            }
            return found;
        }

        /** The receiver of a call on a level that takes the local as a position, if it can be loaded again at {@code i}. */
        private InsnList levelReading(int local, int i) {
            InsnList shorter = null;
            for (int k = 0; k < insns.length; k++) {
                if (!(insns[k] instanceof MethodInsnNode c) || c.getOpcode() == Opcodes.INVOKESTATIC || frames[k] == null || !names.levels.contains(c.owner)) continue;
                Type[] args = Type.getArgumentTypes(c.desc);
                for (int a = 0; a < args.length; a++) {
                    if (args[a].getSort() != Type.OBJECT || !names.positions.contains(args[a].getInternalName())) continue;
                    boolean same = false;
                    for (AbstractInsnNode s : stack(k, args.length - 1 - a).insns) same |= s.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) s).var == local;
                    if (!same) continue;
                    InsnList load = load(stack(k, args.length), k, i, 0);
                    if (load == null) continue;
                    // the helper takes any object, and the cast may belong to another branch: after "if (access instanceof World w) ...
                    // else pos.getY() < 0" the check runs for what is no World
                    while (load.getLast() != null && load.getLast().getOpcode() == Opcodes.CHECKCAST) load.remove(load.getLast());
                    if (!cut) return load;
                    if (shorter == null) shorter = load;
                }
            }
            return shorter;
        }

        /**
         * The code that produced a value at {@code from}, to run again at {@code to}: a local that holds the same value there, and fields and plain
         * getters read from it ({@code this.world}, {@code context.getLevel()}, {@code entity.world}). Null for anything else. A getter, field or cast that
         * did not run on every way to {@code to} is left out ({@link #cut}): the helper gets the object itself, takes its level when it has one, and answers
         * the old range for null.
         */
        private InsnList load(SourceValue value, int from, int to, int depth) {
            if (depth == 0) cut = false;
            if (value.insns.size() != 1 || depth > 4) return null;
            AbstractInsnNode s = value.insns.iterator().next();
            int k = at(s);
            if (frames[k] == null) return null;
            if (s.getOpcode() == Opcodes.ALOAD) {
                int local = ((VarInsnNode) s).var;
                boolean self = local == 0 && !isStatic && !m.name.equals("<init>");
                if (!self && (!frames[k].getLocal(local).equals(frames[to].getLocal(local)) || LevelHeight1165Pass.objectType(types[to].getLocal(local)) == null)) return null;
                if (local == 0 && !isStatic && !self) return null;
                InsnList load = new InsnList();
                load.add(new VarInsnNode(Opcodes.ALOAD, local));
                return load;
            }
            boolean read = s.getOpcode() == Opcodes.GETFIELD || s.getOpcode() == Opcodes.CHECKCAST
                    || s instanceof MethodInsnNode c && (c.getOpcode() == Opcodes.INVOKESTATIC
                            ? c.name.startsWith("mcc$get$") && Type.getArgumentTypes(c.desc).length == 1
                            : c.getOpcode() != Opcodes.INVOKESPECIAL && c.desc.startsWith("()L") && GETTER.matcher(c.name).matches());
            if (!read) return null;
            InsnList load = load(stack(k, 0), k, to, depth + 1);
            if (load == null || cut) return load;
            if (s.getOpcode() != Opcodes.CHECKCAST && isThis(stack(k, 0)) || alwaysRanBefore(k, to)) load.add(s.clone(java.util.Map.of()));
            else cut = true;
            return load;
        }

        private boolean isThis(SourceValue v) {
            return !isStatic && !m.name.equals("<init>") && v.insns.size() == 1 && v.insns.iterator().next() instanceof VarInsnNode l && l.getOpcode() == Opcodes.ALOAD && l.var == 0;
        }

        /**
         * Whether every way to {@code to} came through {@code k} since the value {@code k} works on was stored. Only then is it known that {@code k} does not
         * fail there: a check may stand in front of the {@code tile != null} that guards {@code tile.getWorld()}.
         */
        private boolean alwaysRanBefore(int k, int to) {
            boolean[] seen = new boolean[insns.length];
            java.util.ArrayDeque<Integer> open = new java.util.ArrayDeque<>();
            open.add(0);
            AbstractInsnNode from = stack(k, 0).insns.iterator().next();
            if (from instanceof VarInsnNode v) {
                for (AbstractInsnNode stored : frames[k].getLocal(v.var).insns) open.add(at(stored) + 1);
            }
            while (!open.isEmpty()) {
                int i = open.poll();
                if (i == to) return false;
                if (i >= insns.length || seen[i]) continue;
                seen[i] = true;
                for (var guard : m.tryCatchBlocks) {
                    if (at(guard.start) <= i && i < at(guard.end)) open.add(at(guard.handler)); // also from k: it may be what failed
                }
                if (i == k) continue;
                AbstractInsnNode in = insns[i];
                int op = in.getOpcode();
                if (op == Opcodes.JSR || op == Opcodes.RET) return false;
                if (in instanceof JumpInsnNode jump) {
                    open.add(at(jump.label));
                } else if (in instanceof org.objectweb.asm.tree.TableSwitchInsnNode table) {
                    open.add(at(table.dflt));
                    table.labels.forEach(l -> open.add(at(l)));
                } else if (in instanceof org.objectweb.asm.tree.LookupSwitchInsnNode lookup) {
                    open.add(at(lookup.dflt));
                    lookup.labels.forEach(l -> open.add(at(l)));
                }
                boolean ends = op == Opcodes.GOTO || op == Opcodes.TABLESWITCH || op == Opcodes.LOOKUPSWITCH || op == Opcodes.ATHROW || op >= Opcodes.IRETURN && op <= Opcodes.RETURN;
                if (!ends) open.add(i + 1);
            }
            return true;
        }

        /** The local is somewhere given a constant position (BlockPos.ORIGIN, new BlockPos(0, -1, 0)): the check may ask whether it was set. */
        private boolean maybeUnset(int local) {
            for (int k = 0; k < insns.length; k++) {
                if (insns[k].getOpcode() != Opcodes.ASTORE || ((VarInsnNode) insns[k]).var != local || frames[k] == null) continue;
                for (AbstractInsnNode s : stack(k, 0).insns) {
                    if (s instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC && names.positions.contains(Type.getType(f.desc).getInternalName())) return true;
                    if (s.getOpcode() == Opcodes.DUP && constantArguments(s)) return true;   // new, dup: the analyzer names the dup
                }
            }
            return false;
        }

        private boolean constantArguments(AbstractInsnNode dup) {
            AbstractInsnNode in = dup;
            for (int a = 0; a < 3; a++) {
                in = next(in);
                if (in == null || !((in.getOpcode() >= Opcodes.ICONST_M1 && in.getOpcode() <= Opcodes.ICONST_5) || in.getOpcode() == Opcodes.BIPUSH || in.getOpcode() == Opcodes.SIPUSH)) return false;
            }
            in = next(in);
            return in != null && in.getOpcode() == Opcodes.INVOKESPECIAL;
        }

        /** Whether the check at {@code i} is in a loop that moves the position ({@code pos = pos.down()}, {@code pos.move(..)}). */
        boolean isSearch(int i) {
            for (AbstractInsnNode s : stack(i, 0).insns) {
                if (s.getOpcode() != Opcodes.ALOAD) continue;
                int local = ((VarInsnNode) s).var;
                for (int end = i; end < insns.length; end++) {
                    if (!(insns[end] instanceof JumpInsnNode jump) || at(jump.label) > i) continue;
                    for (int k = at(jump.label); k < end; k++) {
                        if (!(insns[k] instanceof MethodInsnNode c) || c.getOpcode() == Opcodes.INVOKESTATIC || frames[k] == null || !names.positions.contains(c.owner)
                                || Type.getReturnType(c.desc).getSort() != Type.OBJECT || !names.positions.contains(Type.getReturnType(c.desc).getInternalName())) continue;
                        boolean moved = false;
                        for (AbstractInsnNode r : stack(k, Type.getArgumentTypes(c.desc).length).insns) {
                            moved |= r.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) r).var == local;
                        }
                        AbstractInsnNode then = next(c);
                        boolean kept = then != null && then.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) then).var == local;
                        if (moved && (kept || c.owner.contains("Mutable"))) return true;
                    }
                }
            }
            return false;
        }

        /** Whether a height of the method becomes an array index, a section number, a byte or a packed key: storage or a key of the old range. */
        boolean usesHeightAsKey() {
            for (int k = 0; k < insns.length; k++) {
                if (frames[k] == null) continue;
                int op = insns[k].getOpcode();
                if (op >= Opcodes.IALOAD && op <= Opcodes.SALOAD && fromHeight(stack(k, 0), new HashSet<>())) return true;
                if (op >= Opcodes.IASTORE && op <= Opcodes.SASTORE && fromHeight(stack(k, 1), new HashSet<>())) return true;
                if (op == Opcodes.IMUL && (pushes(stack(k, 0), 256) || pushes(stack(k, 1), 256))) return true;
                if (op == Opcodes.I2B && fromHeight(stack(k, 0), new HashSet<>())) return true;
                if ((op == Opcodes.IAND && pushes(stack(k, 0), 255) || (op == Opcodes.ISHR || op == Opcodes.IUSHR) && pushes(stack(k, 0), 4)
                        || op == Opcodes.IDIV && pushes(stack(k, 0), 16)) && fromHeight(stack(k, 1), new HashSet<>())) return true;
            }
            return false;
        }

        private static boolean pushes(SourceValue v, int constant) {
            if (v.insns.size() != 1) return false;
            AbstractInsnNode s = v.insns.iterator().next();
            return s instanceof IntInsnNode push && push.operand == constant || constant == 4 && s.getOpcode() == Opcodes.ICONST_4;
        }

        /** Whether an int is computed from a getY() (through locals and int arithmetic). */
        private boolean fromHeight(SourceValue v, Set<AbstractInsnNode> seen) {
            for (AbstractInsnNode s : v.insns) {
                if (!seen.add(s)) continue;
                if (isGetY(s, names)) return true;
                int k = at(s), op = s.getOpcode();
                if (k < 0 || frames[k] == null) continue;
                if (op == Opcodes.ILOAD) {
                    if (fromHeight(frames[k].getLocal(((VarInsnNode) s).var), seen)) return true;
                } else if (op == Opcodes.IINC) {
                    if (fromHeight(frames[k].getLocal(((org.objectweb.asm.tree.IincInsnNode) s).var), seen)) return true;
                } else if (op == Opcodes.ISTORE || op == Opcodes.INEG) {
                    if (fromHeight(stack(k, 0), seen)) return true;
                } else if (op == Opcodes.IADD || op == Opcodes.ISUB || op == Opcodes.IMUL || op == Opcodes.IDIV || op == Opcodes.IREM || op == Opcodes.ISHL
                        || op == Opcodes.ISHR || op == Opcodes.IUSHR || op == Opcodes.IAND || op == Opcodes.IOR || op == Opcodes.IXOR) {
                    if (fromHeight(stack(k, 0), seen) || fromHeight(stack(k, 1), seen)) return true;
                }
            }
            return false;
        }
    }
}
