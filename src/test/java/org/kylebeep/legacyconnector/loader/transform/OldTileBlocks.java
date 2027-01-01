package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Blocks of a 1.16.5 mod with a block entity, translated by the loader's passes; they are lamps, for the state {@code lit}. */
public final class OldTileBlocks implements Opcodes {
    private static final String SUPER = "net/minecraft/world/level/block/RedstoneLampBlock", ME = Type.getInternalName(OldTileBlocks.class);
    private static final String INIT = Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(BlockBehaviour.Properties.class));
    private static int made;

    /** The worlds the blocks were given for a new block entity. */
    public static final List<BlockGetter> WORLDS = new ArrayList<>();

    public static final class Tile extends BlockEntity {
        Tile() {
            super(BlockEntityType.BARREL, BlockEntity1165.pos((Object) null), BlockEntity1165.state(null)); // the recorded place, as a translated super(TYPE)
        }

        @Override
        public boolean isValidBlockState(BlockState state) {
            return true;
        }
    }

    private OldTileBlocks() {}

    public static BlockEntity make(BlockGetter world) {
        WORLDS.add(world);
        return new Tile();
    }

    public static boolean lit(BlockState state) {
        return state.getValue(BlockStateProperties.LIT);
    }

    /** {@code hasTileEntity(state) { return lit; } createTileEntity(state, world) { return make(world); }}. */
    public static Block whenLit() {
        ClassNode c = block();
        MethodNode m = method(c, "hasTileEntity", BlockEntity1165Pass.HAS_DESC);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESTATIC, ME, "lit", BlockEntity1165Pass.HAS_DESC, false);
        m.visitInsn(IRETURN);
        m = method(c, "createTileEntity", BlockEntity1165Pass.CREATE_DESC);
        m.visitVarInsn(ALOAD, 2);
        m.visitMethodInsn(INVOKESTATIC, ME, "make", BlockEntity1165Pass.OLD_NEW_DESC, false);
        m.visitInsn(ARETURN);
        return define(c);
    }

    /** {@code createTileEntity(state, world) { return super.createTileEntity(state, world); }}, and {@code newBlockEntity(world)} of an old provider if asked. */
    public static Block superCreates(boolean provider) {
        ClassNode c = block();
        MethodNode m = method(c, "hasTileEntity", BlockEntity1165Pass.HAS_DESC);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESPECIAL, SUPER, "hasTileEntity", BlockEntity1165Pass.HAS_DESC, false);
        m.visitInsn(IRETURN);
        m = method(c, "createTileEntity", BlockEntity1165Pass.CREATE_DESC);
        for (int i = 0; i < 3; i++) m.visitVarInsn(ALOAD, i);
        m.visitMethodInsn(INVOKESPECIAL, SUPER, "createTileEntity", BlockEntity1165Pass.CREATE_DESC, false);
        m.visitInsn(ARETURN);
        if (provider) provides(c);
        return define(c);
    }

    /** An old provider and nothing else: {@code newBlockEntity(world) { return make(world); }}. */
    public static Block provider() {
        ClassNode c = block();
        provides(c);
        return define(c);
    }

    private static void provides(ClassNode c) {
        c.interfaces.add("net/minecraft/world/level/block/EntityBlock");
        MethodNode m = method(c, "newBlockEntity", BlockEntity1165Pass.OLD_NEW_DESC);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESTATIC, ME, "make", BlockEntity1165Pass.OLD_NEW_DESC, false);
        m.visitInsn(ARETURN);
    }

    private static MethodNode method(ClassNode c, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        c.methods.add(m);
        return m;
    }

    private static ClassNode block() {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "testmod/OldTile" + ++made;
        c.superName = SUPER;
        MethodNode m = method(c, "<init>", INIT);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESPECIAL, SUPER, "<init>", INIT, false);
        m.visitInsn(RETURN);
        return c;
    }

    private static Block define(ClassNode c) {
        BlockEntity1165Pass.apply(c, new Mc1201Hierarchy().add(c)); // the loader runs this pass beside the tables
        try {
            return (Block) OneCall1201.define("1.16.5", c).getConstructor(BlockBehaviour.Properties.class).newInstance(BlockBehaviour.Properties.of());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
