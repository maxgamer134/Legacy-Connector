package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartHopper;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.*;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.*;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's own mobs, asked by a mod to write themselves into a tag of the mod's and to read it again: 1.12.2's keys, class by class. */
class GameMobKeys1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private interface Viewed extends org.kylebeep.legacyconnector.core.perf.LegacySlot {
        Map<Object, Object> VIEWS = new IdentityHashMap<>();

        @Override
        default Object legacyconnector$slot1710() {
            return VIEWS.get(this);
        }

        @Override
        default void legacyconnector$setSlot1710(Object value) {
            VIEWS.put(this, value);
        }
    }

    private static final class ASheep extends Sheep implements Viewed {
        ASheep(Level level) {
            super(EntityType.SHEEP, level);
        }
    }

    private static final class AWolf extends Wolf implements Viewed {
        AWolf(Level level) {
            super(EntityType.WOLF, level);
        }
    }

    private static final class APig extends Pig implements Viewed {
        APig(Level level) {
            super(EntityType.PIG, level);
        }
    }

    private static final class AVillager extends Villager implements Viewed {
        AVillager(Level level) {
            super(EntityType.VILLAGER, level);
        }
    }

    private static final class ACreeper extends Creeper implements Viewed {
        ACreeper(Level level) {
            super(EntityType.CREEPER, level);
        }
    }

    private static final class AnEnderman extends EnderMan implements Viewed {
        AnEnderman(Level level) {
            super(EntityType.ENDERMAN, level);
        }
    }

    private static final class APigZombie extends ZombifiedPiglin implements Viewed {
        APigZombie(Level level) {
            super(EntityType.ZOMBIFIED_PIGLIN, level);
        }
    }

    private static final class ASlime extends Slime implements Viewed {
        ASlime(Level level) {
            super(EntityType.SLIME, level);
        }
    }

    private static Level level() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of()).withWorldData();
    }

    private static NBTTagCompound written(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase mob) {
        var tag = new NBTTagCompound();
        mob.writeEntityToNBT(tag);
        return tag;
    }

    /** The layer's own save, with nothing in it the modern mob writes itself. */
    private static void ownSaveIsEmpty(Entity mob) {
        var tag = new NBTTagCompound();
        mob.mcc$writeEntityToNBT(tag);
        assertEquals(new CompoundTag(), tag.mcc$modern());
    }

    @Test
    void aSheep() throws ReflectiveOperationException {
        var modern = new ASheep(level());
        modern.setColor(DyeColor.BLUE);
        modern.setSheared(true);
        modern.setAge(-500);
        modern.setInLoveTime(70);
        var view = new EntitySheep(modern) {};
        var tag = written(view);
        assertEquals(DyeColor.BLUE.getId(), tag.getByte("Color"));
        assertTrue(tag.getBoolean("Sheared"));
        assertEquals(-500, tag.getInteger("Age"));
        assertEquals(70, tag.getInteger("InLove"));
        assertTrue(tag.hasKey("ForcedAge"));
        ownSaveIsEmpty(view);
        var back = new ASheep(level());
        new EntitySheep(back) {}.readEntityFromNBT(tag);
        assertEquals(DyeColor.BLUE, back.getColor());
        assertTrue(back.isSheared());
        assertEquals(-500, back.getAge());
        assertEquals(70, back.getInLoveTime());
    }

    @Test
    void aWolf() throws ReflectiveOperationException {
        var modern = new AWolf(level());
        modern.setTame(true, false);
        modern.setOrderedToSit(true);
        modern.setOwnerUUID(new UUID(1, 2));
        modern.startPersistentAngerTimer();
        var view = new EntityWolf(modern) {};
        view.setCollarColor(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.GREEN);
        assertEquals(DyeColor.GREEN, modern.getCollarColor());
        var tag = written(view);
        assertTrue(tag.getBoolean("Angry"));
        assertTrue(tag.getBoolean("Sitting"));
        assertEquals(new UUID(1, 2).toString(), tag.getString("OwnerUUID"));
        assertEquals(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.GREEN.getDyeDamage(), tag.getByte("CollarColor"));
        ownSaveIsEmpty(view);
        var back = new AWolf(level());
        new EntityWolf(back) {}.readEntityFromNBT(tag);
        assertEquals(DyeColor.GREEN, back.getCollarColor());
        assertTrue(back.isTame());
        assertTrue(back.isAngry());
        assertTrue(back.isOrderedToSit());
        assertEquals(new UUID(1, 2), back.getOwnerUUID());
    }

    @Test
    void aSaddledPig() throws ReflectiveOperationException {
        var tag = new NBTTagCompound();
        var modern = new APig(level());
        var view = new EntityPig(modern) {};
        view.writeEntityToNBT(tag);
        assertFalse(tag.getBoolean("Saddle"));
        tag.setBoolean("Saddle", true);
        view.readEntityFromNBT(tag);
        assertTrue(modern.isSaddled());
        assertTrue(written(view).getBoolean("Saddle"));
        ownSaveIsEmpty(view);
        tag.setBoolean("Saddle", false);
        view.readEntityFromNBT(tag);
        assertFalse(modern.isSaddled(), "taken off again");
    }

    @Test
    void aVillager() throws ReflectiveOperationException {
        var view = new EntityVillager(new AVillager(level())) {};
        view.setProfession(3);
        var tag = written(view);
        assertEquals(3, tag.getInteger("Profession"));
        assertEquals("minecraft:smith", tag.getString("ProfessionName"));
        for (String key : new String[] {"Riches", "Career", "CareerLevel", "Willing"}) assertTrue(tag.hasKey(key), key);
        ownSaveIsEmpty(view);
        tag.setInteger("Riches", 12);
        var back = new EntityVillager(new AVillager(level())) {};
        back.readEntityFromNBT(tag);
        assertEquals(3, back.getProfession());
        assertEquals(12, written(back).getInteger("Riches"));
        tag.setString("ProfessionName", "nobody:here");
        back.readEntityFromNBT(tag);
        assertEquals(0, back.getProfession(), "a profession that is gone is a farmer");
    }

    @Test
    void aCreeper() throws ReflectiveOperationException {
        var view = new EntityCreeper(new ACreeper(level())) {};
        var tag = written(view);
        assertEquals(30, tag.getShort("Fuse"));
        assertEquals(3, tag.getByte("ExplosionRadius"));
        ownSaveIsEmpty(view);
        tag.setShort("Fuse", (short) 12);
        tag.setByte("ExplosionRadius", (byte) 7);
        view.readEntityFromNBT(tag);
        var saved = new CompoundTag();
        ((ACreeper) view.mcc$entity).addAdditionalSaveData(saved);
        assertEquals(12, saved.getShortOr("Fuse", (short) 0));
        assertEquals(7, saved.getByteOr("ExplosionRadius", (byte) 0));
    }

    @Test
    void anEndermansBlock() throws ReflectiveOperationException {
        var modern = new AnEnderman(level());
        var view = new EntityEnderman(modern) {};
        assertFalse(written(view).hasKey("carried"));
        modern.setCarriedBlock(net.minecraft.world.level.block.Blocks.MELON.defaultBlockState());
        var tag = written(view);
        assertEquals("minecraft:melon_block", tag.getString("carried"));
        ownSaveIsEmpty(view);
        var back = new AnEnderman(level());
        new EntityEnderman(back) {}.readEntityFromNBT(tag);
        assertSame(net.minecraft.world.level.block.Blocks.MELON, back.getCarriedBlock().getBlock());
    }

    @Test
    void aPigZombiesAnger() throws ReflectiveOperationException {
        var modern = new APigZombie(level());
        modern.setRemainingPersistentAngerTime(333);
        modern.setPersistentAngerTarget(new UUID(3, 4));
        var view = new EntityPigZombie(modern) {};
        var tag = written(view);
        assertEquals(333, tag.getShort("Anger"));
        assertEquals(new UUID(3, 4).toString(), tag.getString("HurtBy"));
        ownSaveIsEmpty(view);
        var back = new APigZombie(level());
        new EntityPigZombie(back) {}.readEntityFromNBT(tag);
        assertEquals(333, back.getRemainingPersistentAngerTime());
        assertEquals(new UUID(3, 4), back.getPersistentAngerTarget());
    }

    @Test
    void aSlime() throws ReflectiveOperationException {
        var modern = new ASlime(level());
        modern.setSize(4, true);
        var view = new EntitySlime(modern) {};
        var tag = written(view);
        assertEquals(3, tag.getInteger("Size"));
        ownSaveIsEmpty(view);
        var back = new ASlime(level());
        new EntitySlime(back) {}.readEntityFromNBT(tag);
        assertEquals(4, back.getSize());
    }

    private static final class Cart extends EntityMinecartHopper {
        Cart() {
            super((World) null);
        }

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {
            super.writeEntityToNBT(tag);
        }

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {
            super.readEntityFromNBT(tag);
        }
    }

    @Test
    void aModsHopperCart() {
        var cart = new Cart();
        assertTrue(cart.getBlocked(), "it moves items");
        cart.onActivatorRailPass(0, 0, 0, true);
        assertFalse(cart.getBlocked());
        cart.setTransferTicker(3);
        var tag = new NBTTagCompound();
        cart.writeEntityToNBT(tag);
        assertEquals(3, tag.getInteger("TransferCooldown"));
        assertFalse(tag.getBoolean("Enabled"));
        var back = new Cart();
        assertFalse(back.canTransfer());
        back.readEntityFromNBT(tag);
        assertFalse(back.getBlocked());
        assertTrue(back.canTransfer());
        tag.removeTag("Enabled");
        back.readEntityFromNBT(tag);
        assertTrue(back.getBlocked());
        back.onActivatorRailPass(0, 0, 0, false);
        assertTrue(back.getBlocked());
    }
}
