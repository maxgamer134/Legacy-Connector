package org.kylebeep.legacyconnector.compat.kubejs;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The live game objects a script function is handed when it runs (CraftTweaker's {@code IEntity} / {@code IEntityLivingBase} /
 * {@code IPlayer}, {@code IDamageSource}, {@code IWorld}, {@code IRandom}, {@code ICraftingInfo}), over the modern objects. Members follow
 * CraftTweaker's getter names; a {@code getX()} call answers as the getter {@code x}.
 */
final class ZLive {
    private ZLive() {}

    /** {@code getImmediateSource()} → {@code immediateSource}, {@code isBurning()} stays as named. */
    static String getter(String member) {
        if (member.length() > 3 && member.startsWith("get") && Character.isUpperCase(member.charAt(3)))
            return Character.toLowerCase(member.charAt(3)) + member.substring(4);
        return member;
    }

    static Object entity(Entity e) {
        return e == null ? null : new ZLiveEntity(e);
    }

    /** IEntity, IEntityLivingBase and IPlayer over a modern entity. */
    record ZLiveEntity(Entity entity) implements ZenObject {
        @Override
        public String typeName() {
            if (entity instanceof Player) return "IPlayer";
            return entity instanceof LivingEntity ? "IEntityLivingBase" : "IEntity";
        }

        @Override
        public boolean zinstance(String type) {
            return switch (type) {
                case "IEntity" -> true;
                case "IEntityLivingBase" -> entity instanceof LivingEntity;
                case "IPlayer" -> entity instanceof Player;
                case "IEntityAnimal", "IEntityAgeable" -> entity instanceof AgeableMob;
                default -> false;
            };
        }

        @Override
        public Object zget(Z z, String member) {
            switch (member) {
                case "x", "posX" -> {
                    return entity.getX();
                }
                case "y", "posY" -> {
                    return entity.getY();
                }
                case "z", "posZ" -> {
                    return entity.getZ();
                }
                case "world" -> {
                    return new ZLiveWorld(entity.level());
                }
                case "isBurning", "burning" -> {
                    return entity.isOnFire();
                }
                case "isAlive", "alive" -> {
                    return entity.isAlive();
                }
                case "isSneaking", "sneaking" -> {
                    return entity.isShiftKeyDown();
                }
                case "isInWater", "inWater" -> {
                    return entity.isInWater();
                }
                case "isInLava", "inLava" -> {
                    return entity.isInLava();
                }
                case "onGround", "isOnGround" -> {
                    return entity.onGround();
                }
                case "isWet", "wet" -> {
                    return entity.isInWaterOrRain();
                }
                case "uuid", "UUID" -> {
                    return entity.getStringUUID();
                }
                case "displayName", "name", "customName" -> {
                    return entity.getName().getString();
                }
                case "definition" -> {
                    return new ZEntity(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
                }
                case "dimension" -> {
                    return ZLiveWorld.dimension(entity.level());
                }
                case "isChild", "child" -> {
                    if (entity instanceof LivingEntity l) return l.isBaby();
                }
                case "health" -> {
                    if (entity instanceof LivingEntity l) return l.getHealth();
                }
                case "maxHealth" -> {
                    if (entity instanceof LivingEntity l) return l.getMaxHealth();
                }
                case "isUndead", "undead" -> {
                    if (entity instanceof LivingEntity l) return l.isInvertedHealAndHarm();
                }
                case "mainHandHeldItem", "currentItem", "heldItemMainhand" -> {
                    if (entity instanceof LivingEntity l) return ZenFunctions.item(z.version(), l.getMainHandItem());
                }
                case "offHandHeldItem", "heldItemOffhand" -> {
                    if (entity instanceof LivingEntity l) return ZenFunctions.item(z.version(), l.getOffhandItem());
                }
                case "creative" -> {
                    if (entity instanceof Player p) return p.isCreative();
                }
                case "xp", "experienceLevel" -> {
                    if (entity instanceof Player p) return p.experienceLevel;
                }
                default -> {
                    return Z.NONE;
                }
            }
            return Z.NONE;
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            return args.isEmpty() ? zget(z, getter(member)) : Z.NONE;
        }

        @Override
        public Object zop(Z z, String op, Object other) {
            boolean same = Z.norm(other) instanceof ZLiveEntity o && o.entity == entity;
            return switch (op) {
                case "==" -> same;
                case "!=" -> !same;
                default -> Z.NONE;
            };
        }
    }

