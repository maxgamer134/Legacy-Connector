package org.kylebeep.legacyconnector.v1_20_1;

import java.lang.reflect.Method;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Asks the 1.20.1 query methods that {@code LegacyQueryMethodsMixin} put back on {@code EnchantmentHelper} where 1.20.1 asked them, so that mods' injections
 * into them act again: {@code getFireAspect} after a living attacker's melee hit lands (1.20.1's {@code Player.attack} / {@code Mob.doHurtTarget}: the target
 * burns {@code level * 4} seconds). The method itself answers 0, so without such an injection nothing changes. {@code hasAquaAffinity} is asked by
 * {@code Player.getDigSpeed} underwater ({@code PlayerAquaAffinityLegacy1201Mixin}); {@code ServerPlayer.createEndPlatform} by the End portal
 * ({@code EndPortalBlockEndPlatformLegacy1201Mixin}); {@code LivingEntity.getMobType} by the heal/harm and effect checks
 * ({@code LivingEntityMobTypeLegacy1201Mixin}), Smite and Bane of Arthropods ({@code EntityPredicateLegacyMobType1201Mixin}) and
 * {@code MiscCompat.getMobType}.
 */
public final class LegacyQueries1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static Method fireAspect;
    private static Method aquaAffinity;
    private static boolean aquaFailed;
    private static Method endPlatform;
    private static boolean endPlatformFailed;
    private static Method mobType;
    private static boolean mobTypeFailed;
    private static boolean failed;

    private LegacyQueries1201() {
    }

    public static void enable(IEventBus bus) {
        bus.addListener(LegacyQueries1201::onDamaged);
    }

    private static void onDamaged(LivingDamageEvent.Post event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker || source.is(DamageTypeTags.IS_PROJECTILE)) return;
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK) && !source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)) return;
        int level = fireAspect(attacker);
        if (level > 0) event.getEntity().igniteForSeconds(level * 4);
    }

    private static volatile Method upgradeHover;
    private static volatile boolean upgradeHoverFailed;

    /** 1.20.1's {@code ArmorTrim.appendUpgradeHoverText(stack, registryAccess, lines)}: what mods' injections into it add (nothing when absent or failing). */
    public static void upgradeHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.core.RegistryAccess access, java.util.List<net.minecraft.network.chat.Component> lines) {
        if (upgradeHoverFailed) return;
        Method m = upgradeHover;
        try {
            if (m == null) {
                m = net.minecraft.world.item.equipment.trim.ArmorTrim.class.getDeclaredMethod("appendUpgradeHoverText", net.minecraft.world.item.ItemStack.class,
                        net.minecraft.core.RegistryAccess.class, java.util.List.class);
                m.setAccessible(true);
                upgradeHover = m;
            }
            m.invoke(null, stack, access, lines);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("1.20.1 ArmorTrim.appendUpgradeHoverText failed (reported once): {}", e.toString());
            upgradeHoverFailed = true;
        }
    }

    /** 1.20.1's {@code EnchantmentHelper.getFireAspect(attacker)} as mods' injections answer it (0 without one, or when the method is absent). */
    public static int fireAspect(LivingEntity attacker) {
        Method m = method();
        if (m == null) return 0;
        try {
            return (int) m.invoke(null, attacker);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!failed) LOG.warn("1.20.1 EnchantmentHelper.getFireAspect failed (reported once): {}", e.toString());
            failed = true;
            return 0;
        }
    }

    /** 1.20.1's {@code EnchantmentHelper.hasAquaAffinity(entity)} as mods' injections answer it (false when the method is absent or fails). */
    public static boolean aquaAffinity(LivingEntity entity) {
        Method m = aquaMethod();
        if (m == null) return false;
        try {
            return (boolean) m.invoke(null, entity);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!aquaFailed) LOG.warn("1.20.1 EnchantmentHelper.hasAquaAffinity failed (reported once): {}", e.toString());
            aquaFailed = true;
            aquaAffinity = null;
            return false;
        }
    }

    private static synchronized Method aquaMethod() {
        if (aquaAffinity != null || aquaFailed) return aquaAffinity;
        try {
            Method m = EnchantmentHelper.class.getDeclaredMethod("hasAquaAffinity", LivingEntity.class);
            m.setAccessible(true);
            aquaAffinity = m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            aquaFailed = true;
        }
        return aquaAffinity;
    }

    /**
     * 1.20.1's {@code ServerPlayer.createEndPlatform(level, spawn)} with mods' injections (the put-back method builds 1.21.1's platform). False when the
     * method is absent or fails: the caller builds 1.21.1's platform itself.
     */
    public static boolean endPlatform(ServerPlayer player, ServerLevel level, BlockPos spawn) {
        Method m = endPlatformMethod();
        if (m == null) return false;
        try {
            m.invoke(player, level, spawn);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!endPlatformFailed) LOG.warn("1.20.1 ServerPlayer.createEndPlatform failed (reported once): {}", e.toString());
            endPlatformFailed = true;
            endPlatform = null;
            return false;
        }
    }

    private static synchronized Method endPlatformMethod() {
        if (endPlatform != null || endPlatformFailed) return endPlatform;
        try {
            Method m = ServerPlayer.class.getDeclaredMethod("createEndPlatform", ServerLevel.class, BlockPos.class);
            m.setAccessible(true);
            endPlatform = m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            endPlatformFailed = true;
        }
        return endPlatform;
    }

    private static Method gatewayTeleport;
    private static boolean gatewayTeleportFailed;

    /**
     * 1.20.1's {@code TheEndGatewayBlockEntity.teleportEntity(level, pos, state, entity, gateway)} with mods' injections, run as the entity passes the
     * gateway (the put-back method does nothing itself: 1.21.1 moves the entity through the transition the gateway answers). False when the method is
     * absent or fails.
     */
    public static boolean gatewayTeleport(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.entity.Entity entity, net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
        Method m = gatewayTeleportMethod();
        if (m == null) return false;
        try {
            m.invoke(null, level, pos, state, entity, gateway);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!gatewayTeleportFailed) LOG.warn("1.20.1 TheEndGatewayBlockEntity.teleportEntity failed (reported once): {}", e.toString());
            gatewayTeleportFailed = true;
            gatewayTeleport = null;
            return false;
        }
    }

    private static synchronized Method gatewayTeleportMethod() {
        if (gatewayTeleport != null || gatewayTeleportFailed) return gatewayTeleport;
        try {
            Method m = net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity.class.getDeclaredMethod("teleportEntity", net.minecraft.world.level.Level.class,
                    BlockPos.class, net.minecraft.world.level.block.state.BlockState.class, net.minecraft.world.entity.Entity.class,
                    net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity.class);
            m.setAccessible(true);
            gatewayTeleport = m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            gatewayTeleportFailed = true;
        }
        return gatewayTeleport;
    }

    /** 1.20.1's {@code LivingEntity.getMobType()} as mods' injections answer it; null when the method is absent or fails (the caller uses the tags). */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMobType mobType(LivingEntity entity) {
        Method m = mobTypeMethod();
        if (m == null) return null;
        try {
            return (org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMobType) m.invoke(entity);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!mobTypeFailed) LOG.warn("1.20.1 LivingEntity.getMobType failed (reported once): {}", e.toString());
            mobTypeFailed = true;
            mobType = null;
            return null;
        }
    }

    /** True when 1.20.1's {@code getMobType()} answers undead ({@link #legacyMobType}). */
    public static boolean legacyUndead(LivingEntity entity) {
        return legacyMobType(entity) == org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMobType.UNDEAD;
    }

    /**
     * 1.20.1's {@code getMobType()} of an entity: its class's own override, a mod's injection into the put-back method, the game's class it extends, or the tags.
     * The game asked it wherever 1.21.1 asks an entity type tag a legacy mod's mob cannot be in (Smite, the wither's friends, ...).
     */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMobType legacyMobType(LivingEntity entity) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.getMobType(entity);
    }

    private static Method exitPortal;
    private static boolean exitPortalFailed;

    /**
     * 1.20.1's {@code ServerPlayer.getExitPortal(level, exitPos, isNether, border)} as mods' injections answer it ({@code ServerPlayerExitPortalLegacy1201Mixin}):
     * the corner of the portal it answers, or null (no answer, or the method is absent or fails). 1.20.1 asked it while the player was still inside the portal;
     * 1.21.1 has already cleared that when it looks for the exit, so the player's portal process counts as inside for the call.
     */
    @SuppressWarnings("unchecked")
    public static BlockPos exitPortal(ServerPlayer player, ServerLevel level, BlockPos exitPos, boolean isNether, net.minecraft.world.level.border.WorldBorder border) {
        Method m;
        synchronized (LegacyQueries1201.class) {
            if (exitPortal == null && !exitPortalFailed) {
                try {
                    Method g = ServerPlayer.class.getDeclaredMethod("getExitPortal", ServerLevel.class, BlockPos.class, boolean.class,
                            net.minecraft.world.level.border.WorldBorder.class);
                    g.setAccessible(true);
                    exitPortal = g;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    exitPortalFailed = true;
                }
            }
            m = exitPortal;
        }
        if (m == null) return null;
        net.minecraft.world.entity.PortalProcessor process = player.portalProcess;
        boolean inside = process != null && process.isInsidePortalThisTick();
        if (process != null) process.setAsInsidePortalThisTick(true);
        try {
            Object r = m.invoke(player, level, exitPos, isNether, border);
            return r instanceof java.util.Optional<?> o && o.orElse(null) instanceof net.minecraft.util.BlockUtil.FoundRectangle rect ? rect.minCorner : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        } finally {
            if (process != null) process.setAsInsidePortalThisTick(inside);
        }
    }

    private static Method ingredientSerializer;
    private static boolean ingredientSerializerFailed;

    /**
     * Forge 1.20.1's {@code Ingredient.getSerializer()} as mods' injections answer it ({@code IngredientSerializerLegacy1201Mixin}; without one the
     * vanilla serializer); null when the method is absent or fails.
     */
    public static Object ingredientSerializer(net.minecraft.world.item.crafting.Ingredient ingredient) {
        Method m;
        synchronized (LegacyQueries1201.class) {
            if (ingredientSerializer == null && !ingredientSerializerFailed) {
                try {
                    Method g = net.minecraft.world.item.crafting.Ingredient.class.getDeclaredMethod("getSerializer");
                    g.setAccessible(true);
                    ingredientSerializer = g;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    ingredientSerializerFailed = true;
                }
            }
            m = ingredientSerializer;
        }
        if (m == null) return null;
        try {
            return m.invoke(ingredient);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static synchronized Method mobTypeMethod() {
        if (mobType != null || mobTypeFailed) return mobType;
        try {
            Method m = LivingEntity.class.getDeclaredMethod("getMobType");
            m.setAccessible(true);
            mobType = m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            mobTypeFailed = true;
        }
        return mobType;
    }

    private static synchronized Method method() {
        if (fireAspect != null || failed) return fireAspect;
        try {
            Method m = EnchantmentHelper.class.getDeclaredMethod("getFireAspect", LivingEntity.class);
            m.setAccessible(true);
            fireAspect = m;
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
        }
        return fireAspect;
    }
}
