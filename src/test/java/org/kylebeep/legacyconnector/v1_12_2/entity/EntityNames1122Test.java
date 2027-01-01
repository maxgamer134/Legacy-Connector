package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** The names of 1.12.2's entity registry: what it registered, and null for everything else. */
class EntityNames1122Test {
    /** Class (below net.minecraft.entity) and name of everything EntityList.init registered. */
    private static final String REGISTERED = "item.EntityItem item item.EntityXPOrb xp_orb EntityAreaEffectCloud area_effect_cloud "
            + "monster.EntityElderGuardian elder_guardian monster.EntityWitherSkeleton wither_skeleton monster.EntityStray stray "
            + "projectile.EntityEgg egg EntityLeashKnot leash_knot item.EntityPainting painting projectile.EntityTippedArrow arrow "
            + "projectile.EntitySnowball snowball projectile.EntityLargeFireball fireball projectile.EntitySmallFireball small_fireball "
            + "item.EntityEnderPearl ender_pearl item.EntityEnderEye eye_of_ender_signal projectile.EntityPotion potion "
            + "item.EntityExpBottle xp_bottle item.EntityItemFrame item_frame projectile.EntityWitherSkull wither_skull "
            + "item.EntityTNTPrimed tnt item.EntityFallingBlock falling_block item.EntityFireworkRocket fireworks_rocket "
            + "monster.EntityHusk husk projectile.EntitySpectralArrow spectral_arrow projectile.EntityShulkerBullet shulker_bullet "
            + "projectile.EntityDragonFireball dragon_fireball monster.EntityZombieVillager zombie_villager "
            + "passive.EntitySkeletonHorse skeleton_horse passive.EntityZombieHorse zombie_horse item.EntityArmorStand armor_stand "
            + "passive.EntityDonkey donkey passive.EntityMule mule projectile.EntityEvokerFangs evocation_fangs "
            + "monster.EntityEvoker evocation_illager monster.EntityVex vex monster.EntityVindicator vindication_illager "
            + "monster.EntityIllusionIllager illusion_illager item.EntityMinecartCommandBlock commandblock_minecart "
            + "item.EntityBoat boat item.EntityMinecartEmpty minecart item.EntityMinecartChest chest_minecart "
            + "item.EntityMinecartFurnace furnace_minecart item.EntityMinecartTNT tnt_minecart "
            + "item.EntityMinecartHopper hopper_minecart item.EntityMinecartMobSpawner spawner_minecart monster.EntityCreeper creeper "
            + "monster.EntitySkeleton skeleton monster.EntitySpider spider monster.EntityGiantZombie giant monster.EntityZombie zombie "
            + "monster.EntitySlime slime monster.EntityGhast ghast monster.EntityPigZombie zombie_pigman "
            + "monster.EntityEnderman enderman monster.EntityCaveSpider cave_spider monster.EntitySilverfish silverfish "
            + "monster.EntityBlaze blaze monster.EntityMagmaCube magma_cube boss.EntityDragon ender_dragon boss.EntityWither wither "
            + "passive.EntityBat bat monster.EntityWitch witch monster.EntityEndermite endermite monster.EntityGuardian guardian "
            + "monster.EntityShulker shulker passive.EntityPig pig passive.EntitySheep sheep passive.EntityCow cow "
            + "passive.EntityChicken chicken passive.EntitySquid squid passive.EntityWolf wolf passive.EntityMooshroom mooshroom "
            + "monster.EntitySnowman snowman passive.EntityOcelot ocelot monster.EntityIronGolem villager_golem "
            + "passive.EntityHorse horse passive.EntityRabbit rabbit monster.EntityPolarBear polar_bear passive.EntityLlama llama "
            + "projectile.EntityLlamaSpit llama_spit passive.EntityParrot parrot passive.EntityVillager villager "
            + "item.EntityEnderCrystal ender_crystal";

    private static Level level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    /** A mod's class that no mod registered. */
    private static class EntityTrainingDummy extends EntityLiving {
        EntityTrainingDummy() {
            super((World) null);
        }
    }

    private static Entity view(EntityType<?> type) {
        return EntityBridge1122.wrap(type.create(level));
    }

