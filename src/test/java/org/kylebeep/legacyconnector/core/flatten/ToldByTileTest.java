package org.kylebeep.legacyconnector.core.flatten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What an old mod tells the tile entity of a head, a bed or a flower pot changes the block, which is one per kind today. */
class ToldByTileTest {
    private static final BlockPos AT = new BlockPos(5, 64, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A level that makes a new block entity for another block, or, as a chunk that is generated, keeps the old one's. */
    private static BlocksLevel level(BlockState state, boolean keeps) throws Exception {
        return BlocksLevel.withTiles(Map.of(AT, state), keeps);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aHeadOf1122(boolean keeps) throws Exception {
        var level = level(Blocks.SKELETON_SKULL.defaultBlockState(), keeps);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull) world.getTileEntity(at);
        tile.setType(2);
        tile.setSkullRotation(11);
        assertEquals(Blocks.ZOMBIE_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 11), level.getBlockState(AT));
        assertSame(tile, world.getTileEntity(at), "the mod still holds the head's tile entity");
        assertEquals(2, tile.getSkullType());
        assertEquals(11, tile.getSkullRotation());
        var data = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        data.setByte("SkullType", (byte) 4);
        data.setByte("Rot", (byte) 3);
        tile.readFromNBT(data);
        assertEquals(Blocks.CREEPER_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 3), level.getBlockState(AT));
        assertEquals(level.getBlockState(AT), level.getBlockEntity(AT).getBlockState());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aHeadOf1710(boolean keeps) throws Exception {
        var level = level(Blocks.SKELETON_WALL_SKULL.defaultBlockState(), keeps);
        var tile = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull();
        tile.mcc$sync((net.minecraft.world.level.block.entity.SkullBlockEntity) level.getBlockEntity(AT));
        tile.worldObj = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        tile.func_152107_a(1);
        tile.func_145903_a(5);
        assertEquals(Blocks.WITHER_SKELETON_WALL_SKULL.defaultBlockState(), level.getBlockState(AT), "a head on a wall is not turned");
        level.put(AT, Blocks.SKELETON_SKULL.defaultBlockState());
        tile.mcc$sync(new net.minecraft.world.level.block.entity.SkullBlockEntity(AT, Blocks.SKELETON_SKULL.defaultBlockState()));
        tile.func_152107_a(4);
        tile.func_145903_a(5);
        assertEquals(Blocks.CREEPER_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 5), level.getBlockState(AT));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aBedOf1122(boolean keeps) throws Exception {
        var head = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD);
        var level = level(head, keeps);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBed) world.getTileEntity(at);
        tile.setColor(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.BLUE);
        assertEquals(Blocks.BLUE_BED.withPropertiesOf(head), level.getBlockState(AT));
        assertSame(tile, world.getTileEntity(at));
        assertEquals(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.BLUE, tile.getColor());
    }

    @org.junit.jupiter.api.Test
    void aPotOf1122() throws Exception {
        var level = level(Blocks.FLOWER_POT.defaultBlockState(), false);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(at);
        tile.setItemStack(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLUE_ORCHID)));
        assertTrue(level.getBlockState(AT).is(Blocks.POTTED_BLUE_ORCHID), level.getBlockState(AT).toString());
        var again = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(at);
        assertEquals("minecraft:red_flower", String.valueOf(again.getFlowerPotItem().getRegistryName()));
        assertEquals(1, again.getFlowerPotData());
        again.setItemStack(null);
        assertTrue(level.getBlockState(AT).is(Blocks.FLOWER_POT));
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.World old(BlocksLevel level) {
        return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
    }

    /** A schematic of 1.7.10: the block first, then a tile entity made from the saved tag. */
    @org.junit.jupiter.api.Test
    void aTileLoadedFromATagOf1710() throws Exception {
        var level = level(Blocks.FLOWER_POT.defaultBlockState(), false);
        var world = old(level);
        var data = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        data.setString("id", "FlowerPot");
        data.setInteger("Item", 38); // red_flower
        data.setInteger("Data", 1);
        world.setTileEntity(5, 64, 5, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.createAndLoadEntity(data));
        assertEquals(Blocks.POTTED_BLUE_ORCHID.defaultBlockState(), level.getBlockState(AT));

        level.put(AT, Blocks.FLOWER_POT.defaultBlockState());
        world.getTileEntity(5, 64, 5).readFromNBT(data); // or the block's own, filled
        assertEquals(Blocks.POTTED_BLUE_ORCHID.defaultBlockState(), level.getBlockState(AT));

        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState());
        data = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        data.setString("id", "Music");
        data.setByte("note", (byte) 17);
        world.setTileEntity(5, 64, 5, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.createAndLoadEntity(data));
        assertEquals(17, level.getBlockState(AT).getValue(net.minecraft.world.level.block.NoteBlock.NOTE));

        level.put(AT, Blocks.SKELETON_SKULL.defaultBlockState());
        data = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        data.setString("id", "Skull");
        data.setByte("SkullType", (byte) 2);
        data.setByte("Rot", (byte) 7);
        world.setTileEntity(5, 64, 5, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.createAndLoadEntity(data));
        assertEquals(Blocks.ZOMBIE_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 7), level.getBlockState(AT));
    }

    @org.junit.jupiter.api.Test
    void aTileLoadedFromATagOf1122() throws Exception {
        var level = level(Blocks.FLOWER_POT.defaultBlockState(), false);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5);
        world.setTileEntity(at, new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot(
                legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:red_flower"), 1));
        assertEquals(Blocks.POTTED_BLUE_ORCHID.defaultBlockState(), level.getBlockState(AT));

        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState());
        var note = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote();
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(note, (byte) 17);
        world.setTileEntity(at, note);
        assertEquals(17, level.getBlockState(AT).getValue(net.minecraft.world.level.block.NoteBlock.NOTE));
        var view = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) world.getTileEntity(at);
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(view, (byte) 3);
        view.markDirty();
        assertEquals(3, level.getBlockState(AT).getValue(net.minecraft.world.level.block.NoteBlock.NOTE));

        level.put(AT, Blocks.SKELETON_SKULL.defaultBlockState());
        var head = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull();
        head.setType(5);
        head.setSkullRotation(7);
        world.setTileEntity(at, head);
        assertEquals(Blocks.DRAGON_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 7), level.getBlockState(AT));
    }

    /** {@code BlockFlowerPot.createNewTileEntity}, the same list in 1.7.10 and 1.12.2: witch huts and mods write a pot with its plant this way. */
    @org.junit.jupiter.api.Test
    void aPotsMetadataNamesItsPlant() throws Exception {
        Object[] plants = {Blocks.FLOWER_POT, Blocks.POTTED_POPPY, Blocks.POTTED_DANDELION, Blocks.POTTED_OAK_SAPLING, Blocks.POTTED_SPRUCE_SAPLING, Blocks.POTTED_BIRCH_SAPLING,
                Blocks.POTTED_JUNGLE_SAPLING, Blocks.POTTED_RED_MUSHROOM, Blocks.POTTED_BROWN_MUSHROOM, Blocks.POTTED_CACTUS, Blocks.POTTED_DEAD_BUSH, Blocks.POTTED_FERN,
                Blocks.POTTED_ACACIA_SAPLING, Blocks.POTTED_DARK_OAK_SAPLING, Blocks.FLOWER_POT, Blocks.FLOWER_POT};
        var level = level(Blocks.AIR.defaultBlockState(), false);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5);
        for (int meta = 0; meta < 16; meta++) {
            level.put(AT, Blocks.AIR.defaultBlockState());
            old(level).setBlock(5, 64, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.flower_pot, meta, 2);
            assertSame(plants[meta], level.getBlockState(AT).getBlock(), "1.7.10 " + meta);
            level.put(AT, Blocks.AIR.defaultBlockState());
            var pot = legacyconnector.v1_12_2.net.minecraft.init.Blocks.FLOWER_POT;
            world.setBlockState(at, pot.getStateFromMeta(meta), 2);
            assertSame(plants[meta], level.getBlockState(AT).getBlock(), "1.12.2 " + meta);
            // planted by hand, or by a building of the game, the metadata stayed 0 (BlockFlowerPot.onBlockActivated of 1.12.2): today's pot cannot say which of the two it was
            assertEquals(0, pot.getMetaFromState(world.getBlockState(at)));
            if (meta > 13) continue;
            var potted = ((net.minecraft.world.level.block.FlowerPotBlock) plants[meta]).getPotted();
            var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFlowerPot) new legacyconnector.v1_12_2.net.minecraft.block.BlockFlowerPot().createNewTileEntity(world, meta);
            assertEquals(potted == Blocks.AIR, tile.getFlowerPotItem() == null, "a mod's own pot " + meta);
        }
    }

    /** A village's pot: the block, the plant, then the plant's damage as metadata (as the old pot did when a player planted it). The tile entity stays in 1.7.10. */
    @org.junit.jupiter.api.Test
    void aMetadataWriteKeepsWhatTheTileSaid() throws Exception {
        var level = level(Blocks.FLOWER_POT.defaultBlockState(), false);
        var world = old(level);
        var red = (legacyconnector.v1_7_10.net.minecraft.item.Item) legacyconnector.v1_7_10.net.minecraft.item.Item.itemRegistry.getObject("red_flower");
        for (int damage : new int[] {0, 1, 5}) {
            level.put(AT, Blocks.FLOWER_POT.defaultBlockState());
            ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot) world.getTileEntity(5, 64, 5)).func_145964_a(red, damage);
            var planted = level.getBlockState(AT);
            org.junit.jupiter.api.Assertions.assertNotEquals(Blocks.FLOWER_POT.defaultBlockState(), planted);
            world.setBlockMetadataWithNotify(5, 64, 5, damage, 2);
            assertEquals(planted, level.getBlockState(AT), "damage " + damage);
        }
        level.put(AT, Blocks.POTTED_POPPY.defaultBlockState());
        world.setBlock(5, 64, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.flower_pot, 1, 2);
        assertEquals(Blocks.POTTED_POPPY.defaultBlockState(), level.getBlockState(AT), "the same block written again keeps its tile entity");
        level.put(AT, Blocks.ZOMBIE_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 3));
        world.setBlockMetadataWithNotify(5, 64, 5, 4, 2);
        assertEquals(Blocks.ZOMBIE_WALL_HEAD, level.getBlockState(AT).getBlock(), "hung on a wall it is the same head");
        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(net.minecraft.world.level.block.NoteBlock.NOTE, 9));
        world.setBlockMetadataWithNotify(5, 64, 5, 1, 2);
        assertEquals(9, level.getBlockState(AT).getValue(net.minecraft.world.level.block.NoteBlock.NOTE));
    }

    @org.junit.jupiter.api.Test
    void whatTheTileSaidStaysWithTheSameOldBlockOnly() {
        var head = Blocks.CREEPER_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 7);
        assertEquals(head, ToldByTile.stays(head, Blocks.SKELETON_SKULL.defaultBlockState()));
        assertEquals(Blocks.CREEPER_WALL_HEAD.withPropertiesOf(Blocks.SKELETON_WALL_SKULL.defaultBlockState()), ToldByTile.stays(head, Blocks.SKELETON_WALL_SKULL.defaultBlockState()));
        var occupied = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.OCCUPIED, true);
        assertEquals(Blocks.BLUE_BED.withPropertiesOf(occupied), ToldByTile.stays(Blocks.BLUE_BED.defaultBlockState(), occupied));
        for (var then : new BlockState[] {Blocks.SKELETON_SKULL.defaultBlockState(), Blocks.RED_BED.defaultBlockState(), Blocks.FLOWER_POT.defaultBlockState(), Blocks.NOTE_BLOCK.defaultBlockState(),
                Blocks.AIR.defaultBlockState()}) assertEquals(then, ToldByTile.stays(Blocks.STONE.defaultBlockState(), then));
        assertEquals(Blocks.AIR.defaultBlockState(), ToldByTile.stays(head, Blocks.AIR.defaultBlockState()));
    }

    private static final BlockPos THERE = AT.above(2);

    /** A head that a 1.7.10 game or 1.12.2 had no number for is a skeleton's to the mod, and stays what it is when the mod turns it. */
    @org.junit.jupiter.api.Test
    void aHeadOfALaterGameIsTurnedAndStaysThatHead() throws Exception {
        for (var block : new net.minecraft.world.level.block.Block[] {Blocks.DRAGON_HEAD, Blocks.PIGLIN_HEAD}) {
            var level = level(block.defaultBlockState(), false);
            var tile = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull) old(level).getTileEntity(5, 64, 5);
            assertEquals(0, tile.getSkullType());
            tile.func_145903_a(5);
            assertEquals(block.defaultBlockState().setValue(SkullBlock.ROTATION, 5), level.getBlockState(AT));
            tile.func_152107_a(0);
            assertSame(Blocks.SKELETON_SKULL, level.getBlockState(AT).getBlock());
        }
        var level = level(Blocks.PIGLIN_HEAD.defaultBlockState(), false);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull) new legacyconnector.v1_12_2.net.minecraft.world.World(level) {}
                .getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5));
        assertEquals(0, tile.getSkullType());
        tile.setSkullRotation(5);
        assertEquals(Blocks.PIGLIN_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 5), level.getBlockState(AT));
        tile.setType(0);
        assertSame(Blocks.SKELETON_SKULL, level.getBlockState(AT).getBlock());
    }

    /** A frame carries a player's head: pick the tile entity up, write the block elsewhere, put the tile entity there. */
    private static BlocksLevel carried() throws Exception {
        var level = level(Blocks.PLAYER_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 9), false);
        var head = (net.minecraft.world.level.block.entity.SkullBlockEntity) level.getBlockEntity(AT);
        var player = new com.mojang.authlib.GameProfile(new java.util.UUID(1, 2), "Somebody");
        player.getProperties().put("textures", new com.mojang.authlib.properties.Property("textures", "skin"));
        head.setOwner(new net.minecraft.world.item.component.ResolvableProfile(player));
        head.getPersistentData().putInt("kept", 7);
        level.put(THERE, Blocks.SKELETON_SKULL.defaultBlockState());
        return level;
    }

    private static void arrived(BlocksLevel level) {
        assertEquals(Blocks.PLAYER_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, 9), level.getBlockState(THERE));
        var head = (net.minecraft.world.level.block.entity.SkullBlockEntity) level.getBlockEntity(THERE);
        assertEquals("Somebody", head.getOwnerProfile().gameProfile().getName());
        assertEquals("skin", head.getOwnerProfile().gameProfile().getProperties().get("textures").iterator().next().value());
        assertEquals(7, head.getPersistentData().getInt("kept"));
    }

    @org.junit.jupiter.api.Test
    void aCarriedHeadOf1710KeepsItsSkin() throws Exception {
        var level = carried();
        old(level).setTileEntity(5, 66, 5, old(level).getTileEntity(5, 64, 5));
        arrived(level);
    }

    @org.junit.jupiter.api.Test
    void aCarriedHeadOf1122KeepsItsSkin() throws Exception {
        var level = carried();
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        world.setTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 66, 5),
                world.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5)));
        arrived(level);
    }

    /** Only a note the mod changed is written: a player may have tuned the block since the mod looked. */
    @org.junit.jupiter.api.Test
    void anOldNoteIsNotWrittenBack() throws Exception {
        var level = level(Blocks.NOTE_BLOCK.defaultBlockState(), false);
        var tile = (legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote) new legacyconnector.v1_12_2.net.minecraft.world.World(level) {}
                .getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 64, 5));
        level.put(AT, Blocks.NOTE_BLOCK.defaultBlockState().setValue(net.minecraft.world.level.block.NoteBlock.NOTE, 9));
        tile.markDirty();
        assertEquals(9, level.getBlockState(AT).getValue(net.minecraft.world.level.block.NoteBlock.NOTE));
        legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityNote.mcc$set$note(tile, (byte) 4);
        tile.markDirty();
        assertEquals(4, level.getBlockState(AT).getValue(net.minecraft.world.level.block.NoteBlock.NOTE));
    }

    /** 1.7.10's order: the tile gets the place first and is read afterwards. It still says the note it had. */
    @org.junit.jupiter.api.Test
    void aMovedNoteOf1710() throws Exception {
        var key = net.minecraft.world.level.block.NoteBlock.NOTE;
        var level = level(Blocks.NOTE_BLOCK.defaultBlockState().setValue(key, 9), false);
        var tile = old(level).getTileEntity(5, 64, 5);
        level.put(AT, Blocks.AIR.defaultBlockState());
        level.put(AT.above(2), Blocks.NOTE_BLOCK.defaultBlockState().setValue(key, 3));
        old(level).setTileEntity(5, 66, 5, tile);
        assertEquals(9, level.getBlockState(AT.above(2)).getValue(key));
    }
}