    /** IDamageSource over a modern damage source. */
    record ZLiveDamage(DamageSource source) implements ZenObject {
        @Override
        public String typeName() {
            return "IDamageSource";
        }

        @Override
        public Object zget(Z z, String member) {
            return switch (member) {
                case "immediateSource" -> entity(source.getDirectEntity());
                case "trueSource" -> entity(source.getEntity());
                case "damageType" -> source.getMsgId();
                case "fireDamage", "isFireDamage" -> source.is(DamageTypeTags.IS_FIRE);
                case "projectile", "isProjectile" -> source.is(DamageTypeTags.IS_PROJECTILE);
                case "explosion", "isExplosion" -> source.is(DamageTypeTags.IS_EXPLOSION);
                // 1.12 marked magic, indirect magic (potions) and thorns as magic damage
                case "magicDamage", "isMagicDamage" -> source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.THORNS);
                case "damageAbsolute", "isDamageAbsolute" -> source.is(DamageTypeTags.BYPASSES_ENCHANTMENTS);
                case "harmInCreative", "canHarmInCreative" -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
                case "difficultyScaled", "isDifficultyScaled" -> source.scalesWithDifficulty();
                case "creativePlayer", "isCreativePlayer" -> source.isCreativePlayer();
                case "hungerDamage", "hunderDamage" -> source.getFoodExhaustion();
                default -> Z.NONE;
            };
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            return args.isEmpty() ? zget(z, getter(member)) : Z.NONE;
        }
    }

    /** IWorld: what a function reads of the level. */
    record ZLiveWorld(Level level) implements ZenObject {
        static int dimension(Level level) {
            try {
                return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.dimensionId(level);
            } catch (RuntimeException | LinkageError e) {
                if (level.dimension() == Level.NETHER) return -1;
                return level.dimension() == Level.END ? 1 : 0;
            }
        }

        @Override
        public String typeName() {
            return "IWorld";
        }

        @Override
        public Object zget(Z z, String member) {
            return switch (member) {
                case "random" -> new ZLiveRandom(level.getRandom());
                case "dimension", "dimensionID" -> dimension(level);
                case "remote", "isRemote" -> level.isClientSide();
                case "time", "worldTime" -> level.getDayTime();
                case "totalTime", "totalWorldTime" -> level.getGameTime();
                case "raining", "isRaining" -> level.isRaining();
                case "thundering", "isThundering" -> level.isThundering();
                case "dayTime", "isDayTime" -> level.isBrightOutside();
                default -> Z.NONE;
            };
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            return args.isEmpty() ? zget(z, getter(member)) : Z.NONE;
        }
    }

    /** IRandom, as CraftTweaker's MCRandom: the bounded forms are Minecraft's own (both ends of an int range included). */
    record ZLiveRandom(RandomSource random) implements ZenObject {
        @Override
        public String typeName() {
            return "IRandom";
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            int n = args.size();
            return switch (member) {
                case "nextInt" -> n == 0 ? random.nextInt() : n == 1 ? random.nextInt(Z.toInt(args.get(0)))
                        : Mth.nextInt(random, Z.toInt(args.get(0)), Z.toInt(args.get(1)));
                case "nextFloat" -> n < 2 ? random.nextFloat()
                        : Mth.nextFloat(random, (float) Z.toDouble(args.get(0)), (float) Z.toDouble(args.get(1)));
                case "nextDouble" -> n < 2 ? random.nextDouble() : Mth.nextDouble(random, Z.toDouble(args.get(0)), Z.toDouble(args.get(1)));
                case "nextBoolean" -> random.nextBoolean();
                default -> Z.NONE;
            };
        }
    }

    /** ICraftingInfo: who crafts, where. */
    record ZCraftingInfo(Player player, Level level) implements ZenObject {
        @Override
        public String typeName() {
            return "ICraftingInfo";
        }

        @Override
        public Object zget(Z z, String member) {
            return switch (member) {
                case "player" -> entity(player);
                case "world" -> level == null ? null : new ZLiveWorld(level);
                case "dimensionID", "dimension" -> level == null ? 0 : ZLiveWorld.dimension(level);
                default -> Z.NONE;
            };
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            return args.isEmpty() ? zget(z, getter(member)) : Z.NONE;
        }
    }
}
