package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityParrot;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityArmorStand;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateSwimmer;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import testmod1122.Horses1122;
import testmod1122.MobRules1122;
import testmod1122.Monsters1122;

/** Rules of 1.12.2's mob classes that hold for a mod's mob too, read from their bytecode. */
class MobRules1122Test {
    private static final Vec3 WEB = new Vec3(0.25, 0.05, 0.25);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A snapped lead takes a creature's legs (flag 1); {@code EntityLiving.onUpdate} gives them back at its next fifth tick. */
    @Test
    void aMobWalksAgainAfterItsLeadSnapped() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Monsters1122.Plain.class);
        HostedMob1122.host(mob).tickCount = 4;
        mob.tasks.disableControlFlag(1);
        mob.mcc$updateControlFlags();
        assertTrue(mob.tasks.isControlFlagDisabled(1), "not in between");
        HostedMob1122.host(mob).tickCount = 5;
        mob.mcc$updateControlFlags();
        for (int flag : new int[] {1, 2, 4}) assertFalse(mob.tasks.isControlFlagDisabled(flag));
    }

    /** Potions, clouds and beacons of the game come through the mob's own {@code addPotionEffect}. */
    @Test
    void aMobIsAskedAboutEveryEffect() throws ReflectiveOperationException {
        var immune = HostedMob1122.of(MobRules1122.Immune.class);
        assertFalse(HostedMob1122.host(immune).addEffect(new MobEffectInstance(MobEffects.POISON, 100)));
        assertEquals(1, immune.asked);
        assertFalse(HostedMob1122.host(immune).hasEffect(MobEffects.POISON));

        var sensitive = HostedMob1122.of(MobRules1122.Sensitive.class);
        assertTrue(HostedMob1122.host(sensitive).addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 0)));
        assertEquals(1, HostedMob1122.host(sensitive).getEffect(MobEffects.SLOWNESS).getAmplifier());

        var plain = HostedMob1122.of(Monsters1122.Plain.class);
        assertTrue(HostedMob1122.host(plain).addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100)));
    }

    @Test
    void nothingTakesHoldOfAWither() throws ReflectiveOperationException {
        var wither = HostedMob1122.host(HostedMob1122.of(Monsters1122.Wither.class));
        assertFalse(wither.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100)));
        assertFalse(wither.hasEffect(MobEffects.SLOWNESS));
        wither.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), WEB);
        assertFalse(stuck(wither));
        var spider = HostedMob1122.host(HostedMob1122.of(Monsters1122.Spider.class));
        spider.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), WEB);
        assertFalse(stuck(spider));
        spider.makeStuckInBlock(Blocks.SWEET_BERRY_BUSH.defaultBlockState(), WEB);
        assertTrue(stuck(spider), "only webs");
        var plain = HostedMob1122.host(HostedMob1122.of(Monsters1122.Plain.class));
        plain.makeStuckInBlock(Blocks.COBWEB.defaultBlockState(), WEB);
        assertTrue(stuck(plain));
    }

    private static boolean stuck(net.minecraft.world.entity.Entity mob) throws ReflectiveOperationException {
        var speed = net.minecraft.world.entity.Entity.class.getDeclaredField("stuckSpeedMultiplier");
        speed.setAccessible(true);
        return !Vec3.ZERO.equals(speed.get(mob));
    }

    @Test
    void aHorseJumpsByItselfLikeAnyMob() throws ReflectiveOperationException {
        var horse = HostedMob1122.host(HostedMob1122.of(Horses1122.Horse.class));
        var strength = horse.getAttribute(Attributes.JUMP_STRENGTH);
        if (strength != null) strength.setBaseValue(1.0);
        assertEquals(0.42F, horse.getJumpPower(1.0F), 1.0E-6F);
    }

    @Test
    void aPackHorseKeepsAllItsInventoryHolds() throws ReflectiveOperationException {
        var horse = HostedMob1122.of(MobRules1122.Pack.class);
        horse.chest();
        horse.put(10, new ItemStack(Items.STICK, 3));
        horse.put(16, new ItemStack(Items.STICK, 5));
        var tag = new NBTTagCompound();
        horse.writeEntityToNBT(tag);
        var again = HostedMob1122.of(MobRules1122.Pack.class);
        again.readEntityFromNBT(tag);
        assertEquals(3, again.at(10).getCount());
        assertEquals(5, again.at(16).getCount(), "beyond its three columns");
    }

    @Test
    void shulkersDoNotBurnAndGuardiansSwim() throws ReflectiveOperationException {
        assertTrue(HostedMob1122.of(MobRules1122.Shulker.class).isImmuneToFire());
        assertFalse(HostedMob1122.of(Monsters1122.Plain.class).isImmuneToFire());
        var guardian = HostedMob1122.of(MobRules1122.Guardian.class);
        assertInstanceOf(PathNavigateSwimmer.class, guardian.getNavigator());
        assertNotSame(legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper.class, guardian.getMoveHelper().getClass());
        guardian.setAIMoveSpeed(1.0F);
        guardian.getMoveHelper().onUpdateMoveHelper();
        assertEquals(0.0F, guardian.getAIMoveSpeed(), "nowhere to go");
        assertFalse(guardian.isMoving());
    }

    @Test
    void aSmallStandIsAChild() throws ReflectiveOperationException {
        var stand = HostedMob1122.of(MobRules1122.Stand.class);
        assertFalse(stand.isChild());
        var tag = new NBTTagCompound();
        stand.writeEntityToNBT(tag);
        tag.setBoolean("Small", true);
        stand.readEntityFromNBT(tag);
        assertTrue(stand.isChild());
    }

    @Test
    void aStandFallsApartAtTheSecondPunch() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var stand = HostedMob1122.in(MobRules1122.Stand.class, level);
        assertFalse(stand.attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource.CACTUS, 50.0F));
        assertFalse(stand.mcc$entity.isRemoved(), "a cactus does nothing to it");
        EntityArmorStand.mcc$set$punchCooldown(stand, -10L);
        var punch = new legacyconnector.v1_12_2.net.minecraft.util.EntityDamageSource("player", null);
        stand.attackEntityFrom(punch, 1.0F);
        assertFalse(stand.mcc$entity.isRemoved());
        assertEquals(stand.getMaxHealth(), stand.getHealth(), "no wounds");
        stand.attackEntityFrom(punch, 1.0F);
        assertTrue(stand.mcc$entity.isRemoved());
        assertFalse(stand.canBePushed());
        assertFalse(stand.attackable());
    }

    @Test
    void aStandIsDressedByHand() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var stand = HostedMob1122.in(MobRules1122.Stand.class, level);
        var player = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(
                org.kylebeep.legacyconnector.AServerPlayer.of(level, net.minecraft.world.level.GameType.SURVIVAL));
        var hand = legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND;
        var head = legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.HEAD;
        player.setHeldItem(hand, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_HELMET));
        var top = new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(0.0D, 1.7D, 0.0D);
        stand.applyPlayerInteraction(player, top, hand);
        assertTrue(stand.hasItemInSlot(head));
        assertTrue(player.getHeldItem(hand).isEmpty());
        stand.applyPlayerInteraction(player, top, hand);
        assertFalse(stand.hasItemInSlot(head), "taken off again");
        assertFalse(player.getHeldItem(hand).isEmpty());
        player.setHeldItem(hand, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK));
        assertEquals(legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL, stand.applyPlayerInteraction(player, top, hand), "it has no arms");
    }

    /** Forge's hook builds a portal for a player only. */
    @Test
    void nobodyButAPlayerBuildsAPortal() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var placer = new MobRules1122.Placer(assertInstanceOf(WorldServer.class, WorldBridge1122.wrap(level)));
        placer.placeEntity(WorldBridge1122.wrap(level), HostedMob1122.in(Monsters1122.Plain.class, level), 0.0F);
        assertEquals(List.of("existing"), placer.asked);
    }

    @Test
    void whatArrivesKnowsWhichWayItWentIn() throws ReflectiveOperationException {
        var old = HostedMob1122.of(MobRules1122.Traveller.class);
        var arrived = HostedMob1122.of(MobRules1122.Traveller.class);
        old.enter(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.WEST);
        arrived.mcc$copyPortal(old);
        assertEquals(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.WEST, arrived.entered());
    }

    @Test
    void aParrotMayLoseAVoice() {
        assertDoesNotThrow(() -> EntityParrot.registerMimicSound(Monsters1122.Plain.class, null));
    }
}
