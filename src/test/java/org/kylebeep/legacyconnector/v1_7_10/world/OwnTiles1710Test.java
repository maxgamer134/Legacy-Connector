package org.kylebeep.legacyconnector.v1_7_10.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockChest;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityBrewingStand;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityPiston;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Tile entities, inventories and effects of 1.7.10 that a mod makes or asks itself. */
class OwnTiles1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    /** One place of a world, with what it was told. */
    public static class Place extends World {
        Block block;
        TileEntity tile;
        List<Object> entities;
        List<String> told;

        private Place() {
            super((net.minecraft.world.level.Level) null);
        }

        static Place with(Block block) throws ReflectiveOperationException {
            var p = Allocated.of(Place.class);
            p.block = block;
            p.entities = new ArrayList<>();
            p.told = new ArrayList<>();
            return p;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return block;
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return tile;
        }

        @Override
        public boolean setBlock(int x, int y, int z, Block now, int meta, int flags) {
            block = now;
            told.add("set " + meta + " " + flags);
            return true;
        }

        @Override
        public void removeTileEntity(int x, int y, int z) {
            told.add("removed");
        }

        @Override
        public void notifyBlockOfNeighborChange(int x, int y, int z, Block by) {
            told.add("neighbour");
        }

        @Override
        public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB box) {
            return entities;
        }
    }

    public static class Crate extends Block {
        public Crate() {
            super(Material.rock);
        }

        @Override
        public Material getMaterial() {
            return Material.rock;
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
        }
    }

    public static class Pushed extends Entity {
        List<Double> moved;

        public Pushed(World world) {
            super(world);
        }

        @Override
        public void moveEntity(double x, double y, double z) {
            moved.add(x);
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {}
    }

    @Test
    void aMovedBlockArrivesAndPushes() throws ReflectiveOperationException {
        var world = Place.with(Blocks.piston_extension);
        var crate = Allocated.of(Crate.class);
        var pushed = Allocated.of(Pushed.class);
        pushed.moved = new ArrayList<>();
        world.entities.add(pushed);
        var tile = new TileEntityPiston(crate, 3, 5, true, false);
        tile.worldObj = world;
        tile.updateEntity();
        assertEquals(List.of(0.5625D), pushed.moved);
        tile.updateEntity();
        assertTrue(world.told.isEmpty());
        tile.updateEntity();
        assertEquals(List.of(0.5625D, 0.5625D, 0.25D), pushed.moved);
        assertEquals(List.of("removed", "set 3 3", "neighbour"), world.told);
        assertEquals(crate, world.block);
    }

    /** The view of a block the game is moving has no progress of its own: it saved 0, whatever the game's was. */
    @Test
    void aMovingBlockOfTheGameIsSavedWithItsProgress() throws ReflectiveOperationException {
        var moving = new net.minecraft.world.level.block.piston.PistonMovingBlockEntity(net.minecraft.core.BlockPos.ZERO,
                net.minecraft.world.level.block.Blocks.MOVING_PISTON.defaultBlockState(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),
                net.minecraft.core.Direction.UP, true, false);
        Allocated.set(moving, net.minecraft.world.level.block.piston.PistonMovingBlockEntity.class, "progressO", 0.5F);
        var tag = new NBTTagCompound();
        new TileEntityPiston(moving).writeToNBT(tag);
        assertEquals(0.5F, tag.getFloat("progress"));
    }

    public static class OwnChest extends BlockChest {
        IInventory inside;

        public OwnChest() {
            super(7);
        }

        @Override
        public IInventory getInventory(World world, int x, int y, int z) {
            return inside;
        }
    }

    @Test
    void aBlockedChestGivesAHopperNothing() throws ReflectiveOperationException {
        var chest = Allocated.of(OwnChest.class);
        var world = Place.with(chest);
        world.tile = new TileEntityChest();
        assertNull(TileEntityHopper.func_145893_b(world, 0.0D, 0.0D, 0.0D));
        chest.inside = (IInventory) world.tile;
        assertEquals(world.tile, TileEntityHopper.func_145893_b(world, 0.0D, 0.0D, 0.0D));
    }

    @Test
    void aChestHasItsBlocksType() throws ReflectiveOperationException {
        var chest = Allocated.of(OwnChest.class);
        chest.chestType = 7;
        var tile = new TileEntityChest() {
            @Override
            public Block getBlockType() {
                return chest;
            }
        };
        assertEquals(0, tile.getChestType(), "no world yet");
        tile.worldObj = Place.with(chest);
        assertEquals(7, tile.getChestType());
    }

    @Test
    void aBrewingStandGivesTheWholeSlot() {
        var stand = new TileEntityBrewingStand();
        stand.setInventorySlotContents(3, new ItemStack(Items.nether_wart, 5));
        assertEquals(5, ItemStack.mcc$get$stackSize(stand.decrStackSize(3, 1)));
        assertNull(stand.getStackInSlot(3));
    }

    @Test
    void whatIsTakenFromTheGamesStandIsSaved() {
        int[] saved = {0};
        var modern = new net.minecraft.world.level.block.entity.BrewingStandBlockEntity(net.minecraft.core.BlockPos.ZERO,
                net.minecraft.world.level.block.Blocks.BREWING_STAND.defaultBlockState()) {
            @Override
            public void setChanged() {
                saved[0]++;
            }
        };
        modern.setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHER_WART, 5));
        modern.setItem(4, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 5));
        var stand = new TileEntityBrewingStand(modern);
        saved[0] = 0;
        assertEquals(5, ItemStack.mcc$get$stackSize(stand.decrStackSize(3, 1)));
        assertEquals(1, saved[0]);
        assertEquals(1, ItemStack.mcc$get$stackSize(stand.decrStackSize(4, 1)));
        assertEquals(4, modern.getItem(4).getCount());
    }

    @Test
    void theOffHandIsPartOfTheInventory() {
        var inventory = inventory();
        inventory.setInventorySlotContents(40, new ItemStack(Items.coal, 1));
        assertTrue(inventory.hasItemStack(new ItemStack(Items.coal, 1)));
    }

    /** A mod's own spawner. */
    public static class Cage extends legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic {
        final World world;

        Cage(World world) {
            this.world = world;
        }

        @Override
        public World getSpawnerWorld() {
            return world;
        }
    }

    public static class Crowd extends World {
        List<Entity> added;

        private Crowd() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override
        public boolean spawnEntityInWorld(Entity entity) {
            return added.add(entity);
        }
    }

    /** A mob that notes the world it is made in. */
    public static class Noting extends Pushed {
        World given;

        public Noting(World world) {
            super(null);
            given = world;
        }
    }

    @Test
    void theMobInTheCageIsOnlyShown() throws ReflectiveOperationException {
        var names = legacyconnector.v1_7_10.net.minecraft.entity.EntityList.stringToClassMapping;
        names.put("gapsPushed", Noting.class);
        try {
            var crowd = Allocated.of(Crowd.class);
            crowd.added = new ArrayList<>();
            var cage = new Cage(crowd);
            var data = new NBTTagCompound();
            data.setString("Note", "x");
            cage.setRandomEntity(cage.new WeightedRandomMinecart(data, "gapsPushed"));
            var shown = cage.getEntityToRender();
            assertTrue(shown instanceof Noting made && made.given == crowd, "without a world it would get no host");
            assertEquals(List.of(), crowd.added);
            assertTrue(shown == cage.getEntityToRender());
            var real = new Pushed(null);
            real.setWorld(crowd);
            cage.spawnEntity(real);
            assertEquals(List.of(real), crowd.added, "one with a world is added to it");
        } finally {
            names.remove("gapsPushed");
        }
    }

    private static InventoryPlayer inventory() {
        return new InventoryPlayer(null);
    }

    @Test
    void anItemIsFoundByItemAndDamage() {
        var inventory = inventory();
        var named = new ItemStack(Items.iron_sword, 1, 3);
        named.setStackDisplayName("Blade");
        inventory.setInventorySlotContents(4, named);
        assertTrue(inventory.hasItemStack(new ItemStack(Items.iron_sword, 1, 3)));
        assertFalse(inventory.hasItemStack(new ItemStack(Items.iron_sword, 1, 4)));
    }

    @Test
    void aCopiedInventoryHasItsOwnStacks() {
        var from = inventory();
        from.setInventorySlotContents(2, new ItemStack(Items.coal, 9));
        var to = inventory();
        to.copyInventory(from);
        ItemStack.mcc$set$stackSize(from.getStackInSlot(2), 1);
        assertEquals(9, ItemStack.mcc$get$stackSize(to.getStackInSlot(2)));
        assertNotSame(from.getStackInSlot(2), to.getStackInSlot(2));
    }

    @Test
    void aPlayersInventoryReadsAnOldList() throws ReflectiveOperationException {
        var list = new NBTTagList();
        for (int slot : new int[] {5, 103}) {
            var tag = new NBTTagCompound();
            new ItemStack(slot == 5 ? Items.coal : Items.iron_helmet, slot == 5 ? 7 : 1).writeToNBT(tag);
            tag.setByte("Slot", (byte) slot);
            list.appendTag(tag);
        }
        var inventory = inventory();
        inventory.player = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class);
        inventory.readFromNBT(list);
        assertEquals(7, ItemStack.mcc$get$stackSize(inventory.getStackInSlot(5)));
        assertNotNull(inventory.getStackInSlot(39));
    }

    public static class Counting extends Potion {
        int times;

        public Counting() {
            super(31, false, 0);
        }

        @Override
        public void performEffect(EntityLivingBase entity, int amplifier) {
            times++;
        }
    }

    @Test
    void anEffectThatIsOverDoesNothing() throws ReflectiveOperationException {
        var before = Potion.potionTypes[31];
        var counting = Allocated.of(Counting.class);
        Potion.potionTypes[31] = counting;
        try {
            new PotionEffect(31, 0, 0).performEffect(null);
            assertEquals(0, counting.times);
            new PotionEffect(31, 1, 0).performEffect(null);
            assertEquals(1, counting.times);
        } finally {
            Potion.potionTypes[31] = before;
        }
    }

    @Test
    void thereAreTwoWaysToDrag() {
        assertTrue(Container.isValidDragMode(1));
        assertFalse(Container.isValidDragMode(2));
    }
}
