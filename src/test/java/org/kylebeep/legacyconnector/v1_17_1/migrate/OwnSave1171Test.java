package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mod's block entity of 1.14.4 to 1.17.1 with a {@code save(tag)} of its own, called by the mod itself ({@code getUpdateTag() { return save(new
 * CompoundTag()); }}): translated by the loader's pass and run against the game's classes.
 */
class OwnSave1171Test implements Opcodes {
    private static final String BE = "net/minecraft/world/level/block/entity/BlockEntity", CT = "net/minecraft/nbt/CompoundTag", SAVE = "(L" + CT + ";)L" + CT + ";";
    private static final BlockPos AT = new BlockPos(7, 65, -9);
    private static int made;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** What the test asks of the translated class. */
    public interface Tank {
        CompoundTag note(CompoundTag tag);

        Function<CompoundTag, CompoundTag> writer();
    }

    private static BlockEntity tank(String version) throws Exception {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "testmod/Tank" + ++made;
        c.superName = BE;
        c.interfaces.add(Type.getInternalName(Tank.class));
        String init = Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(BlockEntityType.class), Type.getType(BlockPos.class), Type.getType(BlockState.class));
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", init, null, null);
        for (int i = 0; i < 4; i++) m.visitVarInsn(ALOAD, i);
        m.visitMethodInsn(INVOKESPECIAL, BE, "<init>", init, false);
        m.visitInsn(RETURN);
        c.methods.add(m);
        m = new MethodNode(ACC_PUBLIC, "save", SAVE, null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESPECIAL, BE, "save", SAVE, false);
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 1);
        m.visitLdcInsn("held");
        m.visitIntInsn(SIPUSH, 300);
        m.visitMethodInsn(INVOKEVIRTUAL, CT, "putInt", "(Ljava/lang/String;I)V", false);
        m.visitVarInsn(ALOAD, 1);
        m.visitInsn(ARETURN);
        c.methods.add(m);
        m = new MethodNode(ACC_PUBLIC, "note", SAVE, null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEVIRTUAL, c.name, "save", SAVE, false);
        m.visitInsn(ARETURN);
        c.methods.add(m);
        m = new MethodNode(ACC_PUBLIC, "writer", "()Ljava/util/function/Function;", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitInvokeDynamicInsn("apply", "(L" + c.name + ";)Ljava/util/function/Function;", new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                        + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false), Type.getMethodType("(Ljava/lang/Object;)Ljava/lang/Object;"),
                new Handle(H_INVOKEVIRTUAL, c.name, "save", SAVE, false), Type.getMethodType(SAVE));
        m.visitInsn(ARETURN);
        c.methods.add(m);
        return (BlockEntity) OneCall1201.define(version, c).getConstructor(BlockEntityType.class, BlockPos.class, BlockState.class)
                .newInstance(BlockEntityType.BARREL, AT, Blocks.BARREL.defaultBlockState());
    }

    private static void whole(CompoundTag tag) {
        assertEquals(300, tag.getInt("held"));
        assertEquals("minecraft:barrel", tag.getString("id"));
        assertEquals(AT, BlockEntity.getPosFromTag(tag));
        assertEquals(4, tag.getCompound("NeoForgeData").getInt("extra"), "what other mods keep in it");
        BlockEntity again = BlockEntity.loadStatic(AT, Blocks.BARREL.defaultBlockState(), tag, MigrateContext.provider());
        assertSame(BlockEntityType.BARREL, again.getType());
        assertEquals(4, again.getPersistentData().getInt("extra"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.15.2", "1.16.5", "1.17.1"})
    void theModsOwnCallAnswersTheWholeBlockEntity(String version) throws Exception {
        BlockEntity be = tank(version);
        be.getPersistentData().putInt("extra", 4);
        CompoundTag given = new CompoundTag();
        assertSame(given, ((Tank) be).note(given), "the same tag, as the mod's method answered it");
        whole(given);
        whole(((Tank) be).writer().apply(new CompoundTag()));
        whole((CompoundTag) OneCall1201.virtual(version, BE, "save", SAVE, be, new CompoundTag()));
    }

    /** The world's saving calls the same method and writes the id and position itself; an item's or a copy's data has none. */
    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.16.5", "1.17.1"})
    void theGamesOwnSavingStaysAsItIs(String version) throws Exception {
        BlockEntity be = tank(version);
        CompoundTag data = be.saveWithoutMetadata(MigrateContext.provider());
        assertEquals(300, data.getInt("held"));
        for (String key : new String[] {"id", "x", "y", "z"}) assertFalse(data.contains(key), key);
        CompoundTag full = be.saveWithFullMetadata(MigrateContext.provider());
        assertEquals("minecraft:barrel", full.getString("id"));
        assertTrue(full.contains("x"));
    }

    /** What the mod's method wrote after the game's part is the mod's. */
    @ParameterizedTest
    @ValueSource(strings = {"id", "x"})
    void whatTheModWroteStays(String key) {
        BlockEntity be = BlockEntityType.BARREL.create(AT, Blocks.BARREL.defaultBlockState());
        CompoundTag tag = new CompoundTag();
        tag.putString(key, "own");
        assertEquals("own", BlockEntities1171.ownSave(be, tag, tag).getString(key));
        assertEquals(null, BlockEntities1171.ownSave(be, tag, null));
    }
}
