package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import testmod1710.Landed1710;

/** The tile entity of a newly placed block is told about its block once, when it knows its world and place; one that is loaded or set by a mod is not. */
class ToldTile1710Test {
    private static final BlockPos AT = new BlockPos(3, 64, 5);
    private static java.lang.reflect.Field type;
    private static Object before;
    private static Block modern;

    @BeforeAll
    static void bootstrap() throws Exception {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        var block = new Landed1710.NotesBlock();
        modern = LegacyBlockAdapter.create(block).block();
        block.mcc$modern = modern;
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE, modern).build(null));
        TileEntity.addMapping(Landed1710.Notes.class, "testmod_notes");
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private static LegacyBlockEntity host() {
        return new LegacyBlockEntity(AT, modern.defaultBlockState());
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return BlocksLevel.withTiles(Map.of(AT, modern.defaultBlockState()), false);
    }

    @Test
    void aNewOneIsToldOnceWhereItStands() throws Exception {
        var host = host();
        host.setLevel(level());
        var notes = assertInstanceOf(Landed1710.Notes.class, host.legacy());
        assertEquals(List.of("true 3,64,5"), notes.told);
        host.legacy();
        assertEquals(1, notes.told.size());
    }

    @Test
    void oneFromTheSavedDataIsNot() throws Exception {
        var host = host();
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("id", "testmod_notes");
        Allocated.set(host, LegacyBlockEntity.class, "pending", tag);
        host.setLevel(level());
        assertEquals(List.of(), assertInstanceOf(Landed1710.Notes.class, host.legacy()).told);
    }

    @Test
    void oneThatAModSetsIsNot() throws Exception {
        var host = host();
        host.setLevel(level());
        var notes = new Landed1710.Notes();
        host.replaceLegacy(notes);
        host.legacy();
        assertEquals(List.of(), notes.told);
    }
}
