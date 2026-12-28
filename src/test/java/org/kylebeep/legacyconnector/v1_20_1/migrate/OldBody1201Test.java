package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.ImmutableList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.animal.equine.SkeletonHorse;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Size, eyes and seats of a legacy mod's entity are what its own version's classes said (the numbers are 1.20.1's and older ones' from the game's code). */
class OldBody1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class BigCow extends Cow {
        boolean baby;

        BigCow() {
            super(null, null);
        }

        @Override public boolean isBaby() { return baby; }
        @Override public EntityType<?> getType() { return EntityType.RAVAGER; } // 1.95 x 2.2
    }

    static class Ghoul extends Zombie implements LegacyStandingEyeSource {
        float eyes = -1, scale = 1;

        Ghoul() {
            super(null, null);
        }

        @Override public boolean isBaby() { return false; }
        @Override public float getScale() { return scale; }
        @Override public float getStandingEyeHeight(Pose pose, EntityDimensions size) {
            return eyes < 0 ? OldBody1201.superStandingEyeHeight(this, pose, size) : size.height() * eyes;
        }
    }

    static class Blob extends Slime {
        Blob() {
            super(null, null);
        }

        @Override public int getSize() { return 4; }
        @Override public boolean isBaby() { return false; }
        @Override public EntityType<? extends Slime> getType() { return EntityType.SLIME; }
    }

    static class Ray extends Phantom {
        Ray() {
            super(null, null);
        }

        @Override public int getPhantomSize() { return 3; }
        @Override public boolean isBaby() { return false; }
        @Override public EntityType<?> getType() { return EntityType.PHANTOM; }
    }

    /** A mount with a seat of its own. */
    static class Raft extends Boat implements LegacyPassengerOffsetSource {
        Raft() {
            super(null, null);
        }

        @Override public double getPassengersRidingOffset() { return 0.4D; }
        @Override public Type getVariant() { return Type.OAK; }
    }

    private static <T extends Entity> T sized(Class<T> type, float width, float height) throws ReflectiveOperationException {
        T e = Allocated.of(type);
        Allocated.set(e, Entity.class, "dimensions", EntityDimensions.scalable(width, height));
        Allocated.set(e, Entity.class, "passengers", ImmutableList.of());
        Allocated.set(e, Entity.class, "position", Vec3.ZERO);
        return e;
    }

    private static float eyes(Class<? extends Entity> type, float height, String version) throws ReflectiveOperationException {
        return OldBody1201.eyes(Allocated.of(type), EntityDimensions.scalable(1, height), version);
    }

    @Test
    void aBabyIsItsOwnTypeAtHalfTheSize() throws Exception {
        BigCow cow = Allocated.of(BigCow.class);
        assertEquals(1.95F, OldBody1201.sizeOf(cow).width());
        cow.baby = true;
        assertEquals(0.975F, OldBody1201.sizeOf(cow).width()); // the game's calf is 0.45
        assertEquals(1.1F, OldBody1201.sizeOf(cow).height());
    }

    @Test
    void aSlimeAndAPhantomGrowByTheOldSteps() throws Exception {
        assertEquals(EntityType.SLIME.getDimensions().width() * 0.255F * 4, OldBody1201.sizeOf(Allocated.of(Blob.class)).width(), 1e-5F);
        assertEquals(0.9F + 0.2F * 3, OldBody1201.sizeOf(Allocated.of(Ray.class)).width(), 1e-5F);
    }

    @Test
    void theEyesAreThoseOfTheGameClassAbove() throws Exception {
        assertEquals(1.3F, OldBody1201.eyes(Allocated.of(BigCow.class), EntityDimensions.scalable(1, 3), "1.20.1"));
        assertEquals(1.74F, OldBody1201.eyes(Allocated.of(Ghoul.class), EntityDimensions.scalable(1, 3), "1.16.5"));
        assertEquals(0.13F, eyes(Arrow.class, 0.5F, "1.20.1"));
        assertEquals(0.0F, eyes(Arrow.class, 0.5F, "1.15.2"));
        assertEquals(2.0F, eyes(Boat.class, 2, "1.18.2"));
        assertEquals(1.7F, eyes(Boat.class, 2, "1.14.4"), 1e-6F);
        assertEquals(0.8F * 0.85F, eyes(net.minecraft.world.entity.item.ItemEntity.class, 0.8F, "1.20.1"), 1e-6F);
    }

    @Test
    void theModsAnswerComesFirstAndTheScaleAttributeIsNoneOfItsBusiness() throws Exception {
        Ghoul ghoul = Allocated.of(Ghoul.class);
        ghoul.scale = 1;
        ghoul.eyes = -1;
        EntityDimensions size = EntityDimensions.scalable(1, 3);
        assertEquals(1.74F, OldBody1201.withEyes(ghoul, Pose.STANDING, size, "1.20.1").eyeHeight());
        ghoul.eyes = 0.5F;
        assertEquals(1.5F, OldBody1201.withEyes(ghoul, Pose.STANDING, size, "1.20.1").eyeHeight());
        ghoul.eyes = -1;
        ghoul.scale = 2;
        assertEquals(3.48F, OldBody1201.withEyes(ghoul, Pose.STANDING, size.scale(2), "1.20.1").eyeHeight());
        assertSame(size, OldBody1201.withEyes(ghoul, Pose.SLEEPING, size, "1.20.1"));
        assertSame(size, OldBody1201.withEyes(ghoul, Pose.STANDING, size)); // this class is no legacy mod's
    }

    /** What the loader makes of an override of {@code getEyeHeight(pose)}. */
    static class Deployer extends Ghoul {
        public float mcc$legacyPoseEyeHeight(Pose pose) { return 0; }
    }

    @Test
    void anOverrideOfThePosesEyeHeightAnswersOnlyThatQuestion() throws Exception {
        Deployer deployer = Allocated.of(Deployer.class);
        deployer.scale = 1;
        deployer.eyes = -1;
        EntityDimensions answered = EntityDimensions.scalable(1, 3).withEyeHeight(0);
        assertSame(answered, OldBody1201.eyesOfPose(deployer, Pose.STANDING, answered));
        assertEquals(1.74F, OldBody1201.withEyes(deployer, Pose.STANDING, answered, "1.16.5").eyeHeight());
    }

    static class Imp extends Endermite {
        Imp() {
            super(null, null);
        }

        @Override public boolean isBaby() { return false; }
    }

    static class Sprite extends Vex {
        Sprite() {
            super(null, null);
        }

        @Override public boolean isBaby() { return false; }
    }

    @Test
    void theVersionDecidesWhereTheGameChanged() throws Exception {
        assertEquals(0.1F, eyes(Imp.class, 1, "1.15.2"));
        assertEquals(0.13F, eyes(Imp.class, 1, "1.16.5"));
        assertEquals(0.85F, eyes(Sprite.class, 1, "1.19.2"));
        assertEquals(1 - 0.28125F, eyes(Sprite.class, 1, "1.20.1"));
        assertEquals(0.67D, OldBody1201.seat(sized(Llama.class, 1, 1), "1.17.1"));
        assertEquals(0.6D, OldBody1201.seat(sized(Llama.class, 1, 1), "1.18.2"));
        assertEquals(0.0D, OldBody1201.rider(Allocated.of(Sprite.class), "1.19.2"));
        assertEquals(0.4D, OldBody1201.rider(Allocated.of(Sprite.class), "1.20.1"));
    }

    static class Raider extends Vindicator {
        Raider() {
            super(null, null);
        }

        @Override public boolean isBaby() { return false; }
    }

    @Test
    void aSeatIsThreeQuartersUpUnlessTheClassSaysOtherwise() throws Exception {
        assertEquals(1.5D, OldBody1201.seat(sized(BigCow.class, 1, 2), "1.20.1"));
        assertEquals(1.5D - 0.1875D, OldBody1201.seat(sized(SkeletonHorse.class, 1, 2), "1.20.1"));
        assertEquals(-0.45D, OldBody1201.rider(Allocated.of(Raider.class), "1.20.1"));
        Chicken hen = sized(Chicken.class, 1, 1);
        Vec3 seat = OldBody1201.plainSeat(hen, "1.20.1");
        assertEquals(0.5D, seat.y);
        assertEquals(-0.1D, seat.z, 1e-6);
    }

    @Test
    void twoRidersOfAModsBoatKeepTheirPlaces() throws Exception {
        Raft raft = sized(Raft.class, 1.375F, 0.5625F);
        Vec3 seat = OldBody1201.ownSeat(raft, null, 1, new Vec3(0.1D, 0.1875D, -0.6D), "1.20.1");
        assertEquals(new Vec3(0.1D, 0.4D, -0.6D), seat);
    }

    @Test
    void aRiderOfTheGameSitsWhereTheOldVersionPutIt() throws Exception {
        BigCow mount = sized(BigCow.class, 1, 2);
        Vec3 now = new Vec3(0, 0.6D, 0);
        // a player: 0.35 below the seat, no longer 0.6
        assertEquals(0.35D, OldBody1201.riderPoint(mount, "1.20.1", sized(net.minecraft.server.level.ServerPlayer.class, 1, 2), null, now).y);
        // a modern mod's entity (this test's class) has no old number
        assertEquals(0.35D, OldBody1201.riderPoint(mount, "1.20.1", Allocated.of(Raider.class), null, now).y, 1e-9);
        // a legacy one brings its own
        assertEquals(0.45D, OldBody1201.riderPoint(mount, "1.20.1", Allocated.of(Raider.class), "1.20.1", now).y);
    }

    @Test
    void aLegacyRiderInTheGamesMinecartSitsWhereItDid() throws Exception {
        Minecart cart = sized(Minecart.class, 0.98F, 0.7F);
        Raider rider = sized(Raider.class, 1, 2);
        double seat = cart.getPassengerRidingPosition(rider).y; // 1.21.1's, which positionRider starts from
        assertEquals(-0.45D, seat - OldBody1201.riderPoint(cart, null, rider, "1.18.2", Vec3.ZERO).y, 1e-6);
    }
}
