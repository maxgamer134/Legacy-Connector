package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.horse.SkeletonHorse;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Size, eye height and seat of a legacy mod's entity (1.13.2 to 1.20.1). Up to 1.20.1 the game's classes answered these in methods ({@code getScale},
 * {@code getStandingEyeHeight}, {@code getPassengersRidingOffset}, {@code getMyRidingOffset}), so a mod's zombie had a zombie's eyes and a baby half the size of its
 * own type. 1.21.1 writes the numbers into the game's own entity types, which a mod's type does not have, and gives babies the size of the game's animal.
 * The values are those of the game's classes of 1.14.4, 1.15.2, 1.16.5, 1.17.1, 1.18.2, 1.19.2 and 1.20.1, read version by version; where they differ the version decides.
 */
public final class OldBody1201 {
    private static final String NEWEST = "1.20.1";
    /** 1.21.1's seats lie this much higher and its riders reach this much lower than before (a player's 0.6 against 0.35): the game moved both ends at once. */
    static final double SEAT_SHIFT = 0.25D;

    private OldBody1201() {}

    /** The version the entity was written for: that of its class, or for a game class under a mod's own entity type that of the mod; null when it is no legacy one. */
    public static String version(Entity entity) {
        String version = LegacyCallers.writtenFor(entity.getClass());
        if (version.isEmpty() && gameClass(entity)) {
            String namespace = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace();
            if (!namespace.equals("minecraft")) version = LegacyCallers.registeredBy(namespace);
        }
        return DamageRules1201.inPlace(version) ? version : null;
    }

    public static boolean old(Entity entity) {
        return version(entity) != null;
    }

    static boolean gameClass(Entity entity) {
        return entity.getClass().getName().startsWith("net.minecraft.");
    }

    private static boolean since(String version, int minor) {
        return DamageRules1201.minor(version) >= minor;
    }

    private static String versionOrNewest(Entity entity) {
        String version = version(entity);
        return version == null ? NEWEST : version;
    }

    // ------------------------------------------------------------------ size

    /** {@code LivingEntity.getScale()} of 1.20.1, the factor of the size (0.5 for a baby); 1.21.1 split it into the age's part and the scale attribute. */
    public static float scale(LivingEntity entity) {
        return entity.getAgeScale() * entity.getScale();
    }

    /**
     * {@code getDimensions(pose)} of 1.20.1 for the classes 1.21.1 gave other numbers, null for an entity that is no legacy one. The animals and zombies had no
     * method of their own: a baby was its own type scaled, never a small copy of the game's cow.
     */
    public static EntityDimensions size(LivingEntity entity) {
        return old(entity) ? sizeOf(entity) : null;
    }

    static EntityDimensions sizeOf(LivingEntity entity) {
        EntityDimensions size = entity.getType().getDimensions().scale(entity.getAgeScale());
        if (entity instanceof Slime slime) return size.scale(0.255F * slime.getSize());
        if (entity instanceof Phantom phantom) return size.scale((size.width() + 0.2F * phantom.getPhantomSize()) / size.width());
        return size;
    }

    // ------------------------------------------------------------------ eye height

    /** The dimensions with the eye height 1.20.1 asked the entity for; unchanged for an entity that is no legacy one. */
    public static EntityDimensions withEyes(Entity entity, Pose pose, EntityDimensions dimensions) {
        String version = version(entity);
        return version == null ? dimensions : withEyes(entity, pose, dimensions, version);
    }

    static EntityDimensions withEyes(Entity entity, Pose pose, EntityDimensions dimensions, String version) {
        // 0.2 asleep, before any class was asked: 1.21.1's sleeping dimensions say so
        if (entity instanceof LivingEntity && pose == Pose.SLEEPING) return dimensions;
        // the scale attribute is 1.21.1's: the old method sees the size without it, and its answer grows with the entity
        float scale = entity instanceof LivingEntity living ? living.getScale() : 1.0F;
        float eyes = scale == 1.0F ? standingEyes(entity, pose, dimensions, version) : standingEyes(entity, pose, dimensions.scale(1.0F / scale), version) * scale;
        return eyes == dimensions.eyeHeight() ? dimensions : dimensions.withEyeHeight(eyes);
    }

    /**
     * The dimensions {@code getEyeHeight(pose)} reads. An override of that method answers this question alone, as up to 1.20.1, where the eye height an entity
     * keeps came from {@code getEyeHeight(pose, dimensions)}; its answer is in the dimensions (Mc1201Migration.migratePoseEyeHeight).
     */
    public static EntityDimensions eyesOfPose(Entity entity, Pose pose, EntityDimensions dimensions) {
        return ownPoseEyes(entity.getClass()) ? dimensions : withEyes(entity, pose, dimensions);
    }

