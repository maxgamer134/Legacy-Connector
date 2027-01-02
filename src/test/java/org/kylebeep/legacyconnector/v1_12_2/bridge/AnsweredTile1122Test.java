package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/** Forge 1.12.2 answered {@code Block.createTileEntity} for every block that says it has a tile entity (read in its bytecode); a block 1.12.2 never had does too. */
class AnsweredTile1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(1, 64, 2);

    private static java.lang.reflect.Field type;
    private static Object before;

    /** With the host a mod's own tile entity gets in a block of the game: the answer must not be taken for one. */
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        BlockEntityType<Legacy1122BlockEntity> host = BlockEntityType.Builder.of(Legacy1122BlockEntity::new).build(null);
        GuestTiles1122.letIn(host);
        type.set(null, host);
    }

    @AfterAll
    static void putBack() throws Exception {
        if (type != null) type.set(null, before);
    }

    private static Block legacy(net.minecraft.world.level.block.Block block) {
        return StatesBridge1122.legacyBlock(block.defaultBlockState());
    }

    private static TileEntity answer(net.minecraft.world.level.block.Block block) {
        return legacy(block).createTileEntity(null, legacy(block).getDefaultState());
    }

    @Test
    void everyBlockThatHasOneAnswers() {
        assertNotNull(answer(Blocks.BARREL));
        assertNotSame(answer(Blocks.BARREL), answer(Blocks.BARREL), "a new one each time");
        assertInstanceOf(TileEntityChest.class, answer(Blocks.CHEST));
        assertNull(answer(Blocks.STONE));
        assertNull(new Block(Material.ROCK).createTileEntity(null, null));
    }

    @Test
    void theLayerIsToldThatItIsNotTheRealOne() {
        assertNull(legacy(Blocks.BARREL).mcc$ownTile(null, legacy(Blocks.BARREL).getDefaultState()));
        assertInstanceOf(TileEntityChest.class, legacy(Blocks.CHEST).mcc$ownTile(null, legacy(Blocks.CHEST).getDefaultState()));
    }

    private static BarrelBlockEntity barrel(BlocksLevel level) {
        return assertInstanceOf(BarrelBlockEntity.class, level.getBlockEntity(AT));
    }

    /** A mod that puts the answer into the world takes nothing out of the block that stands there. */
    @Test
    void theAnswerNeverTakesThePlaceOfTheRealOne() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        var barrel = barrel(level);
        barrel.setItem(3, new ItemStack(Items.APPLE, 5));
        WorldBridge1122.wrap((Level) level).setTileEntity(new BlockPos(1, 64, 2), answer(Blocks.BARREL));
        assertSame(barrel, level.getBlockEntity(AT));
        assertEquals(5, barrel.getItem(3).getCount());
    }

    /** A mod that carries blocks: it saves the tile entity, makes a new one of the block's at the other place and reads the tag into it. */
    @Test
    void whatAModReadIntoItReachesTheBlock() throws Exception {
        var from = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        barrel(from).setItem(3, new ItemStack(Items.APPLE, 5));
        var at = new BlockPos(1, 64, 2);
        NBTTagCompound tag = WorldBridge1122.wrap((Level) from).getTileEntity(at).writeToNBT(new NBTTagCompound());
        var to = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        var made = answer(Blocks.BARREL);
        made.readFromNBT(tag);
        WorldBridge1122.wrap((Level) to).setTileEntity(at, made);
        assertSame(Items.APPLE, barrel(to).getItem(3).getItem());
        assertEquals(5, barrel(to).getItem(3).getCount());
    }

    /** The other order: put down first, the tag read into it then. In 1.12.2 it was the world's tile entity by then. */
    @Test
    void whatAModReadsIntoItAfterwardsReachesTheBlockToo() throws Exception {
        var from = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        barrel(from).setItem(3, new ItemStack(Items.APPLE, 5));
        NBTTagCompound tag = WorldBridge1122.wrap((Level) from).getTileEntity(new BlockPos(1, 64, 2)).writeToNBT(new NBTTagCompound());
        tag.setInteger("x", 40); // it comes from another place
        var to = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        var world = WorldBridge1122.wrap((Level) to);
        var at = new BlockPos(1, 64, 2);
        var made = answer(Blocks.BARREL);
        world.setTileEntity(at, made);
        var view = world.getTileEntity(at);
        made.readFromNBT(tag);
        assertSame(Items.APPLE, barrel(to).getItem(3).getItem());
        assertEquals(5, barrel(to).getItem(3).getCount());
        assertEquals(at, view.getPos(), "the block's tile entity stays where it is");
        barrel(to).setItem(4, new ItemStack(Items.BREAD, 2));
        assertEquals(2, made.writeToNBT(new NBTTagCompound()).getTagList("Items", 10).tagCount(), "it says what the block holds now");
    }

    /** A tile entity of a mod's own class that stands in the block is not taken away by it. */
    @Test
    void aModsOwnTileEntityStays() throws Exception {
        var state = Blocks.BARREL.defaultBlockState();
        var level = BlocksLevel.withTiles(Map.of(AT, state), false);
        var host = new Legacy1122BlockEntity(AT, state);
        var own = new TileEntity() {};
        host.mcc$setLegacy(own);
        level.setBlockEntity(host);
        var made = answer(Blocks.BARREL);
        made.readFromNBT(new NBTTagCompound());
        WorldBridge1122.wrap((Level) level).setTileEntity(new BlockPos(1, 64, 2), made);
        assertSame(own, assertInstanceOf(Legacy1122BlockEntity.class, level.getBlockEntity(AT)).legacy());
    }

    /** Data taken of a barrel have the barrel's own name, for which 1.12.2 has no class: the tile entity made of them carries them all the same. */
    @Test
    void aTileEntityMadeOfTheSavedDataCarriesThem() throws Exception {
        var from = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        barrel(from).setItem(3, new ItemStack(Items.APPLE, 5));
        var at = new BlockPos(1, 64, 2);
        NBTTagCompound tag = WorldBridge1122.wrap((Level) from).getTileEntity(at).writeToNBT(new NBTTagCompound());
        var to = BlocksLevel.withTiles(Map.of(AT, Blocks.BARREL.defaultBlockState()), false);
        var world = WorldBridge1122.wrap((Level) to);
        var made = TileEntity.create(world, TileEntity.create(world, tag).writeToNBT(new NBTTagCompound()));
        world.setTileEntity(at, made);
        assertEquals(5, barrel(to).getItem(3).getCount());
        tag = new NBTTagCompound();
        tag.setString("id", "nobody:knows");
        assertNull(TileEntity.create(world, tag));
    }

    private static net.minecraft.world.level.block.entity.CampfireBlockEntity campfire() {
        return new net.minecraft.world.level.block.entity.CampfireBlockEntity(AT, Blocks.CAMPFIRE.defaultBlockState());
    }

    /** A block entity that is no container (here the campfire's stands for a modern machine): the views know nothing of its contents, the tag has them. */
    @Test
    void theTagOfAMachineThatIsNoContainerHasItsContents() {
        var from = campfire();
        from.getItems().set(1, new ItemStack(Items.BEEF));
        for (boolean energy : new boolean[] {false, true}) {
            var to = campfire();
            NBTTagCompound tag = view(from, energy).writeToNBT(new NBTTagCompound());
            view(to, energy).readFromNBT(tag);
            assertSame(Items.BEEF, to.getItems().get(1).getItem());
            var other = new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState());
            other.setItem(3, new ItemStack(Items.APPLE, 5));
            view(other, energy).readFromNBT(tag);
            assertEquals(5, other.getItem(3).getCount(), "another kind of block takes nothing of it");
        }
    }

    private static TileEntity view(net.minecraft.world.level.block.entity.BlockEntity be, boolean energy) {
        TileEntity view = energy ? new ModernEnergy1122.EnergyTile(be) : new TileViews1122.ItemsTile(be);
        view.mcc$bind(null, new BlockPos(1, 64, 2), be);
        return view;
    }

    /** A mod that hands the items over itself takes their list out of the tag, as it did in 1.12.2: they do not come a second time out of the other data. */
    @Test
    void whoTakesTheItemsOutOfTheTagGetsNoneBack() {
        var from = new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState());
        from.setItem(3, new ItemStack(Items.APPLE, 5));
        var to = new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState());
        to.setItem(4, new ItemStack(Items.BREAD, 2));
        var tag = TileViews1122.view(null, from).writeToNBT(new NBTTagCompound());
        tag.removeTag("Items");
        TileViews1122.view(null, to).readFromNBT(tag);
        assertEquals(0, to.countItem(Items.APPLE) + to.countItem(Items.BREAD));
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
            view(to, false).readFromNBT(view(from, false).writeToNBT(new NBTTagCompound()));
            TileViews1122.view(null, full).readFromNBT(TileViews1122.view(null, barrel).writeToNBT(new NBTTagCompound()));
        }
        assertEquals(1, to.getItems().stream().filter(s -> !s.isEmpty()).count());
        assertEquals(1, to.getItems().get(1).getCount());
        assertEquals(5, full.countItem(Items.APPLE));
        assertEquals(0, full.countItem(Items.BREAD));
    }
}
