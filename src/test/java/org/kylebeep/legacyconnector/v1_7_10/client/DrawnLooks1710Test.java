package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityEnderman;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySquid;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWolf;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities;

/** An entity a mod makes without a world, only to have it drawn, looks as the mod set it: every class the game draws for us, and what 1.7.10's renderer of it read. */
class DrawnLooks1710Test {
    private record Look(String name, String what, Consumer<Entity> set, Function<net.minecraft.world.entity.Entity, Object> seen, Object wanted) {}

    private static final List<Look> LOOKS = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private static <L extends Entity, M extends net.minecraft.world.entity.Entity> void look(String name, String what, Consumer<L> set, Function<M, Object> seen, Object wanted) {
        LOOKS.add(new Look(name, what, (Consumer<Entity>) set, (Function<net.minecraft.world.entity.Entity, Object>) seen, wanted));
    }

    private static void watch(Entity e, int slot, Object value) {
        e.getDataWatcher().updateObject(slot, value);
    }

    private static void hidden(Entity e, String field, Object value) {
        try {
            var f = e.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.set(e, value);
        } catch (ReflectiveOperationException x) {
            throw new AssertionError(x);
        }
    }

    static {
        GameForTests.boot(); // the list names things of the game
        DrawnLooks1710Test.<EntityPotion, ThrownPotion>look("projectile.EntityPotion", "its potion", l -> l.setPotionDamage(16388),
                m -> m.getItem().getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS, net.minecraft.world.item.alchemy.PotionContents.EMPTY)
                        .is(net.minecraft.world.item.alchemy.Potions.POISON), true);
        DrawnLooks1710Test.<EntityWitherSkull, net.minecraft.world.entity.projectile.WitherSkull>look("projectile.EntityWitherSkull", "blue", l -> l.setInvulnerable(true),
                m -> m.isDangerous(), true);
        DrawnLooks1710Test.<EntityEnderCrystal, net.minecraft.world.entity.boss.enderdragon.EndCrystal>look("item.EntityEnderCrystal", "spin",
                l -> EntityEnderCrystal.mcc$set$innerRotation(l, 77), m -> m.time, 77);
        DrawnLooks1710Test.<EntityArrow, net.minecraft.world.entity.projectile.AbstractArrow>look("projectile.EntityArrow", "shake", l -> l.arrowShake = 5, m -> m.shakeTime, 5);
        DrawnLooks1710Test.<EntityXPOrb, net.minecraft.world.entity.ExperienceOrb>look("item.EntityXPOrb", "colour", l -> EntityXPOrb.mcc$set$xpColor(l, 31), m -> m.tickCount, 31);
        DrawnLooks1710Test.<EntityPainting, net.minecraft.world.entity.decoration.Painting>look("item.EntityPainting", "picture",
                l -> EntityPainting.mcc$set$art(l, EntityPainting.EnumArt.Pool), m -> m.getVariant().unwrapKey().orElseThrow().location().getPath(), "pool");
        DrawnLooks1710Test.<EntityTNTPrimed, net.minecraft.world.entity.item.PrimedTnt>look("item.EntityTNTPrimed", "fuse", l -> EntityTNTPrimed.mcc$set$fuse(l, 9), m -> m.getFuse(), 9);
        DrawnLooks1710Test.<EntityBoat, net.minecraft.world.entity.vehicle.VehicleEntity>look("item.EntityBoat", "rocking", l -> {
            l.setTimeSinceHit(7);
            l.setDamageTaken(3.0F);
            l.setForwardDirection(-1);
        }, m -> m.getHurtTime() + " " + m.getDamage() + " " + m.getHurtDir(), "7 3.0 -1");
        for (String cart : List.of("item.EntityMinecartEmpty", "item.EntityMinecartChest", "item.EntityMinecartHopper", "ai.EntityMinecartMobSpawner", "EntityMinecartCommandBlock")) {
            DrawnLooks1710Test.<EntityMinecart, net.minecraft.world.entity.vehicle.VehicleEntity>look(cart, "rocking", l -> {
                l.setRollingAmplitude(7);
                l.setDamage(3.0F);
                l.setRollingDirection(-1);
            }, m -> m.getHurtTime() + " " + m.getDamage() + " " + m.getHurtDir(), "7 3.0 -1");
        }
        DrawnLooks1710Test.<Entity, net.minecraft.world.entity.vehicle.MinecartFurnace>look("item.EntityMinecartFurnace", "fire", l -> watch(l, 16, (byte) 1),
                m -> m.getDisplayBlockState().getValue(net.minecraft.world.level.block.FurnaceBlock.LIT), true);
        DrawnLooks1710Test.<Entity, net.minecraft.world.entity.vehicle.MinecartTNT>look("item.EntityMinecartTNT", "fuse", l -> hidden(l, "minecartTNTFuse", 12), m -> m.getFuse(), 12);