    static boolean ownPoseEyes(Class<?> type) {
        return OWN_POSE_EYES.get(type);
    }

    private static final ClassValue<Boolean> OWN_POSE_EYES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "mcc$legacyPoseEyeHeight", float.class, Pose.class) != null;
        }
    };

    private static float standingEyes(Entity entity, Pose pose, EntityDimensions dimensions, String version) {
        if (entity instanceof LegacyEyeHeightSource source && !(entity instanceof LivingEntity)) return source.getEyeHeight(pose, dimensions);
        return entity instanceof LegacyStandingEyeSource source ? source.getStandingEyeHeight(pose, dimensions) : eyes(entity, dimensions, version);
    }

    /** {@code entity.getStandingEyeHeight(pose, dimensions)} (a call). */
    public static float standingEyeHeight(Entity entity, Pose pose, EntityDimensions dimensions) {
        return standingEyes(entity, pose, dimensions, versionOrNewest(entity));
    }

    /** {@code super.getStandingEyeHeight(pose, dimensions)} in a mod's override: the answer of the game's class above it. */
    public static float superStandingEyeHeight(Entity entity, Pose pose, EntityDimensions dimensions) {
        return eyes(entity, dimensions, versionOrNewest(entity));
    }

    /** {@code entity.getEyeHeight(pose, dimensions)} (a call). */
    public static float eyeHeight(Entity entity, Pose pose, EntityDimensions dimensions) {
        if (entity instanceof LivingEntity && pose == Pose.SLEEPING) return 0.2F;
        return standingEyeHeight(entity, pose, dimensions);
    }

    /** {@code super.getEyeHeight(pose, dimensions)} in a mod's override: a living entity went on to {@code getStandingEyeHeight}. */
    public static float superEyeHeight(Entity entity, Pose pose, EntityDimensions dimensions) {
        if (!(entity instanceof LivingEntity)) return eyes(entity, dimensions, versionOrNewest(entity));
        return pose == Pose.SLEEPING ? 0.2F : standingEyeHeight(entity, pose, dimensions);
    }

    /** What the game's classes answered, the nearest one first. */
    static float eyes(Entity entity, EntityDimensions dimensions, String version) {
        float height = dimensions.height();
        boolean baby = entity instanceof LivingEntity living && living.isBaby();
        // monsters
        if (entity instanceof ZombifiedPiglin && since(version, 20)) return baby ? 0.96999997F : 1.79F;
        if (entity instanceof Zombie) return baby ? 0.93F : 1.74F;
        if (entity instanceof WitherSkeleton) return 2.1F;
        if (entity instanceof AbstractSkeleton) return 1.74F;
        if (entity instanceof CaveSpider) return 0.45F;
        if (entity instanceof Spider) return 0.65F;
        if (entity instanceof EnderMan) return 2.55F;
        if (entity instanceof Endermite || entity instanceof Silverfish) return since(version, 16) ? 0.13F : 0.1F;
        if (entity instanceof Piglin) {
            if (since(version, 20)) return baby ? 1.79F - 0.82F : 1.79F;
            return baby ? 0.93F : 1.74F;
        }
        if (entity instanceof AbstractPiglin && since(version, 20)) return 1.79F;
        if (entity instanceof Slime) return 0.625F * height;
        if (entity instanceof Phantom) return height * 0.35F;
        if (entity instanceof Ghast) return 2.6F;
        if (entity instanceof Giant) return 10.440001F;
        if (entity instanceof Guardian) return height * 0.5F;
        if (entity instanceof Shulker) return 0.5F;
        if (entity instanceof Vex && since(version, 20)) return height - 0.28125F;
        if (entity instanceof Witch) return 1.62F;
        // animals and villagers
        if (entity instanceof AbstractVillager) return baby ? 0.81F : 1.62F;
        if (entity instanceof Cow) return baby ? height * 0.95F : 1.3F;
        if (entity instanceof Sheep) return 0.95F * height;
        if (entity instanceof Chicken) return baby ? height * 0.85F : height * 0.92F;
        if (entity instanceof AbstractHorse) return entity instanceof Camel ? height - 0.1F : height * 0.95F;
        if (entity instanceof Wolf) return height * 0.8F;
        if (entity instanceof Fox) return baby ? height * 0.85F : 0.4F;
        if (entity instanceof Cat) return height * 0.5F;
        if (entity instanceof Parrot) return height * 0.6F;
        if (entity instanceof Bee && since(version, 15)) return height * 0.5F;
        if (entity instanceof Bat) return height / 2.0F;
        if (entity instanceof Squid) return height * 0.5F;
        if (entity instanceof Dolphin) return 0.3F;
        if (entity instanceof AbstractFish) return height * 0.65F;
        if (entity instanceof Axolotl) return height * 0.655F;
        if (entity instanceof Allay || entity instanceof Sniffer) return height * 0.6F;
        if (entity instanceof SnowGolem) return 1.7F;
        if (entity instanceof ArmorStand) return height * (baby ? 0.5F : 0.9F);
        // a player's 1.62, 1.27 and 0.4 are in the pose's dimensions
        if (entity instanceof Player) return dimensions.eyeHeight();
        // no living entities
        if (entity instanceof AbstractArrow) return since(version, 16) ? 0.13F : 0.0F;
        if (entity instanceof PrimedTnt) return since(version, 16) ? 0.15F : 0.0F;
        if (entity instanceof Boat && since(version, 16)) return height;
        if (entity instanceof ItemFrame) return 0.0F;
        if (entity instanceof LeashFenceKnotEntity) return since(version, 17) ? 0.0625F : -0.0625F;
        return height * 0.85F;
    }

    // ------------------------------------------------------------------ seats

    /** {@code entity.getPassengersRidingOffset()} (a call): how high above the vehicle's feet a rider was put. */
    public static double passengersRidingOffset(Entity entity) {
        return passengersRidingOffset(entity, versionOrNewest(entity));
    }

    static double passengersRidingOffset(Entity entity, String version) {
        return entity instanceof LegacyPassengerOffsetSource source ? source.getPassengersRidingOffset() : seat(entity, version);
    }

    /** {@code super.getPassengersRidingOffset()} in a mod's override. */
    public static double superPassengersRidingOffset(Entity entity) {
        return seat(entity, versionOrNewest(entity));
    }

    static double seat(Entity entity, String version) {
        double height = entity.getBbHeight();
        double plain = height * 0.75D;
        if (entity instanceof AbstractMinecart) return 0.0D;
        if (entity instanceof Boat boat) return since(version, 20) && boat.getVariant() == Boat.Type.BAMBOO ? 0.25D : -0.1D;
        if (entity instanceof Camel camel) return camel.getDimensions(camel.isCamelSitting() ? Pose.SITTING : Pose.STANDING).height() - (camel.isBaby() ? 0.35F : 0.6F);
        if (entity instanceof Llama) return height * (since(version, 18) ? 0.6D : 0.67D);
        if (entity instanceof AbstractChestedHorse) return plain - 0.25D;
        if (entity instanceof SkeletonHorse) return plain - 0.1875D;
        if (entity instanceof Hoglin || entity instanceof Zoglin) return height - (((LivingEntity) entity).isBaby() ? 0.2D : 0.15D);
        if (entity instanceof Piglin) return height * 0.92D;
        if (entity instanceof Ravager) return 2.1D;
        if (entity instanceof Sniffer) return 1.8D;
        if (entity instanceof Spider) return entity.getBbHeight() * 0.5F;
        if (entity instanceof Phantom && since(version, 20)) return entity.getEyeHeight();
        if (entity instanceof EnderDragon dragon && since(version, 20)) return dragon.getSubEntities()[2].getBbHeight(); // its body
        if (entity instanceof Strider strider) {
            float speed = Math.min(0.25F, strider.walkAnimation.speed());
            return height - 0.19D + 0.12F * Mth.cos(strider.walkAnimation.position() * 1.5F) * 2.0F * speed;
        }
        return plain;
    }

    /** {@code entity.getMyRidingOffset()} (a call): how far a rider sat above the seat. */
    public static double myRidingOffset(Entity entity) {
        return myRidingOffset(entity, versionOrNewest(entity));
    }

    static double myRidingOffset(Entity entity, String version) {
        if (entity instanceof LegacyRidingOffset204 source) return source.getMyRidingOffset(entity.getVehicle());
        return entity instanceof LegacyMyRidingOffsetSource source ? source.getMyRidingOffset() : rider(entity, version);
    }

    /** {@code super.getMyRidingOffset()} in a mod's override. */
    public static double superMyRidingOffset(Entity entity) {
        return rider(entity, versionOrNewest(entity));
    }

    static double rider(Entity entity, String version) {
        boolean baby = entity instanceof LivingEntity living && living.isBaby();
        if (entity instanceof Player) return -0.35D;
        if (entity instanceof ZombifiedPiglin || entity instanceof AbstractPiglin) return baby ? (since(version, 16) ? -0.05D : 0.0D) : -0.45D;
        if (entity instanceof Zombie) return baby ? 0.0D : -0.45D;
        if (entity instanceof AbstractSkeleton) return -0.6D;
        if (entity instanceof PatrollingMonster) return -0.45D;
        if (entity instanceof Endermite || entity instanceof Silverfish) return 0.1D;
        if ((entity instanceof Vex || entity instanceof Allay) && since(version, 20)) return 0.4D;
        if (entity instanceof Animal) return 0.14D;
        if (entity instanceof ArmorStand stand) return stand.isMarker() ? 0.0D : 0.1F;
        if (entity instanceof Shulker && since(version, 17) && entity.getVehicle() != null
                && (entity.getVehicle() instanceof Boat || entity.getVehicle().getType() == net.minecraft.world.entity.EntityType.MINECART)) {
            return 0.1875D - passengersRidingOffset(entity.getVehicle(), version);
        }
        return 0.0D;
    }

    /**
     * The seat of a legacy vehicle, from {@code Entity.getPassengerAttachmentPoint} (a horse adds its rearing to it, as {@code AbstractHorse.positionRider} did); null for
     * another vehicle. A chicken's rider sat at half its height and 0.1 behind the middle, whatever its offset said.
     */
    public static Vec3 plainSeat(Entity vehicle) {
        String version = version(vehicle);
        return version == null ? null : plainSeat(vehicle, version);
    }

    static Vec3 plainSeat(Entity vehicle, String version) {
        if (vehicle instanceof Chicken chicken) return behind(chicken, 0.1F, chicken.getBbHeight() * 0.5D);
        return new Vec3(0.0D, passengersRidingOffset(vehicle, version), 0.0D);
    }

    /** The seat of a legacy vehicle of a class with its own rule in 1.21.1: the place along the boat or camel is the game's still, the height is the old one. */
    public static Vec3 ownSeat(Entity vehicle, EntityDimensions dimensions, float scale, Vec3 seat) {
        String version = version(vehicle);
        return version == null ? seat : ownSeat(vehicle, dimensions, scale, seat, version);
    }

    static Vec3 ownSeat(Entity vehicle, EntityDimensions dimensions, float scale, Vec3 seat, String version) {
        double height = passengersRidingOffset(vehicle, version);
        if (vehicle instanceof Camel || vehicle instanceof Boat) {
            if (vehicle.isRemoved()) return new Vec3(seat.x, 0.01F, seat.z);
            // the camel's getting up and lying down is added to height - 0.375
            return new Vec3(seat.x, vehicle instanceof Camel ? seat.y - (dimensions.height() - 0.375F * scale) + height : height, seat.z);
        }
        return vehicle instanceof Llama llama ? behind(llama, 0.3F, height) : new Vec3(0.0D, height, 0.0D);
    }

    private static Vec3 behind(LivingEntity vehicle, float distance, double height) {
        return new Vec3(0.0D, height, -distance).yRot(-vehicle.yBodyRot * Mth.DEG_TO_RAD);
    }

    /**
     * What {@code Entity.positionRider} takes off the seat for the rider. Two ends of one version fit each other; where a legacy entity meets one of the game's the
     * old numbers of both apply, and a modern mod's entity, which has none, is met with the difference between the two ways of counting.
     */
    public static Vec3 riderPoint(Entity vehicle, Entity rider, Vec3 point) {
        String vehicleVersion = version(vehicle), riderVersion = version(rider);
        if (vehicleVersion == null && riderVersion == null) return point;
        return riderPoint(vehicle, vehicleVersion, rider, riderVersion, point);
    }

    static Vec3 riderPoint(Entity vehicle, String vehicleVersion, Entity rider, String riderVersion, Vec3 point) {
        if (vehicleVersion != null) {
            if (riderVersion == null && !gameClass(rider)) return new Vec3(0.0D, point.y - SEAT_SHIFT, 0.0D);
            return new Vec3(0.0D, -myRidingOffset(rider, riderVersion == null ? vehicleVersion : riderVersion), 0.0D);
        }
        double mine = myRidingOffset(rider, riderVersion);
        if (!gameClass(vehicle)) return new Vec3(0.0D, SEAT_SHIFT - mine, 0.0D);
        double seat = vehicle.getPassengerRidingPosition(rider).y - vehicle.getY();
        return new Vec3(0.0D, seat - gameSeat(vehicle, rider, seat, riderVersion) - mine, 0.0D);
    }

    /** Where 1.20.1 put the riders of one of the game's own vehicles, above its feet; {@code seat} is where 1.21.1 puts them. */
    private static double gameSeat(Entity vehicle, Entity rider, double seat, String version) {
        if (vehicle instanceof Chicken) return vehicle.getBbHeight() * 0.5D;
        double old = seat(vehicle, version);
        if (vehicle instanceof Camel camel) return seat - (camel.getDimensions(camel.getPose()).height() - 0.375F * scale(camel)) + old;
        if (vehicle instanceof AbstractHorse && !(vehicle instanceof Llama)) {
            // the rearing horse's part, which both versions add
            int index = vehicle.getPassengers().indexOf(rider);
            return old + seat - vehicle.getAttachments().getClamped(net.minecraft.world.entity.EntityAttachment.PASSENGER, index, vehicle.getYRot()).y;
        }
        return old;
    }
}
