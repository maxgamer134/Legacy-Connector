package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.LeavingChunk;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import testmod1710.Machines1710;

/** A chunk that nobody needs fully loaded any more is there for reads until its unload event: needed again before that it is the same one, without a load event. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LeavingChunk1710Test {
    private static final int CX = LeavingChunk.X, CZ = LeavingChunk.Z, X = CX * 16 + 3, Y = 30, Z = CZ * 16 + 5;
    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, net.minecraft.world.level.block.Blocks.STONE).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private final Machines1710.Part part = new Machines1710.Part();
    private LeavingChunk chunks;
    private World world;

    @BeforeEach
    void aMachineInAChunk() throws Exception {
        var level = BlocksLevel.of(LeavingChunk.blocks(X, Z)).withServer();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        // the land around the spawn point stayed loaded: this chunk is far from it
        Allocated.set(level, net.minecraft.world.level.Level.class, "levelData", java.lang.reflect.Proxy.newProxyInstance(LeavingChunk1710Test.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.storage.ServerLevelData.class}, (data, asked, with) -> {
                    if (asked.getName().equals("getSpawnPos")) return new BlockPos(10000, 64, 10000);
                    throw new AssertionError(asked.toString());
                }));
        chunks = LeavingChunk.of(level);
        var host = new LegacyBlockEntity(new BlockPos(X, Y, Z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        host.setLevel(level);
        host.replaceLegacy(part);
        chunks.put(host);
        world = World.mcc$wrap(level);
        part.setWorldObj(world);
        part.xCoord = X;
        part.yCoord = Y;
        part.zCoord = Z;
    }

    @Test
    void thePartOfAMachineJoinsAgain() {
        Set<Machines1710.Part> alone = new HashSet<>(Set.of(part));
        chunks.isOnItsWay(); // and the chunk beside it went, with the rest of the machine
        Machines1710.join(alone, world);
        chunks.isNeeded(); // the same tile entity goes on, nobody tells it
        assertNotNull(part.machine, "a part without its machine for as long as the chunk stays");
    }

    @Test
    void aPartThatIsGoneIsForgotten() throws Exception {
        chunks.isGone();
        Machines1710.join(new HashSet<>(Set.of(part)), world);
        assertNull(part.machine);
    }

    @Test
    void everyQuestionAgreesWithWhatAReadFinds() throws Exception {
        everybodySays(true, "needed");
        chunks.isOnItsWay();
        everybodySays(true, "on its way");
        assertSame(part, world.getTileEntity(X, Y, Z));
        assertNull(world.getTileEntity(X, Y + 1, Z));
        chunks.isDropped();
        everybodySays(true, "dropped, not saved yet");
        chunks.isGone();
        everybodySays(false, "gone");
        chunks.isNeeded();
        everybodySays(true, "needed again");
    }

    private void everybodySays(boolean there, String when) {
        assertEquals(there, world.getBlock(X, Y, Z) != Blocks.air, "a block, " + when);
        assertEquals(!there, world.isAirBlock(X, Y, Z), "isAirBlock, " + when);
        assertEquals(there, world.getChunkProvider().chunkExists(CX, CZ), "the provider, " + when);
        assertEquals(there, world.chunkExists(CX, CZ), "World.chunkExists, " + when);
        assertEquals(there, world.blockExists(X, Y, Z), "blockExists, " + when);
        assertEquals(there, world.checkChunksExist(X, Y, Z, X, Y, Z), "checkChunksExist, " + when);
        assertEquals(there ? 41 : 0, world.getHeightValue(X, Z), "getHeightValue, " + when);
        assertFalse(world.chunkExists(CX + 1, CZ), "the next chunk, " + when);
        var up = legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP;
        assertEquals(there, world.isSideSolid(X, Y, Z, up, false), "isSideSolid, " + when);
        assertEquals(!there, world.isSideSolid(X, 50, Z, up, true), "isSideSolid of air, " + when);
        assertEquals(there, world.isBlockNormalCubeDefault(X, Y, Z, false), "isBlockNormalCubeDefault, " + when);
        assertEquals(there, world.isBlockFullCube(X, Y, Z), "isBlockFullCube, " + when);
        assertEquals(there ? 15 : 0, world.isBlockProvidingPowerTo(CX * 16 + 9, 41, CZ * 16 + 9, 1), "isBlockProvidingPowerTo, " + when);
    }

    /** The game saves the chunk when it lets go of it, if it is marked, and marks it itself only while it hands it out. */
    @Test
    void whatAModPutsIntoATileThereIsSaved() {
        chunks.isOnItsWay();
        chunks.chunk().setUnsaved(false);
        world.getBlock(X, Y, Z);
        assertFalse(chunks.chunk().isUnsaved(), "a block read changes nothing");
        world.getTileEntity(X, Y, Z);
        assertTrue(chunks.chunk().isUnsaved());
        chunks.chunk().setUnsaved(false);
        world.markTileEntityChunkModified(X, Y, Z, part); // of a tile entity the mod kept
        assertTrue(chunks.chunk().isUnsaved());
    }

    /** The game takes the mark off when it begins to save and does not look again: what comes after that needs a second save, at the latest when it lets go. */
    @Test
    void whatIsPutInAfterTheGameHasBegunToSaveIsSavedOnceMore() {
        chunks.isOnItsWay();
        assertSame(part, world.getTileEntity(X, Y, Z));
        chunks.chunk().setUnsaved(false); // the save; now the mod puts something into the part it still has and tells nobody
        org.kylebeep.legacyconnector.core.UnchangedChunkSaves.unloading(chunks.chunk());
        assertTrue(chunks.chunk().isUnsaved(), "an old mod's own tile entity");
    }

    @Test
    void aNoteBlockThereIsHandedOutWithoutWaiting() {
        chunks.isOnItsWay();
        ((org.kylebeep.legacyconnector.BlocksLevel) world.mcc$level()).asksItsChunks = true;
        assertTrue(world.getTileEntity(LeavingChunk.X * 16 + 9, 42, LeavingChunk.Z * 16 + 9) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote);
    }

    @Test
    void aChestThereIsHandedOutWithoutWaiting() {
        var level = (org.kylebeep.legacyconnector.BlocksLevel) world.mcc$level();
        var chest = new net.minecraft.world.level.block.entity.ChestBlockEntity(new BlockPos(X, Y + 2, Z), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        chest.setLevel(level);
        chunks.put(chest);
        chunks.isOnItsWay();
        level.asksItsChunks = true;
        assertTrue(world.getTileEntity(X, Y + 2, Z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest);
    }

    /** The old games made it at this question: a mod had taken it away and left the block. */
    @Test
    void aBlockThereWithoutItsTileGetsOne() {
        var level = (org.kylebeep.legacyconnector.BlocksLevel) world.mcc$level();
        var at = new BlockPos(X, Y + 2, Z);
        chunks.put(at, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        chunks.isOnItsWay();
        level.asksItsChunks = true;
        var made = world.getTileEntity(X, Y + 2, Z);
        assertTrue(made instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest, String.valueOf(made));
        assertNotNull(chunks.chunk().getBlockEntities().get(at), "the chunk has it and saves it");
        assertTrue(chunks.chunk().isUnsaved());
    }

    @Test
    void aTileThereWhoseDataStillWaitIsRead() {
        var level = (org.kylebeep.legacyconnector.BlocksLevel) world.mcc$level();
        var at = new BlockPos(X, Y + 2, Z);
        var data = new net.minecraft.nbt.CompoundTag();
        data.putString("id", "minecraft:chest");
        var stack = new net.minecraft.nbt.CompoundTag();
        stack.putByte("Slot", (byte) 4);
        stack.putString("id", "minecraft:diamond");
        stack.putInt("count", 3);
        var stacks = new net.minecraft.nbt.ListTag();
        stacks.add(stack);
        data.put("Items", stacks);
        chunks.waits(at, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), data);
        chunks.isOnItsWay();
        level.asksItsChunks = true;
        var chest = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(X, Y + 2, Z);
        assertNotNull(chest);
        var is = ((net.minecraft.world.level.block.entity.ChestBlockEntity) chunks.chunk().getBlockEntities().get(at)).getItem(4);
        assertTrue(is.is(net.minecraft.world.item.Items.DIAMOND) && is.getCount() == 3, is.toString());
        assertNotNull(chest.getStackInSlot(4));
    }

    @Test
    void theGamesOwnChestIsSavedOnceMoreToo() {
        var chest = new BlockPos(X, Y + 2, Z);
        chunks.isOnItsWay();
        chunks.chunk().setUnsaved(false);
        org.kylebeep.legacyconnector.core.ChunkSaveMarks.changed((net.minecraft.world.level.Level) world.mcc$level(), chest);
        assertTrue(chunks.chunk().isUnsaved());
        chunks.isGone();
        chunks.chunk().setUnsaved(false);
        org.kylebeep.legacyconnector.core.ChunkSaveMarks.changed((net.minecraft.world.level.Level) world.mcc$level(), chest);
        assertFalse(chunks.chunk().isUnsaved(), "the game has let go of it");
    }
}
