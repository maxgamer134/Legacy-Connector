package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.BlockChest;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartChest;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartCommandBlock;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartEmpty;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartFurnace;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartHopper;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartMobSpawner;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartTNT;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's cart: what the server sets reaches the client's copy, each kind shows its own block, and pushable things stop it. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class CartData1122Test {
    private static final World NONE = null;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A mod's cart with a value of its own after the game's six. */
    static class ModCart extends EntityMinecartEmpty {
        static final DataParameter<Integer> OWN = EntityDataManager.createKey(ModCart.class, DataSerializers.VARINT);

        ModCart() {
            super(NONE);
        }

        @Override
        public void entityInit() {
            super.entityInit();
            getDataManager().register(OWN, 5);
        }
    }

    static class LitCart extends EntityMinecartFurnace {
        LitCart(boolean lit) {
            super(NONE);
            setMinecartPowered(lit);
        }
    }

    /** Forge started a cart with its own top speed, which a mod may set below or above the usual 1.2. */
    static class SlowCart extends ModCart {
        @Override
        public float getMaxCartSpeedOnRail() {
            return 0.2F;
        }
    }

    @Test
    void aCartStartsWithItsOwnTopSpeed() {
        assertEquals(1.2F, new ModCart().getCurrentCartSpeedCapOnRail());
        assertEquals(0.2F, new SlowCart().getCurrentCartSpeedCapOnRail());
    }

    @Test
    void theClientsCopySeesTheHitAndTheBlock() {
        var server = new ModCart();
        var client = new ModCart();
        assertEquals(1, server.getRollingDirection());
        assertEquals(6, server.getDisplayTileOffset());
        server.setDamage(12.5F);
        server.setRollingAmplitude(10);
        server.setRollingDirection(-1);
        server.setDisplayTile(Blocks.TNT.getDefaultState());
        server.setDisplayTileOffset(3);
        server.getDataManager().set(ModCart.OWN, 9);
        var sent = DataSync1122.changed(server);
        assertNotNull(sent);
        DataSync1122.apply(client, sent);
        assertEquals(12.5F, client.getDamage());
        assertEquals(10, client.getRollingAmplitude());
        assertEquals(-1, client.getRollingDirection());
        assertTrue(client.hasDisplayTile());
        assertSame(Blocks.TNT, client.getDisplayTile().getBlock());
        assertEquals(3, client.getDisplayTileOffset());
        assertEquals(9, client.getDataManager().get(ModCart.OWN));
    }

    @Test
    void theShownBlockIsSavedWithAModsCart() {
        var cart = new ModCart();
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        cart.mcc$writeEntityToNBT(tag);
        assertFalse(tag.hasKey("CustomDisplayTile"));
        var shown = Blocks.WOOL.getStateFromMeta(14);
        cart.setDisplayTile(shown);
        cart.setDisplayTileOffset(11);
        cart.mcc$writeEntityToNBT(tag);
        assertTrue(tag.getBoolean("CustomDisplayTile"));
        assertEquals("minecraft:wool", tag.getString("DisplayTile"));
        assertEquals(14, tag.getInteger("DisplayData"));
        assertEquals(11, tag.getInteger("DisplayOffset"));
        var loaded = new ModCart();
        loaded.mcc$readEntityFromNBT(tag);
        assertTrue(loaded.hasDisplayTile());
        assertSame(Blocks.WOOL, loaded.getDisplayTile().getBlock());
        assertEquals(14, Blocks.WOOL.getMetaFromState(loaded.getDisplayTile()));
        assertEquals(11, loaded.getDisplayTileOffset());
        var none = new ModCart();
        tag.setString("DisplayTile", "nomod:gone");
        none.mcc$readEntityFromNBT(tag);
        assertSame(Blocks.AIR, none.getDisplayTile().getBlock());
        assertTrue(none.hasDisplayTile());
    }

    @Test
    void aSetOffsetAloneShowsTheCustomBlock() {
        var cart = new ModCart();
        assertFalse(cart.hasDisplayTile());
        cart.setDisplayTileOffset(2);
        assertTrue(cart.hasDisplayTile());
        assertEquals(2, cart.getDisplayTileOffset());
        assertSame(Blocks.AIR, cart.getDisplayTile().getBlock());
        cart.setHasDisplayTile(false);
        assertEquals(6, cart.getDisplayTileOffset());
    }

    @Test
    void theHurtAnimationRocksAndGrowsTheDamage() {
        var cart = new ModCart();
        cart.setDamage(2);
        cart.performHurtAnimation();
        assertEquals(-1, cart.getRollingDirection());
        assertEquals(10, cart.getRollingAmplitude());
        assertEquals(22, cart.getDamage());
    }

    private static void shows(EntityMinecart cart, legacyconnector.v1_12_2.net.minecraft.block.Block block, int offset) {
        IBlockState state = cart.getDisplayTile();
        assertSame(block, state.getBlock());
        assertEquals(offset, cart.getDisplayTileOffset());
        assertFalse(cart.hasDisplayTile());
    }

    @Test
    void eachKindShowsItsOwnBlock() {
        shows(new EntityMinecartEmpty(NONE), Blocks.AIR, 6);
        shows(new EntityMinecartChest(NONE), Blocks.CHEST, 8);
        assertEquals(EnumFacing.NORTH, new EntityMinecartChest(NONE).getDisplayTile().getValue(BlockChest.FACING));
        shows(new EntityMinecartHopper(NONE), Blocks.HOPPER, 1);
        shows(new EntityMinecartTNT(NONE), Blocks.TNT, 6);
        shows(new EntityMinecartMobSpawner(NONE), Blocks.MOB_SPAWNER, 6);
        shows(new EntityMinecartCommandBlock(NONE), Blocks.COMMAND_BLOCK, 6);
        shows(new LitCart(false), Blocks.FURNACE, 6);
        shows(new LitCart(true), Blocks.LIT_FURNACE, 6);
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static final class Viewed extends Pig implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Viewed(net.minecraft.world.level.Level level) {
            super(EntityType.PIG, level);
        }

        /** The game's own asks the server config, which no test loads. */
        @Override
        public boolean isPushable() {
            return true;
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final class Thing extends Entity {
        Thing() {
            super(NONE);
        }
    }

    @Test
    void cartsAndBoatsStopAtPushableThings() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var pig = new Viewed(level);
        assertTrue(HostForwards1122.collidesWith(new ModCart(), pig));
        assertTrue(HostForwards1122.collidesWith(new EntityBoat(NONE), pig));
        assertFalse(HostForwards1122.collidesWith(new Thing(), pig));
        assertFalse(HostForwards1122.collidesWith(new ModCart(), new ItemEntity(EntityType.ITEM, level)));
    }
}
