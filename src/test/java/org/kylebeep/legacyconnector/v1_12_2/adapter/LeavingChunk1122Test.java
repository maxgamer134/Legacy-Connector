package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.LeavingChunk;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import testmod1122.Machines1122;

/** A chunk that nobody needs fully loaded any more is there for reads until its unload event: needed again before that it is the same one, without a load event. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LeavingChunk1122Test {
    private static final int CX = LeavingChunk.X, CZ = LeavingChunk.Z;
    private static final BlockPos AT = new BlockPos(CX * 16 + 3, 30, CZ * 16 + 5);
    private static final BlockPos LEVER = new BlockPos(CX * 16 + 9, 41, CZ * 16 + 9);
    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, Blocks.STONE).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    /** The provider asks where the world is saved. */
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path saves;
    private net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access;

    @org.junit.jupiter.api.AfterEach
    void close() throws Exception {
        access.close();
    }

    private final Machines1122.Part part = new Machines1122.Part();
    private LeavingChunk chunks;
    private World world;
    private ChunkProviderServer provider;

    @BeforeEach
    void aMachineInAChunk() throws Exception {
        var level = BlocksLevel.of(LeavingChunk.blocks(AT.getX(), AT.getZ())).withServer().withWorldData();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        access = net.minecraft.world.level.storage.LevelStorageSource.createDefault(saves).createAccess("a");
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "storageSource", access);
        chunks = LeavingChunk.of(level);
        var host = new Legacy1122BlockEntity(new net.minecraft.core.BlockPos(AT.getX(), AT.getY(), AT.getZ()), Blocks.STONE.defaultBlockState());
        host.setLevel(level);
        host.mcc$setLegacy(part);
        chunks.put(host);
        world = WorldBridge1122.wrap(level);
        part.setWorld(world);
        part.setPos(AT);
        provider = (ChunkProviderServer) world.getChunkProvider();
    }

    @Test
    void thePartOfAMachineJoinsAgain() {
        Set<Machines1122.Part> alone = new HashSet<>(Set.of(part));
        chunks.isOnItsWay(); // and the chunk beside it went, with the rest of the machine
        Machines1122.join(alone, world);
        chunks.isNeeded(); // the same tile entity goes on, nobody tells it
        assertNotNull(part.machine, "a part without its machine for as long as the chunk stays");
    }

    @Test
    void aPartThatIsGoneIsForgotten() {
        chunks.isGone();
        Machines1122.join(new HashSet<>(Set.of(part)), world);
        assertNull(part.machine);
    }

    @Test
    void everyQuestionAgreesWithWhatAReadFinds() throws Exception {
        everybodySays(true, "needed");
        chunks.isOnItsWay();
        everybodySays(true, "on its way");
        assertSame(part, world.getTileEntity(AT));
        assertNull(world.getTileEntity(AT.up()));
        assertNotNull(world.getTileEntity(LEVER.up()), "a note block");
        chunks.isDropped();
        everybodySays(true, "dropped, not saved yet");
        chunks.isGone();
        everybodySays(false, "gone");
        chunks.isNeeded();
        everybodySays(true, "needed again");
    }

    private void everybodySays(boolean there, String when) {
        assertEquals(!there, world.isAirBlock(AT), "a block, " + when);
        assertEquals(there, provider.chunkExists(CX, CZ), "chunkExists, " + when);
        assertEquals(there, provider.getLoadedChunk(CX, CZ) != null, "getLoadedChunk, " + when);
        assertEquals(there, world.isBlockLoaded(AT), "isBlockLoaded, " + when);
        assertEquals(there, world.isAreaLoaded(AT, 1), "isAreaLoaded, " + when);
        assertEquals(there ? 41 : 0, world.getHeight(AT.getX(), AT.getZ()), "getHeight, " + when);
        assertFalse(provider.chunkExists(CX + 1, CZ), "the next chunk, " + when);
        var up = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
        assertEquals(there, world.isSideSolid(AT, up, false), "isSideSolid, " + when);
        assertEquals(!there, world.isSideSolid(AT.up(20), up, true), "isSideSolid of air, " + when);
        assertEquals(there, world.isBlockNormalCube(AT, false), "isBlockNormalCube, " + when);
        assertEquals(there, world.isBlockFullCube(AT), "isBlockFullCube, " + when);
        assertEquals(there ? 15 : 0, world.getStrongPower(LEVER, up), "getStrongPower, " + when);
    }

    /** The game saves the chunk when it lets go of it, if it is marked, and marks it itself only while it hands it out. */
    @Test
    void whatAModPutsIntoATileThereIsSaved() {
        chunks.isOnItsWay();
        chunks.chunk().setUnsaved(false);
        world.getBlockState(AT);
        assertFalse(chunks.chunk().isUnsaved(), "a block read changes nothing");
        world.getTileEntity(AT);
        assertTrue(chunks.chunk().isUnsaved());
        chunks.chunk().setUnsaved(false);
        world.markChunkDirty(AT, part); // of a tile entity the mod kept
        assertTrue(chunks.chunk().isUnsaved());
    }

    /** The game takes the mark off when it begins to save and does not look again: what comes after that needs a second save, at the latest when it lets go. */
    @Test
    void whatIsPutInAfterTheGameHasBegunToSaveIsSavedOnceMore() {
        chunks.isOnItsWay();
        assertSame(part, world.getTileEntity(AT));
        chunks.chunk().setUnsaved(false); // the save; now the mod puts something into the part it still has and tells nobody
        org.kylebeep.legacyconnector.core.UnchangedChunkSaves.unloading(chunks.chunk());
        assertTrue(chunks.chunk().isUnsaved(), "an old mod's own tile entity");
    }

    @Test
    void aChestThereIsHandedOutWithoutWaiting() {
        var level = (org.kylebeep.legacyconnector.BlocksLevel) world.mcc$level();
        var chest = new net.minecraft.world.level.block.entity.ChestBlockEntity(new net.minecraft.core.BlockPos(AT.getX(), AT.getY() + 2, AT.getZ()), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        chest.setLevel(level);
        chunks.put(chest);
        chunks.isOnItsWay();
        level.asksItsChunks = true;
        assertTrue(world.getTileEntity(AT.up(2)) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest);
    }

    /** The old games made it at this question: a mod had taken it away and left the block. */
    @Test
    void aBlockThereWithoutItsTileGetsOne() {
        var level = (org.kylebeep.legacyconnector.BlocksLevel) world.mcc$level();
        var at = new net.minecraft.core.BlockPos(AT.getX(), AT.getY() + 2, AT.getZ());
        chunks.put(at, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        chunks.isOnItsWay();
        level.asksItsChunks = true;
        var made = world.getTileEntity(AT.up(2));
        assertTrue(made instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest, String.valueOf(made));
        assertNotNull(chunks.chunk().getBlockEntities().get(at), "the chunk has it and saves it");
        assertTrue(chunks.chunk().isUnsaved());
    }

    @Test
    void aTileThereWhoseDataStillWaitIsRead() {
        var level = (org.kylebeep.legacyconnector.BlocksLevel) world.mcc$level();
        var at = new net.minecraft.core.BlockPos(AT.getX(), AT.getY() + 2, AT.getZ());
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
        var chest = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(AT.up(2));
        assertNotNull(chest);
        var is = ((net.minecraft.world.level.block.entity.ChestBlockEntity) chunks.chunk().getBlockEntities().get(at)).getItem(4);
        assertTrue(is.is(net.minecraft.world.item.Items.DIAMOND) && is.getCount() == 3, is.toString());
        assertNotNull(chest.getStackInSlot(4));
    }

    @Test
    void theGamesOwnChestIsSavedOnceMoreToo() {
        var chest = new net.minecraft.core.BlockPos(AT.getX(), AT.getY() + 2, AT.getZ());
        chunks.isOnItsWay();
        chunks.chunk().setUnsaved(false);
        org.kylebeep.legacyconnector.core.ChunkSaveMarks.changed(world.mcc$level(), chest);
        assertTrue(chunks.chunk().isUnsaved());
        chunks.isGone();
        chunks.chunk().setUnsaved(false);
        org.kylebeep.legacyconnector.core.ChunkSaveMarks.changed(world.mcc$level(), chest);
        assertFalse(chunks.chunk().isUnsaved(), "the game has let go of it");
    }
}
