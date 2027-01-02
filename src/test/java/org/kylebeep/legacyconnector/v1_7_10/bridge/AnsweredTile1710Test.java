package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.block.BlockContainer;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDropper;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod asks the block itself for a tile entity to know how to draw it on the move (RedPower's frames, #889): every block that has one answers. */
class AnsweredTile1710Test {
    /** A mod's block that has a tile entity for some metadata only. */
    public static class Refuses extends BlockContainer {
        public Refuses() {
            super(Material.rock);
        }

        @Override
        public TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
            return null;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static legacyconnector.v1_7_10.net.minecraft.block.Block legacy(Block block) {
        return BlockBridge.legacyBlock(block.defaultBlockState());
    }

    private static Class<?> answer(Block block) {
        TileEntity made = legacy(block).createTileEntity(null, 0);
        return made == null ? null : made.getClass();
    }

    @Test
    void theGamesBlocksAnswerWithTheTileEntityTheyHad() {
        assertEquals(TileEntityChest.class, answer(Blocks.CHEST));
        assertEquals(TileEntityChest.class, answer(Blocks.TRAPPED_CHEST));
        assertEquals(TileEntityFurnace.class, answer(Blocks.FURNACE));
        assertEquals(TileEntityHopper.class, answer(Blocks.HOPPER));
        assertEquals(TileEntityDropper.class, answer(Blocks.DROPPER));
        var chest = legacy(Blocks.CHEST);
        assertNotSame(chest.createTileEntity(null, 0), chest.createTileEntity(null, 0), "a new one each time, as before");
    }

    @Test
    void aModernBlockWithABlockEntityAnswersToo() {
        assertNotNull(answer(Blocks.BARREL));
    }

    @Test
    void aBlockWithoutOneAnswersNothing() {
        assertNull(answer(Blocks.STONE));
        assertNull(answer(Blocks.MOVING_PISTON), "1.7.10's moving piston made none either");
        assertNull(new Refuses().createTileEntity(null, 0), "a mod's own block may refuse");
    }

    /** The layer's own questions (a place a populator writes to early, the list of stations) still learn that the block entity is the game's. */
    @Test
    void theLayerIsToldThatItIsNotTheRealOne() {
        assertNull(legacy(Blocks.CHEST).mcc$ownTile(null, 0));
        assertNull(legacy(Blocks.BARREL).mcc$ownTile(null, 0));
        assertNotNull(legacy(Blocks.ENDER_CHEST).mcc$ownTile(null, 0), "that shim has a factory of its own");
    }

    /** The plain answer for a modern block, should a mod put it there, changes nothing in the block entity that stands there. */
    @Test
    void theAnswerTakesNothingOutOfTheBlock() {
        var barrel = new BarrelBlockEntity(new BlockPos(0, 64, 0), Blocks.BARREL.defaultBlockState());
        barrel.setItem(3, new ItemStack(Items.APPLE, 5));
        TileEntity made = legacy(Blocks.BARREL).createTileEntity(null, 0);
        assertTrue(TileEntityBridge.fill(barrel, made, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)));
        assertEquals(5, barrel.getItem(3).getCount());
    }

    private static final BlockPos AT = new BlockPos(1, 64, 2);

    private static BlocksLevel level() throws Exception {
        return BlocksLevel.withTiles(java.util.Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
    }

    private static BarrelBlockEntity barrel(BlocksLevel level) {
        return assertInstanceOf(BarrelBlockEntity.class, level.getBlockEntity(AT));
    }

    /** The data a mod that carries blocks takes of a barrel with five apples, at another place. */
    private static NBTTagCompound carried() throws Exception {
        var from = level();
        barrel(from).setItem(3, new ItemStack(Items.APPLE, 5));
        NBTTagCompound tag = new NBTTagCompound();
        World.mcc$wrap((Level) from).getTileEntity(1, 64, 2).writeToNBT(tag);
        tag.setInteger("x", 40);
        return tag;
    }

    @Test
    void whatAModReadIntoItReachesTheBlockInBothOrders() throws Exception {
        for (boolean first : new boolean[] {true, false}) {
            var to = level();
            var world = World.mcc$wrap((Level) to);
            TileEntity made = legacy(Blocks.BARREL).createTileEntity(null, 0);
            if (first) made.readFromNBT(carried());
            world.setTileEntity(1, 64, 2, made);
            if (!first) made.readFromNBT(carried());
            assertSame(Items.APPLE, barrel(to).getItem(3).getItem(), first ? "read, then put" : "put, then read");
            assertEquals(5, barrel(to).getItem(3).getCount());
            TileEntity view = world.getTileEntity(1, 64, 2);
            assertNotSame(made, view);
            assertEquals(1, view.xCoord, "the block's tile entity stays where it is");
            barrel(to).setItem(4, new ItemStack(Items.BREAD, 2));
            NBTTagCompound now = new NBTTagCompound();
            made.writeToNBT(now);
            assertEquals(2, now.getTagList("Items", 10).tagCount(), "it says what the block holds now");
        }
    }

    @Test
    void aTileEntityMadeOfTheSavedDataCarriesThem() throws Exception {
        var to = level();
        World.mcc$wrap((Level) to).setTileEntity(1, 64, 2, TileEntity.createAndLoadEntity(carried()));
        assertEquals(5, barrel(to).getItem(3).getCount());
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("id", "nobody knows");
        assertNull(TileEntity.createAndLoadEntity(unknown));
    }

    /** A tile entity of a mod's own class that stands in the block is not taken away by it. */
    @Test
    void aModsOwnTileEntityStays() throws Exception {
        var type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        try {
            type.set(null, net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity::new, Blocks.BARREL).build(null));
            var host = new org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity(AT, Blocks.BARREL.defaultBlockState());
            var own = new TileEntity() {};
            host.replaceLegacy(own);
            host.replaceLegacy(legacy(Blocks.BARREL).createTileEntity(null, 0));
            assertSame(own, host.legacy());
        } finally {
            type.set(null, before);
        }
    }

    /** A block entity that is no container (here the campfire's stands for a modern machine): the view knows nothing of its contents, the tag has them. */
    @Test
    void theTagOfAMachineThatIsNoContainerHasItsContents() {
        var from = new net.minecraft.world.level.block.entity.CampfireBlockEntity(AT, Blocks.CAMPFIRE.defaultBlockState());
        from.getItems().set(1, new ItemStack(Items.BEEF));
        NBTTagCompound tag = new NBTTagCompound();
        new ModernCapabilityTile(from).writeToNBT(tag);
        var to = new net.minecraft.world.level.block.entity.CampfireBlockEntity(AT, Blocks.CAMPFIRE.defaultBlockState());
        new ModernCapabilityTile(to).readFromNBT(tag);
        assertSame(Items.BEEF, to.getItems().get(1).getItem());
    }

    /** A mod that hands the items over itself takes their list out of the tag, as it did in 1.7.10: they do not come a second time out of the other data. */
    @Test
    void whoTakesTheItemsOutOfTheTagGetsNoneBack() throws Exception {
        for (boolean first : new boolean[] {true, false}) {
            var to = level();
            barrel(to).setItem(4, new ItemStack(Items.BREAD, 2));
            NBTTagCompound tag = carried();
            tag.removeTag("Items");
            TileEntity made = legacy(Blocks.BARREL).createTileEntity(null, 0);
            if (first) made.readFromNBT(tag);
            World.mcc$wrap((Level) to).setTileEntity(1, 64, 2, made);
            if (!first) made.readFromNBT(tag);
            assertTrue(barrel(to).isEmpty(), first ? "read, then put" : "put, then read");
        }
    }

    /** The contents come once: a tag read into one that holds something replaces that and adds nothing, also when it is read twice. */
    @Test
    void whatTheBlockHeldIsReplacedAndNothingIsDoubled() {
        var from = new net.minecraft.world.level.block.entity.CampfireBlockEntity(AT, Blocks.CAMPFIRE.defaultBlockState());
        from.getItems().set(1, new ItemStack(Items.BEEF));
        var to = new net.minecraft.world.level.block.entity.CampfireBlockEntity(AT, Blocks.CAMPFIRE.defaultBlockState());
        to.getItems().set(0, new ItemStack(Items.COD));
        var barrel = new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState());
        barrel.setItem(3, new ItemStack(Items.APPLE, 5));
        var full = new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState());
        full.setItem(3, new ItemStack(Items.APPLE, 7));
        full.setItem(4, new ItemStack(Items.BREAD, 2));
        for (int i = 0; i < 2; i++) {
            NBTTagCompound fire = new NBTTagCompound(), box = new NBTTagCompound();
            new ModernCapabilityTile(from).writeToNBT(fire);
            new ModernCapabilityTile(to).readFromNBT(fire);
            TileEntityBridge.viewOf(barrel).writeToNBT(box);
            TileEntityBridge.viewOf(full).readFromNBT(box);
        }
        assertEquals(1, to.getItems().stream().filter(s -> !s.isEmpty()).count());
        assertEquals(1, to.getItems().get(1).getCount());
        assertEquals(5, full.countItem(Items.APPLE));
        assertEquals(0, full.countItem(Items.BREAD));
    }
}
