package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** {@link PosHeightChecks}: a position's hard-coded 0..255 check asks the caller's level, an offset's sign test stays (#727). */
class PosHeightChecksTest implements Opcodes {
    private static final String POS = "net/minecraft/core/BlockPos", LEVEL = "net/minecraft/world/level/Level";
    private static final String CONTEXT = "net/minecraft/world/item/context/BlockPlaceContext";
    private static final String STATE = "net/minecraft/world/level/block/state/BlockState";

    /** One static method {@code (desc)Z}: the code before the checks, then {@code return <checks passed>}. */
    private static ClassNode mod(String desc, int access, Consumer<MethodVisitor> before, int posSlot, Consumer<MethodVisitor> loadPos, int... limits) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(V1_8, ACC_PUBLIC, "test/Placer", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(access, "check", desc, null, null);
        mv.visitCode();
        if (before != null) before.accept(mv);
        Label no = new Label();
        for (int limit : limits) {
            if (loadPos != null) loadPos.accept(mv);
            else mv.visitVarInsn(ALOAD, posSlot);
            mv.visitMethodInsn(INVOKEVIRTUAL, POS, "getY", "()I", false);
            if (limit == 0) {
                mv.visitJumpInsn(IFLT, no);
            } else {
                mv.visitIntInsn(SIPUSH, limit);
                mv.visitJumpInsn(limit == 256 ? IF_ICMPGE : IF_ICMPGT, no);
            }
        }
        mv.visitInsn(ICONST_1);
        mv.visitInsn(IRETURN);
        mv.visitLabel(no);
        mv.visitInsn(ICONST_0);
        mv.visitInsn(IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(node, 0);
        return node;
    }

    private static void readBlock(MethodVisitor mv, int levelSlot, int posSlot) {
        mv.visitVarInsn(ALOAD, levelSlot);
        mv.visitVarInsn(ALOAD, posSlot);
        mv.visitMethodInsn(INVOKEVIRTUAL, LEVEL, "getBlockState", "(L" + POS + ";)L" + STATE + ";", false);
        mv.visitInsn(POP);
    }

    private static MethodInsnNode helper(ClassNode node, String name) {
        for (AbstractInsnNode in : node.methods.get(0).instructions) {
            if (in instanceof MethodInsnNode c && c.owner.equals(PosHeightChecks.HELPER_1165) && c.name.equals(name)) return c;
        }
        return null;
    }

    private static void verify(ClassNode node) throws Exception {
        MethodNode m = node.methods.get(0);
        new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
    }

    @Test
    void aPlacementCheckAsksTheContextsLevel() throws Exception {
        // canPlaceAt(context, pos): context.getLevel().getBlockState(pos)... && pos.getY() < 256 && pos.getY() >= 0
        ClassNode node = mod("(L" + CONTEXT + ";L" + POS + ";)Z", ACC_PUBLIC | ACC_STATIC, mv -> {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitMethodInsn(INVOKEVIRTUAL, CONTEXT, "getLevel", "()L" + LEVEL + ";", false);
            mv.visitVarInsn(ALOAD, 1);
            mv.visitMethodInsn(INVOKEVIRTUAL, LEVEL, "getBlockState", "(L" + POS + ";)L" + STATE + ";", false);
            mv.visitInsn(POP);
        }, 1, null, 256, 0);
        assertEquals(2, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        MethodInsnNode bottom = helper(node, "bottom");
        assertTrue(bottom.getPrevious() instanceof MethodInsnNode c && c.name.equals("getLevel") && c.getPrevious() instanceof VarInsnNode v && v.var == 0,
                "the context's level answers");
        assertEquals(IF_ICMPLT, bottom.getNext().getOpcode());
        assertEquals(IF_ICMPGE, helper(node, "top").getNext().getOpcode());
        verify(node);
        assertEquals(0, PosHeightChecks.apply(node, PosHeightChecks.MODERN), "nothing left to rewrite");
    }

    @Test
    void theLevelParameterAnswersAndTheHighestYIsOneBelowTheTop() throws Exception {
        ClassNode node = mod("(L" + CONTEXT + ";L" + LEVEL + ";L" + POS + ";)Z", ACC_PUBLIC | ACC_STATIC, mv -> readBlock(mv, 1, 2), 2, null, 255);
        assertEquals(1, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        assertTrue(helper(node, "lastY").getPrevious() instanceof VarInsnNode v && v.var == 1, "the level before the context");
        verify(node);
    }

    /** {@code if (getter instanceof Level l) l.getBlockState(pos); ... pos.getY() < 0}: the check also runs for a getter that is no level (HBM's cables, #114). */
    @Test
    void aCastOfAnotherBranchIsNotRepeatedAtTheCheck() throws Exception {
        ClassNode node = mod("(Lnet/minecraft/world/level/BlockGetter;L" + POS + ";)Z", ACC_PUBLIC | ACC_STATIC, mv -> {
            Label noLevel = new Label();
            mv.visitVarInsn(ALOAD, 0);
            mv.visitTypeInsn(INSTANCEOF, LEVEL);
            mv.visitJumpInsn(IFEQ, noLevel);
            mv.visitVarInsn(ALOAD, 0);
            mv.visitTypeInsn(CHECKCAST, LEVEL);
            mv.visitVarInsn(ALOAD, 1);
            mv.visitMethodInsn(INVOKEVIRTUAL, LEVEL, "getBlockState", "(L" + POS + ";)L" + STATE + ";", false);
            mv.visitInsn(POP);
            mv.visitLabel(noLevel);
        }, 1, null, 0, 255);
        assertEquals(2, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        assertTrue(helper(node, "bottom").getPrevious() instanceof VarInsnNode v && v.var == 0, "the getter itself is asked");
        assertTrue(helper(node, "lastY").getPrevious() instanceof VarInsnNode v && v.var == 0, "the getter itself is asked");
        verify(node);
    }

    @Test
    void aPositionTheContextGivesIsAPlace() throws Exception {
        ClassNode node = mod("(L" + CONTEXT + ";)Z", ACC_PUBLIC | ACC_STATIC, null, 0, mv -> {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitMethodInsn(INVOKEVIRTUAL, CONTEXT, "getClickedPos", "()L" + POS + ";", false);
        }, 0);
        assertEquals(1, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        verify(node);
    }

    @Test
    void anOffsetKeepsItsSignTest() {
        // a relative position beside a real one: only the real one is read from the level
        ClassNode node = mod("(L" + LEVEL + ";L" + POS + ";L" + POS + ";)Z", ACC_PUBLIC | ACC_STATIC, mv -> readBlock(mv, 0, 1), 2, null, 0);
        assertEquals(0, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        assertNull(helper(node, "bottom"));
    }

    /** Rewritten checks of {@code (Level, BlockPos, int[])} code that reads a block at the position, runs {@code more} and tests y >= 0. */
    private static int rewrittenBeside(Consumer<MethodVisitor> more) {
        ClassNode node = mod("(L" + LEVEL + ";L" + POS + ";[I)Z", ACC_PUBLIC | ACC_STATIC, mv -> {
            readBlock(mv, 0, 1);
            more.accept(mv);
        }, 1, null, 0);
        return PosHeightChecks.apply(node, PosHeightChecks.MODERN);
    }

    private static void y(MethodVisitor mv) {
        mv.visitVarInsn(ALOAD, 1);
        mv.visitMethodInsn(INVOKEVIRTUAL, POS, "getY", "()I", false);
    }

    @Test
    void aCheckThatGuardsAnArrayStays() {
        assertEquals(1, rewrittenBeside(mv -> { }), "the same code without storage is rewritten");
        assertEquals(0, rewrittenBeside(mv -> {
            // data[pos.getY() << 4 | 3]
            mv.visitVarInsn(ALOAD, 2);
            y(mv);
            mv.visitInsn(ICONST_4);
            mv.visitInsn(ISHL);
            mv.visitInsn(ICONST_3);
            mv.visitInsn(IOR);
            mv.visitInsn(IALOAD);
            mv.visitInsn(POP);
        }));
        assertEquals(0, rewrittenBeside(mv -> {
            // int y = pos.getY(); heights[y] = 1
            y(mv);
            mv.visitVarInsn(ISTORE, 3);
            mv.visitVarInsn(ALOAD, 2);
            mv.visitVarInsn(ILOAD, 3);
            mv.visitInsn(ICONST_1);
            mv.visitInsn(IASTORE);
        }));
    }

    @Test
    void aCheckBesideASectionNumberOrTheSectionArrayStays() {
        assertEquals(0, rewrittenBeside(mv -> {
            y(mv);
            mv.visitInsn(ICONST_4);
            mv.visitInsn(ISHR);
            mv.visitInsn(POP);
        }));
        assertEquals(0, rewrittenBeside(mv -> {
            mv.visitInsn(ACONST_NULL);
            mv.visitMethodInsn(INVOKEVIRTUAL, "net/minecraft/world/level/chunk/LevelChunk", "getSections", "()[Lnet/minecraft/world/level/chunk/LevelChunkSection;", false);
            mv.visitInsn(POP);
        }));
    }

    @Test
    void aCheckBesideAChunkPrimerStays() {
        assertEquals(0, rewrittenBeside(mv -> {
            mv.visitInsn(ACONST_NULL);
            mv.visitInsn(ICONST_0);
            mv.visitInsn(ICONST_0);
            mv.visitInsn(ICONST_0);
            mv.visitMethodInsn(INVOKEVIRTUAL, "net/minecraft/world/chunk/ChunkPrimer", "getBlockState", "(III)Ljava/lang/Object;", false);
            mv.visitInsn(POP);
        }));
    }

    @Test
    void aHeightKeptInAByteKeepsItsRange() {
        assertEquals(0, rewrittenBeside(mv -> {
            y(mv);
            mv.visitInsn(I2B);
            mv.visitInsn(POP);
        }));
        assertEquals(0, rewrittenBeside(mv -> {
            y(mv);
            mv.visitIntInsn(SIPUSH, 255);
            mv.visitInsn(IAND);
            mv.visitInsn(POP);
        }));
    }

    /** EnderIO's fires: the dimension is packed into y, 256 apart, and 0..255 means "of this dimension". */
    @Test
    void aPositionThatPacksADimensionIntoItsHeightKeepsItsRange() {
        assertEquals(0, rewrittenBeside(mv -> {
            mv.visitInsn(ICONST_M1);
            mv.visitIntInsn(SIPUSH, 256);
            mv.visitInsn(IMUL);
            mv.visitInsn(POP);
        }));
    }

    @Test
    void aCheckWhetherAPositionWasSetStays() {
        assertEquals(0, rewrittenBeside(mv -> {
            mv.visitFieldInsn(GETSTATIC, POS, "ZERO", "L" + POS + ";");
            mv.visitVarInsn(ASTORE, 1);
        }));
        assertEquals(0, rewrittenBeside(mv -> {
            mv.visitTypeInsn(NEW, POS);
            mv.visitInsn(DUP);
            mv.visitInsn(ICONST_0);
            mv.visitInsn(ICONST_M1);
            mv.visitInsn(ICONST_0);
            mv.visitMethodInsn(INVOKESPECIAL, POS, "<init>", "(III)V", false);
            mv.visitVarInsn(ASTORE, 1);
        }));
    }

    /** {@code while (pos.getY() > 0 && level.getBlockState(pos) == null) pos = pos.below();} in a method of the name. */
    private static ClassNode search(String name) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(V1_8, ACC_PUBLIC, "test/Search", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(ACC_PUBLIC, name, "(L" + LEVEL + ";L" + POS + ";)V", null, null);
        mv.visitCode();
        Label top = new Label(), end = new Label();
        mv.visitLabel(top);
        mv.visitVarInsn(ALOAD, 2);
        mv.visitMethodInsn(INVOKEVIRTUAL, POS, "getY", "()I", false);
        mv.visitJumpInsn(IFLE, end);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitVarInsn(ALOAD, 2);
        mv.visitMethodInsn(INVOKEVIRTUAL, LEVEL, "getBlockState", "(L" + POS + ";)L" + STATE + ";", false);
        mv.visitJumpInsn(IFNONNULL, end);
        mv.visitVarInsn(ALOAD, 2);
        mv.visitMethodInsn(INVOKEVIRTUAL, POS, "below", "()L" + POS + ";", false);
        mv.visitVarInsn(ASTORE, 2);
        mv.visitJumpInsn(GOTO, top);
        mv.visitLabel(end);
        mv.visitInsn(RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(node, 0);
        return node;
    }

    @Test
    void aSearchThatRunsEveryTickKeepsItsLength() throws Exception {
        assertEquals(0, PosHeightChecks.apply(search("tick"), PosHeightChecks.MODERN));
        assertEquals(0, PosHeightChecks.apply(search("onEntityItemUpdate"), PosHeightChecks.MODERN));
        ClassNode once = search("findGround");
        assertEquals(1, PosHeightChecks.apply(once, PosHeightChecks.MODERN));
        verify(once);
    }

    /** A teleporter searches its own world; the entity it is given is still in the world it leaves. */
    @Test
    void theLevelThePositionIsReadFromIsAskedNotAnotherOneAtHand() throws Exception {
        String entity = "net/minecraft/world/entity/Entity";
        ClassNode node = mod("(L" + entity + ";L" + POS + ";)Z", ACC_PUBLIC, mv -> {
            mv.visitVarInsn(ALOAD, 0);
            mv.visitFieldInsn(GETFIELD, "test/Placer", "world", "L" + LEVEL + ";");
            mv.visitVarInsn(ALOAD, 2);
            mv.visitMethodInsn(INVOKEVIRTUAL, LEVEL, "getBlockState", "(L" + POS + ";)L" + STATE + ";", false);
            mv.visitInsn(POP);
        }, 2, null, 0);
        assertEquals(1, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        AbstractInsnNode field = helper(node, "bottom").getPrevious();
        assertTrue(field instanceof org.objectweb.asm.tree.FieldInsnNode f && f.name.equals("world"));
        assertTrue(field.getPrevious() instanceof VarInsnNode v && v.var == 0);
        verify(node);
    }

    @Test
    void the1122FamilyHasItsOwnNamesAndHelper() throws Exception {
        String p = LegacyVersion.V1_12_2.linkPrefix();
        String world = p + "net/minecraft/world/World", pos = p + "net/minecraft/util/math/BlockPos";
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(V1_8, ACC_PUBLIC, "test/Placer1122", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(ACC_PUBLIC, "check", "(L" + world + ";L" + pos + ";)Z", null, null);
        mv.visitCode();
        Label no = new Label();
        mv.visitVarInsn(ALOAD, 1);
        mv.visitVarInsn(ALOAD, 2);
        mv.visitMethodInsn(INVOKEVIRTUAL, world, "isAirBlock", "(L" + pos + ";)Z", false);
        mv.visitJumpInsn(IFEQ, no);
        mv.visitVarInsn(ALOAD, 2);
        mv.visitMethodInsn(INVOKEVIRTUAL, pos, "getY", "()I", false);
        mv.visitJumpInsn(IFLT, no);
        mv.visitInsn(ICONST_1);
        mv.visitInsn(IRETURN);
        mv.visitLabel(no);
        mv.visitInsn(ICONST_0);
        mv.visitInsn(IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(node, 0);
        assertEquals(0, PosHeightChecks.apply1122(node, LegacyVersion.V1_7_10));
        assertEquals(1, PosHeightChecks.apply1122(node, LegacyVersion.V1_12_2));
        boolean found = false;
        for (AbstractInsnNode in : node.methods.get(0).instructions) found |= in instanceof MethodInsnNode c && c.owner.equals(PosHeightChecks.HELPER_1122);
        assertTrue(found);
        verify(node);
    }

    private static final String OLD = LegacyVersion.V1_12_2.linkPrefix() + "net/minecraft/";
    private static final String OLD_WORLD = OLD + "world/World", OLD_POS = OLD + "util/math/BlockPos";

    /** BuildCraft 8's {@code TileQuarry}: {@code int bottom = top - depth; if (world.isOutsideBuildHeight(new BlockPos(x, bottom, z))) bottom = zero; return bottom;}. */
    private static ClassNode quarry(int zero, int askedSlot, Consumer<MethodVisitor> inBranch) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(V1_8, ACC_PUBLIC, "test/Quarry", null, OLD + "tileentity/TileEntity", null);
        MethodVisitor mv = cw.visitMethod(ACC_PUBLIC, "bottom", "(IIII)I", null, null);
        mv.visitCode();
        mv.visitVarInsn(ILOAD, 2);
        mv.visitVarInsn(ILOAD, 4);
        mv.visitInsn(ISUB);
        mv.visitVarInsn(ISTORE, 5);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitFieldInsn(GETFIELD, "test/Quarry", "world", "L" + OLD_WORLD + ";");
        mv.visitTypeInsn(NEW, OLD_POS);
        mv.visitInsn(DUP);
        mv.visitVarInsn(ILOAD, 1);
        mv.visitVarInsn(ILOAD, askedSlot);
        mv.visitVarInsn(ILOAD, 3);
        mv.visitMethodInsn(INVOKESPECIAL, OLD_POS, "<init>", "(III)V", false);
        mv.visitMethodInsn(INVOKEVIRTUAL, OLD_WORLD, "isOutsideBuildHeight", "(L" + OLD_POS + ";)Z", false);
        Label inside = new Label();
        mv.visitJumpInsn(IFEQ, inside);
        Label line = new Label(); // the compiler numbers the next source line here
        mv.visitLabel(line);
        mv.visitLineNumber(12, line);
        mv.visitInsn(ICONST_0 + zero);
        mv.visitVarInsn(ISTORE, 5);
        if (inBranch != null) inBranch.accept(mv);
        mv.visitLabel(inside);
        mv.visitVarInsn(ILOAD, 5);
        mv.visitInsn(IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(node, 0);
        return node;
    }

    @Test
    void aHeightOutsideTheWorldBecomesItsRealBottom() throws Exception {
        ClassNode node = quarry(0, 5, null);
        assertEquals(1, PosHeightChecks.apply1122(node, LegacyVersion.V1_12_2));
        MethodInsnNode bottom = null;
        for (AbstractInsnNode in : node.methods.get(0).instructions) {
            assertTrue(in.getOpcode() != ICONST_0, "the old floor is gone");
            if (in instanceof MethodInsnNode c && c.owner.equals(PosHeightChecks.HELPER_1122)) bottom = c;
        }
        assertEquals("bottom", bottom.name);
        assertEquals(GETFIELD, bottom.getPrevious().getOpcode(), "the world that was asked");
        assertEquals(ISTORE, bottom.getNext().getOpcode());
        verify(node);
    }

    @Test
    void onlyTheHeightThatWasAskedForAndOnlyZero() {
        assertEquals(0, PosHeightChecks.apply1122(quarry(1, 5, null), LegacyVersion.V1_12_2), "1 is not the world's floor");
        assertEquals(0, PosHeightChecks.apply1122(quarry(0, 2, null), LegacyVersion.V1_12_2), "another height was asked about");
        assertEquals(0, PosHeightChecks.apply1122(quarry(0, 5, mv -> {
            mv.visitInsn(ICONST_0);
            mv.visitVarInsn(ISTORE, 4);
        }), LegacyVersion.V1_12_2), "the branch does more: 0 means something else");
        assertEquals(0, PosHeightChecks.apply1122(quarry(0, 5, null), LegacyVersion.V1_7_10));
    }

    private static final String TILE = "net/minecraft/world/level/block/entity/BlockEntity";

    /**
     * {@code (BlockEntity tile, BlockPos pos, boolean first)}: {@code if (first) read; if (pos.getY() < 0) return false; if (tile != null) read; return true;} where read is
     * {@code tile.getLevel().getBlockState(pos)}; with {@code always} the first read has no condition.
     */
    private static ClassNode guarded(boolean always) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(V1_8, ACC_PUBLIC, "test/Guarded", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "check", "(L" + TILE + ";L" + POS + ";Z)Z", null, null);
        Consumer<MethodVisitor> read = v -> {
            v.visitVarInsn(ALOAD, 0);
            v.visitMethodInsn(INVOKEVIRTUAL, TILE, "getLevel", "()L" + LEVEL + ";", false);
            v.visitVarInsn(ALOAD, 1);
            v.visitMethodInsn(INVOKEVIRTUAL, LEVEL, "getBlockState", "(L" + POS + ";)L" + STATE + ";", false);
            v.visitInsn(POP);
        };
        mv.visitCode();
        Label check = new Label(), high = new Label(), end = new Label();
        if (!always) {
            mv.visitVarInsn(ILOAD, 2);
            mv.visitJumpInsn(IFEQ, check);
        }
        read.accept(mv);
        mv.visitLabel(check);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitMethodInsn(INVOKEVIRTUAL, POS, "getY", "()I", false);
        mv.visitJumpInsn(IFGE, high);
        mv.visitInsn(ICONST_0);
        mv.visitInsn(IRETURN);
        mv.visitLabel(high);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitJumpInsn(IFNULL, end);
        read.accept(mv);
        mv.visitLabel(end);
        mv.visitInsn(ICONST_1);
        mv.visitInsn(IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(node, 0);
        return node;
    }

    /** The tile entity may be null where the check stands: it is given as it is, and the helper answers the old range for null. */
    @Test
    void aGetterThatDidNotAlwaysRunBeforeTheCheckIsNotRunThere() throws Exception {
        ClassNode node = guarded(false);
        assertEquals(1, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        assertTrue(helper(node, "bottom").getPrevious() instanceof VarInsnNode v && v.getOpcode() == ALOAD && v.var == 0, "the tile entity itself");
        verify(node);

        node = guarded(true);
        assertEquals(1, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        assertTrue(helper(node, "bottom").getPrevious() instanceof MethodInsnNode c && c.name.equals("getLevel"), "it ran on every way, so it has a level");
        verify(node);
    }

    /** A block entity's {@code int reach(int length)}: {@code Math.max(floor, Math.min(length or 64, this.<field>.getY() - 1))}. */
    private static ClassNode hanging(String prefix, String field, boolean constant, int floor) {
        String pos = prefix + (prefix.isEmpty() ? "net/minecraft/core/BlockPos" : "net/minecraft/util/math/BlockPos");
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(V1_8, ACC_PUBLIC, "test/Winch", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(ACC_PUBLIC, "reach", "(I)I", null, null);
        mv.visitCode();
        mv.visitInsn(ICONST_0 + floor);
        if (constant) mv.visitIntInsn(BIPUSH, 64);
        else mv.visitVarInsn(ILOAD, 1);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitFieldInsn(GETFIELD, "test/Winch", field, "L" + pos + ";");
        mv.visitMethodInsn(INVOKEVIRTUAL, pos, "getY", "()I", false);
        mv.visitInsn(ICONST_1);
        mv.visitInsn(ISUB);
        mv.visitMethodInsn(INVOKESTATIC, "java/lang/Math", "min", "(II)I", false);
        mv.visitMethodInsn(INVOKESTATIC, "java/lang/Math", "max", "(II)I", false);
        mv.visitInsn(IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(cw.toByteArray()).accept(node, 0);
        return node;
    }

    @Test
    void aLengthDownToTheBottomIsCountedFromTheRealOne() throws Exception {
        ClassNode node = hanging("", "worldPosition", false, 0);
        assertEquals(1, PosHeightChecks.apply(node, PosHeightChecks.MODERN));
        MethodInsnNode bottom = helper(node, "bottom");
        assertTrue(bottom.getPrevious() instanceof VarInsnNode v && v.var == 0, "the block entity itself is asked");
        assertEquals(ISUB, bottom.getNext().getOpcode());
        assertEquals("min", ((MethodInsnNode) bottom.getNext().getNext()).name);
        verify(node);
        assertEquals(0, PosHeightChecks.apply(node, PosHeightChecks.MODERN), "once only");
        ClassNode older = hanging(LegacyVersion.V1_12_2.linkPrefix(), "pos", false, 0);
        assertEquals(1, PosHeightChecks.apply1122(older, LegacyVersion.V1_12_2));
        verify(older);
    }

    @Test
    void aHeightKeptInItsRangeIsNoLength() {
        assertEquals(0, PosHeightChecks.apply(hanging("", "worldPosition", true, 0), PosHeightChecks.MODERN), "min(64, y - 1)");
        assertEquals(0, PosHeightChecks.apply(hanging("", "worldPosition", false, 1), PosHeightChecks.MODERN), "no floor of 0");
        assertEquals(0, PosHeightChecks.apply(hanging("", "offset", false, 0), PosHeightChecks.MODERN), "a position that may be an offset");
    }
}