    @Test
    void everyClassOfTheGameHasItsName() throws ClassNotFoundException {
        String[] words = REGISTERED.split(" ");
        assertEquals(2 * 83, words.length);
        for (int i = 0; i < words.length; i += 2) {
            var type = Class.forName("legacyconnector.v1_12_2.net.minecraft.entity." + words[i]).asSubclass(Entity.class);
            assertEquals(new ResourceLocation(words[i + 1]), EntityList.getKey(type), words[i]);
        }
    }

    @Test
    void aClassNobodyRegisteredHasNone() {
        assertNull(EntityList.getKey(EntityTrainingDummy.class));
        assertNull(EntityList.getKey(EntityLiving.class));
        assertNull(EntityList.getKey(EntityArrow.class));
        assertNull(EntityList.getKey(EntityPlayer.class));
        assertNull(EntityList.getKey(EntityLightningBolt.class));
        assertNull(EntityList.getKey(EntityFishHook.class));
        assertEquals(-1, EntityList.getID(EntityTrainingDummy.class));
        var own = new EntityTrainingDummy();
        assertNull(EntityList.getKey(own));
        assertNull(own.getEntityString());
        assertNull(EntityList.getEntityString(own));
        assertEquals(I18n.translateToLocal("entity.generic.name"), own.getName());
        assertFalse(EntityList.isMatchingName(own, new ResourceLocation("training_dummy")));
        assertFalse(own.writeToNBTOptional(new NBTTagCompound()));
    }

    @Test
    void theLightningAnswersToANameItIsNotRegisteredBy() {
        var bolt = view(EntityType.LIGHTNING_BOLT);
        assertNull(EntityList.getKey(bolt));
        assertTrue(EntityList.isMatchingName(bolt, new ResourceLocation("lightning_bolt")));
        assertFalse(EntityList.isMatchingName(bolt, new ResourceLocation("pig")));
        assertFalse(EntityList.isMatchingName(view(EntityType.PIG), new ResourceLocation("lightning_bolt")));
    }

    /** What a mod catches a mob with: the tag has the old name, and the mob comes back from it. */
    @Test
    void aCaughtMobIsSavedByItsOldName() {
        var pigman = view(EntityType.ZOMBIFIED_PIGLIN);
        assertEquals("minecraft:zombie_pigman", pigman.getEntityString());
        for (int way = 0; way < 3; way++) {
            var tag = new NBTTagCompound();
            if (way == 0) assertTrue(pigman.writeToNBTOptional(tag));
            else if (way == 1) assertTrue(pigman.writeToNBTAtomically(tag));
            else tag = pigman.serializeNBT();
            assertEquals("minecraft:zombie_pigman", tag.getString("id"));
            assertSame(EntityType.ZOMBIFIED_PIGLIN, EntityList.mcc$modernType(new ResourceLocation(tag.getString("id"))));
        }
        var allay = view(EntityType.ALLAY);
        assertEquals("minecraft:allay", allay.getEntityString());
        assertNull(EntityList.getKey(allay.getClass()), "its class is shared with every mob 1.12.2 had none for");
        assertEquals(new ResourceLocation("allay"), EntityList.mcc$getKeyForInstance(allay));
    }

    @Test
    void theGameReadsTheOldNames() {
        var saved = new CompoundTag();
        saved.putString("id", "minecraft:villager_golem");
        var rider = new CompoundTag();
        rider.putString("id", "minecraft:snowman");
        var riders = new ListTag();
        riders.add(rider);
        riders.add(new CompoundTag());
        saved.put("Passengers", riders);
        var now = EntityList.mcc$presentIds(saved);
        assertEquals("minecraft:iron_golem", now.getString("id"));
        assertEquals("minecraft:snow_golem", now.getList("Passengers", 10).getCompound(0).getString("id"));
        assertTrue(now.getList("Passengers", 10).getCompound(1).isEmpty());
        assertEquals("minecraft:villager_golem", saved.getString("id"), "the mod's own tag is left alone");
        saved.putString("id", "nobody:knows_it");
        assertEquals("nobody:knows_it", EntityList.mcc$presentIds(saved).getString("id"));
        saved.putString("id", "minecraft:iron_golem");
        assertEquals("minecraft:iron_golem", EntityList.mcc$presentIds(saved).getString("id"));
    }
}
