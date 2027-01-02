package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.mixin.MeleeAttackTimeAccess;
import org.kylebeep.legacyconnector.mixin.PigSteeringAccess;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171;

/** Entity members of 1.14 and 1.15 that later versions removed or reshaped (forward/1.15.2/mc-calls.tsv and mc-bridges.tsv, batch 21); both sides. */
public final class EntityMembers1152 {
    private EntityMembers1152() {}

    // ---- a pet's owner in a saved tag

    /** {@code entity.saveWithoutId(tag)}: up to 1.15 a pet's owner stood in it as the text {@code OwnerUUID}; 1.16 writes four ints under {@code Owner}. */
    public static CompoundTag saveWithoutId(Entity entity, CompoundTag tag) {
        CompoundTag out = entity.saveWithoutId(tag);
        oldOwner(out, owner(entity));
        return out;
    }

    /** {@code entity.save(tag)}, likewise. */
    public static boolean save(Entity entity, CompoundTag tag) {
        boolean saved = entity.save(tag);
        if (saved) oldOwner(tag, owner(entity));
        return saved;
    }

    private static UUID owner(Entity entity) {
        return entity instanceof OwnableEntity pet ? pet.getOwnerUUID() : null;
    }

    /** Beside what the game wrote, which it goes on reading; a key the mod's own entity wrote stays. */
    static void oldOwner(CompoundTag tag, UUID owner) {
        if (owner != null && !tag.contains("OwnerUUID")) tag.putString("OwnerUUID", owner.toString());
    }

    // ---- hits

    /** {@code entity.knockback(attacker, strength, x, z)}: 1.16 dropped the attacker, which the game's own method only handed to Forge's event. */
    public static void knockback(LivingEntity entity, Entity attacker, float strength, double x, double z) {
        entity.knockback(strength, x, z);
    }

    /** The attacker a 1.15 {@code knockback} override gets: the one 1.15 had noted just before it called the method (null when none did). */
    public static Entity attacker(Object self) {
        return ((LivingEntity) self).getLastHurtByMob();
    }

    /** {@code entity.checkAndHandleWater(tag)}: 1.16 added the strength of the current, which was water's for every fluid. */
    public static boolean checkAndHandleWater(Entity entity, Tag1171<Fluid> tag) {
        return Tags1171.updateFluidHeightAndDoFluidPushing(entity, tag, 0.014);
    }

    // ---- saddles and bees

    /** The slot commands name the saddle of a horse by. */
    private static final int SADDLE_SLOT = 400;

    /** {@code horse.setSaddled(saddled)}: 1.16 reads it from the saddle slot, so the saddle is put there or taken away. */
    public static void setSaddled(AbstractHorse horse, boolean saddled) {
        if (horse.isSaddled() != saddled) horse.getSlot(SADDLE_SLOT).set(saddled ? new ItemStack(Items.SADDLE) : ItemStack.EMPTY);
    }

    /** {@code horse.canBeSaddled()}: whether its kind takes a saddle at all (every one but the llamas), not whether this one does now. */
    public static boolean canBeSaddled(AbstractHorse horse) {
        return !(horse instanceof Llama);
    }

    public static void setSaddle(Pig pig, boolean saddled) {
        ((PigSteeringAccess) pig).legacyconnector$steering().setSaddle(saddled);
    }

    /** 1.15's {@code bee.makeAngry(target)}: angry for 20 to 40 seconds at the one that hit it. */
    public static boolean makeAngry(Bee bee, Entity target) {
        bee.setRemainingPersistentAngerTime(400 + bee.getRandom().nextInt(400));
        if (target instanceof LivingEntity living) {
            bee.setLastHurtByMob(living);
            UUID id = living.getUUID();
            bee.setPersistentAngerTarget(id);
        }
        return true;
    }

    // ---- fields

    /** 1.15's {@code ThrowableProjectile.inGround} and {@code shakeTime}, which 1.16 dropped (a thrown thing never stuck); by identity, two sides may share an id. */
    private static final class Stuck {
        boolean inGround;
        int shakeTime;
    }

    private static final Map<ThrowableProjectile, Stuck> STUCK = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    public static boolean inGround(ThrowableProjectile projectile) {
        Stuck s = STUCK.get(projectile);
        return s != null && s.inGround;
    }

    public static void setInGround(ThrowableProjectile projectile, boolean inGround) {
        if (inGround || STUCK.containsKey(projectile)) STUCK.computeIfAbsent(projectile, p -> new Stuck()).inGround = inGround;
    }

    public static int shakeTime(ThrowableProjectile projectile) {
        Stuck s = STUCK.get(projectile);
        return s == null ? 0 : s.shakeTime;
    }

    public static void setShakeTime(ThrowableProjectile projectile, int ticks) {
        if (ticks != 0 || STUCK.containsKey(projectile)) STUCK.computeIfAbsent(projectile, p -> new Stuck()).shakeTime = ticks;
    }

    /** 1.15's {@code MeleeAttackGoal.attackTime}: the ticks until the next hit. */
    public static int attackTime(MeleeAttackGoal goal) {
        return ((MeleeAttackTimeAccess) goal).legacyconnector$ticksUntilNextAttack();
    }

    public static void setAttackTime(MeleeAttackGoal goal, int ticks) {
        ((MeleeAttackTimeAccess) goal).legacyconnector$setTicksUntilNextAttack(ticks);
    }

    private static volatile java.lang.reflect.Method spawnSprintParticle;

    /** {@code entity.updateSprintingState()}: the particles of a sprinting entity. */
    public static void updateSprintingState(Entity entity) {
        if (!entity.canSpawnSprintParticle()) return;
        try {
            java.lang.reflect.Method m = spawnSprintParticle;
            if (m == null) {
                m = Entity.class.getDeclaredMethod("spawnSprintParticle");
                m.setAccessible(true);
                spawnSprintParticle = m;
            }
            m.invoke(entity);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Entity.spawnSprintParticle", e);
        }
    }

    /** {@code player.isRespawnForced()}: the server's player holds it now. */
    public static boolean isRespawnForced(net.minecraft.world.entity.player.Player player) {
        return player instanceof net.minecraft.server.level.ServerPlayer server && server.isRespawnForced();
    }
}