        DrawnLooks1710Test.<EntitySheep, net.minecraft.world.entity.animal.Sheep>look("passive.EntitySheep", "wool", l -> {
            l.setFleeceColor(5);
            l.setSheared(true);
        }, m -> m.getColor().getId() + " " + m.isSheared(), "5 true");
        DrawnLooks1710Test.<Entity, net.minecraft.world.entity.ambient.Bat>look("passive.EntityBat", "hanging", l -> watch(l, 16, (byte) 1), m -> m.isResting(), true);
        DrawnLooks1710Test.<EntityPig, net.minecraft.world.entity.animal.Pig>look("passive.EntityPig", "saddle", l -> l.setSaddled(true), m -> m.isSaddled(), true);
        DrawnLooks1710Test.<EntityVillager, net.minecraft.world.entity.npc.Villager>look("passive.EntityVillager", "trade", l -> l.setProfession(1),
                m -> m.getVillagerData().getProfession(), net.minecraft.world.entity.npc.VillagerProfession.LIBRARIAN);
        DrawnLooks1710Test.<EntityWolf, net.minecraft.world.entity.animal.Wolf>look("passive.EntityWolf", "collar, anger, sitting", l -> {
            l.setTamed(true);
            l.setSitting(true);
            l.setAngry(true);
            l.setCollarColor(3);
        }, m -> m.isTame() + " " + m.isInSittingPose() + " " + m.isAngry() + " " + m.getCollarColor().getId(), "true true true 3");
        DrawnLooks1710Test.<EntityOcelot, net.minecraft.world.entity.animal.Cat>look("passive.EntityOcelot", "skin", l -> {
            l.setTamed(true);
            l.setTameSkin(3);
        }, m -> m.getVariant().is(net.minecraft.world.entity.animal.CatVariant.SIAMESE), true);
        DrawnLooks1710Test.<EntityChicken, net.minecraft.world.entity.animal.Chicken>look("passive.EntityChicken", "wings", l -> {
            l.field_70886_e = 4.0F;
            l.field_70888_h = 3.0F;
            l.destPos = 2.0F;
            l.field_70884_g = 1.0F;
        }, m -> m.flap + " " + m.oFlap + " " + m.flapSpeed + " " + m.oFlapSpeed, "4.0 3.0 2.0 1.0");
        DrawnLooks1710Test.<EntitySquid, net.minecraft.world.entity.animal.Squid>look("passive.EntitySquid", "arms", l -> {
            l.squidPitch = 1.0F;
            l.squidYaw = 2.0F;
            l.tentacleAngle = 3.0F;
        }, m -> m.xBodyRot + " " + m.zBodyRot + " " + m.tentacleAngle, "1.0 2.0 3.0");
        for (String slime : List.of("monster.EntitySlime", "monster.EntityMagmaCube")) {
            DrawnLooks1710Test.<EntitySlime, net.minecraft.world.entity.monster.Slime>look(slime, "squash", l -> EntitySlime.mcc$set$squishFactor(l, 0.5F), m -> m.squish, 0.5F);
        }
        DrawnLooks1710Test.<Entity, net.minecraft.world.entity.monster.Creeper>look("monster.EntityCreeper", "charge and flash", l -> {
            watch(l, 17, (byte) 1);
            hidden(l, "lastActiveTime", 14);
            hidden(l, "timeSinceIgnited", 14);
        }, m -> m.isPowered() + " " + m.getSwelling(0.5F), "true 0.5");
        DrawnLooks1710Test.<EntityEnderman, net.minecraft.world.entity.monster.EnderMan>look("monster.EntityEnderman", "block and scream", l -> {
            l.setCarriedBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.dirt);
            l.setScreaming(true);
        }, m -> m.getCarriedBlock() + " " + m.isCreepy(), "Block{minecraft:dirt} true");
        DrawnLooks1710Test.<Entity, net.minecraft.world.entity.monster.Ghast>look("monster.EntityGhast", "mouth", l -> watch(l, 16, (byte) 1), m -> m.isCharging(), true);
        DrawnLooks1710Test.<Entity, net.minecraft.world.entity.animal.IronGolem>look("monster.EntityIronGolem", "arms", l -> {
            hidden(l, "mcc$attackTimer", 6);
            hidden(l, "mcc$holdRoseTick", 50);
        }, m -> m.getAttackAnimationTick() + " " + m.getOfferFlowerTick(), "6 50");
        DrawnLooks1710Test.<EntityWither, net.minecraft.world.entity.boss.wither.WitherBoss>look("boss.EntityWither", "birth", l -> l.setInvulTime(90), m -> m.getInvulnerableTicks(), 90);
        DrawnLooks1710Test.<EntityDragon, net.minecraft.world.entity.boss.enderdragon.EnderDragon>look("boss.EntityDragon", "wings, bends, death", l -> {
            EntityDragon.mcc$set$animTime(l, 4.0F);
            EntityDragon.mcc$set$prevAnimTime(l, 3.0F);
            EntityDragon.mcc$set$deathTicks(l, 20);
            l.ringBufferIndex = 63;
            l.ringBuffer[63][0] = 30.0D;
            l.ringBuffer[0][1] = 70.0D;
        }, m -> m.flapTime + " " + m.oFlapTime + " " + m.dragonDeathTime + " " + m.posPointer + " " + m.positions[63][0] + " " + m.positions[0][1], "4.0 3.0 20 63 30.0 70.0");
        DrawnLooks1710Test.<EntityLivingBase, net.minecraft.world.entity.LivingEntity>look("passive.EntityCow", "walk", l -> {
            EntityLivingBase.mcc$set$limbSwing(l, 2.0F);
            EntityLivingBase.mcc$set$limbSwingAmount(l, 0.5F);
        }, m -> m.walkAnimation.position() + " " + m.walkAnimation.speed(), "2.0 0.5");
    }

    /** 1.7.10's renderer read nothing of these but place, walk and what an old entity without a world does not keep (health, things worn, name). */
    private static final Set<String> NOTHING = Set.of("monster.EntitySpider", "monster.EntityCaveSpider", "monster.EntityGiantZombie", "monster.EntityPigZombie",
            "monster.EntitySilverfish", "monster.EntityBlaze", "monster.EntityWitch", "monster.EntitySnowman", "passive.EntityMooshroom",
            "projectile.EntitySnowball", "projectile.EntityEgg", "projectile.EntitySmallFireball", "projectile.EntityLargeFireball", "item.EntityEnderPearl",
            "item.EntityExpBottle", "item.EntityFireworkRocket", "EntityLeashKnot");
    /** 1.7.10's constructor asks the world (func_110232_cE), so a mod cannot make one without. */
    private static final Set<String> NEVER = Set.of("passive.EntityHorse");
    /** Read, and copied since before this test: kind of skeleton and zombie (the type itself), frame and falling block. */
    private static final Set<String> BEFORE = Set.of("monster.EntitySkeleton", "monster.EntityZombie", "item.EntityItemFrame", "item.EntityFallingBlock");

    private static BlocksLevel level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var all = new ArrayList<net.minecraft.core.Registry<?>>();
        level.registryAccess().registries().forEach(r -> all.add(r.value()));
        all.add(org.kylebeep.legacyconnector.PicturesForTests.world(Map.of()).registryOrThrow(net.minecraft.core.registries.Registries.PAINTING_VARIANT));
        var registries = BlocksLevel.class.getDeclaredField("registries");
        registries.setAccessible(true);
        registries.set(level, new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(all));
    }

    /** The walk as the mod's mixin opens it; a unit test has no mixins. */
    private static final class Walk extends net.minecraft.world.entity.WalkAnimationState implements org.kylebeep.legacyconnector.mixin.WalkAnimationAccess {
        private float at, before;

        static void give(net.minecraft.world.entity.LivingEntity mob) throws ReflectiveOperationException {
            var f = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("walkAnimation");
            f.setAccessible(true);
            f.set(mob, new Walk());
        }

        @Override
        public float position() {
            return at;
        }

        @Override
        public float legacyconnector$position() {
            return at;
        }

        @Override
        public void legacyconnector$position(float v) {
            at = v;
        }

        @Override
        public float legacyconnector$speedOld() {
            return before;
        }

        @Override
        public void legacyconnector$speedOld(float v) {
            before = v;
        }
    }

    @TestFactory
    Stream<DynamicTest> itLooksAsTheModSetIt() {
        return LOOKS.stream().map(look -> dynamicTest(look.name() + ": " + look.what(), () -> {
            var legacy = (Entity) Class.forName("legacyconnector.v1_7_10.net.minecraft.entity." + look.name()).getConstructor(World.class).newInstance((Object) null);
            look.set().accept(legacy);
            var type = DrawOnly1710.typeOf(legacy);
            assertNotNull(type);
            var drawn = type.create(level);
            if (drawn instanceof net.minecraft.world.entity.LivingEntity mob) Walk.give(mob);
            DrawOnly1710.copy(legacy, drawn);
            assertEquals(look.wanted(), look.seen().apply(drawn));
        }));
    }

    /** A class added to the list of the game's entities is asked the same question. */
    @Test
    void everyClassTheGameDrawsIsLookedAt() throws ReflectiveOperationException {
        var field = VanillaEntities.class.getDeclaredField("TYPES");
        field.setAccessible(true);
        var known = new TreeSet<String>();
        for (Object name : ((Map<?, ?>) field.get(null)).keySet()) known.add((String) name);
        known.add("boss.EntityDragon"); // drawn by the game as well, but in the world it is the layer's own
        var asked = new TreeSet<>(NOTHING);
        asked.addAll(BEFORE);
        asked.addAll(NEVER);
        LOOKS.forEach(look -> asked.add(look.name()));
        assertEquals(known, asked);
    }
}
