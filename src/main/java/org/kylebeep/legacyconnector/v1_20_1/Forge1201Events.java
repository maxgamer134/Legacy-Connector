package org.kylebeep.legacyconnector.v1_20_1;

import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingEvent$LivingTickEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LootingLevelEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.ShieldBlockEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Semantic adapters for Forge 1.20.1 events that NeoForge 1.21.1 renamed, split or removed: the old event is posted on the NeoForge bus (where the translated
 * mods listen) from the event that replaces it, and the outcome (cancelled, changed amount, result) is applied to the new event.
 * <ul>
 *   <li>{@code LivingAttackEvent} at the start of {@code hurt}, where Forge had it ({@code LivingAttackEvent1201Mixin} and the two for players);</li>
 *   <li>{@code LivingHurtEvent} at the start of {@code actuallyHurt}, before armor ({@code LivingEntityHurtEvents1201Mixin} and the one for players);</li>
 *   <li>{@code LivingDamageEvent} in the same method, after armor and absorption (the same mixins);</li>
 *   <li>{@code LivingSetAttackTargetEvent} (removed) from {@code LivingChangeTargetEvent};</li>
 *   <li>{@code LivingTickEvent} from {@code EntityTickEvent.Pre}; {@code ShieldBlockEvent} from {@code LivingShieldBlockEvent};</li>
 *   <li>{@code EntityItemPickupEvent}, {@code PlayerEvent.ItemPickupEvent} and {@code BonemealEvent}: {@link PlayerItemEvents1201}; {@code PlayerSleepInBedEvent} from {@code CanPlayerSleepEvent};</li>
 *   <li>{@code PlayerEvent.LoadFromFile} from NeoForge's, and for a player without a file from {@code PlayerDataStorageNewPlayerMixin};</li>
 *   <li>{@code EntityEvent.EyeHeight} from {@code EntityEvent.Size} (the eye height is part of the dimensions now);</li>
 *   <li>{@code PotionColorCalculationEvent} from {@code EffectParticleModificationEvent} (per effect instead of per entity);</li>
 *   <li>the result (ALLOW/DENY/DEFAULT) a mod set with Forge's {@code Event.setResult} on {@code CropGrowEvent.Pre} and {@code CreateFluidSourceEvent}
 *   (classes renamed by {@code forge-curated-renames.tsv}) becomes the NeoForge result of the same event (a LOWEST listener, after the mods').</li>
 * </ul>
 */
final class Forge1201Events {
    private Forge1201Events() {
    }

    static void init() {
        // Legacy slot-only and stack-sensitive attribute overrides replace the prototype's modifiers before other event listeners run.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_20_1.migrate.OverrideHooks1201::onItemAttributes);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, org.kylebeep.legacyconnector.v1_20_1.migrate.AttributeSlots1201::postForge);
        Looting.register();
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_20_1.migrate.EntityTickSwitch1201::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Events::onEntityTick);
        // riders, players too, are ticked without that event
        org.kylebeep.legacyconnector.core.PassengerTicks.add(rider -> rider instanceof LivingEntity living
                && NeoForge.EVENT_BUS.post(new LivingEvent$LivingTickEvent(living)).isCanceled());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Events::onShieldBlock);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerItemEvents1201::onPickup);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerItemEvents1201::onPickedUp);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerItemEvents1201::onBonemeal);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerFileEvents1201::onLoad);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Events::onCanSleep);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Events::onSleepingTime);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Forge1201Events::onEntitySize);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Events::onEffectParticles);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, Forge1201Events::onChangeTarget);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, org.kylebeep.legacyconnector.core.LegacyKnockback::onKnockBack);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Forge1201Events::onCropGrowPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Forge1201Events::onCreateFluidSource);
        // Forge's MobSpawnEvent.AllowDespawn, asked where NeoForge asks MobDespawnEvent (Mob.checkDespawn)
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Events::onDespawn);
        // burn times of 1.20.1 library items whose 1.21.1 class lost the field (handed over by the loader, lib-calls.tsv): the item's own value comes first
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFuel1201::onBurnTime);
        // @HasResult events whose NeoForge counterpart has its own result enum: the mods' Event.setResult is applied after their handlers
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck e) -> NativeResults1201.apply(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobSpawnEvent.SpawnPlacementCheck e) -> NativeResults1201.apply(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobDespawnEvent e) -> NativeResults1201.apply(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable e) -> NativeResults1201.apply(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.player.PlayerSpawnPhantomsEvent e) -> NativeResults1201.apply(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.player.CriticalHitEvent e) -> NativeResults1201.apply(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.EntityMobGriefingEvent e) -> NativeResults1201.apply(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Forge1201Events::onGrowFeature);
    }

    private static final ThreadLocal<Boolean> IN_SET_TARGET = new ThreadLocal<>();

    /**
     * {@code LivingSetAttackTargetEvent} from {@code LivingChangeTargetEvent} (not when a mod cancelled the change). Forge posted it after the target was set,
     * and handlers that refuse a target call {@code mob.setTarget(null)}: here the event comes before the field is written, so a target the handlers set
     * becomes the one this change sets. Their own {@code setTarget} does not post the event again.
     */
    private static void onChangeTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) {
        if (e.isCanceled() || IN_SET_TARGET.get() != null) return;
        LivingEntity entity = e.getEntity();
        net.minecraft.world.entity.Mob mob = entity instanceof net.minecraft.world.entity.Mob m
                && e.getTargetType() == net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent.LivingTargetType.MOB_TARGET ? m : null;
        LivingEntity before = mob == null ? null : mob.getTarget();
        IN_SET_TARGET.set(Boolean.TRUE);
        try {
            NeoForge.EVENT_BUS.post(new legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent(entity,
                    e.getNewAboutToBeSetTarget(), e.getTargetType()));
        } finally {
            IN_SET_TARGET.remove();
        }
        if (mob != null && mob.getTarget() != before) e.setNewAboutToBeSetTarget(mob.getTarget());
    }

    /**
     * Forge's {@code LootingLevelEvent} from NeoForge's {@code EnchantedEntityLootEvent}, which NeoForge 21.1 has since build 21.1.263 (earlier builds
     * have no hook for the looting level of a kill). Its own class, so that only {@link Listener} names the event: an older build does not load it, and
     * the layer's own hooks ask the legacy listeners there ({@link LootingLevels1201}).
     */
    static final class Looting {
        static final String EVENT = "net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent";

        static void register() {
            if (!available(EVENT)) {
                LootingLevels1201.activate(Looting::ask);
                org.slf4j.LoggerFactory.getLogger("LegacyConnector").info(
                        "This NeoForge build has no {} (added in 21.1.263): the layer's own hooks ask 1.20.1 mods' LootingLevelEvent listeners.", EVENT);
                return;
            }
            Listener.register();
        }

        static boolean available(String className) {
            try {
                Class.forName(className, false, Forge1201Events.class.getClassLoader());
                return true;
            } catch (ClassNotFoundException | LinkageError e) {
                return false;
            }
        }

        /** The looting level after the legacy listeners. */
        static int ask(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.damagesource.DamageSource source, int level) {
            LootingLevelEvent legacy = new LootingLevelEvent(victim, source, level);
            NeoForge.EVENT_BUS.post(legacy);
            return Math.max(0, legacy.getLootingLevel());
        }

        /** Loaded only when the event exists. */
        static final class Listener {
            static void register() {
                NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Listener::onLooting);
            }

            private static void onLooting(net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent e) {
                if (!e.getEnchantment().is(net.minecraft.world.item.enchantment.Enchantments.LOOTING)) return;
                e.setEnchantmentLevel(ask(e.getEntity(), e.getDamageSource(), e.getEnchantmentLevel()));
            }
        }
    }

    private static void onEntityTick(EntityTickEvent.Pre e) {
        if (!(e.getEntity() instanceof LivingEntity living)) return;
        if (NeoForge.EVENT_BUS.post(new LivingEvent$LivingTickEvent(living)).isCanceled()) e.setCanceled(true);
    }

    /** NeoForge posts its event for every hit, Forge only when a shield takes it. The shield wears by the whole hit, however much of it a mod lets through. */
    static void onShieldBlock(LivingShieldBlockEvent e) {
        if (!e.getBlocked()) return;
        float wear = e.shieldDamage();
        ShieldBlockEvent old = new ShieldBlockEvent(e.getEntity(), e.getDamageSource(), e.getBlockedDamage());
        NeoForge.EVENT_BUS.post(old);
        if (old.isCanceled()) {
            e.setBlocked(false);
            return;
        }
        if (old.getBlockedDamage() != old.getOriginalBlockedDamage()) {
            e.setBlockedDamage(old.getBlockedDamage());
            e.setShieldDamage(wear);
        }
        if (!old.shieldTakesDamage()) e.setShieldDamage(0);
    }

    /**
     * Forge 1.20.1's {@code AllowDespawn}, posted where Forge's {@code Mob.checkDespawn} patch posted it: after the peaceful removal and only for a mob that is
     * neither persistence-required nor kept by its own rule ({@link NativeResults1201#forgeAskedAbout}). NeoForge posts {@code MobDespawnEvent} before
     * those checks, for every mob.
     */
    private static void onDespawn(net.neoforged.neoforge.event.entity.living.MobDespawnEvent e) {
        if (!NativeResults1201.forgeAskedAbout(e.getEntity())) return;
        var old = new legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.MobSpawnEvent$AllowDespawn(e.getEntity(), e.getLevel());
        NeoForge.EVENT_BUS.post(old);
        Event$Result result = legacyconnector.v1_20_1.ForgeApi1201.eventGetResult(old);
        if (result == Event$Result.ALLOW) e.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.ALLOW);
        else if (result == Event$Result.DENY) e.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.DENY);
    }

    /** Forge's {@code SaplingGrowTreeEvent} from {@code BlockGrowFeatureEvent}, posted at the same places: DENY stops the growth, another feature takes its place. */
    static void onGrowFeature(net.neoforged.neoforge.event.level.BlockGrowFeatureEvent e) {
        var feature = e.getFeature();
        var old = new legacyconnector.v1_20_1.net.minecraftforge.event.level.SaplingGrowTreeEvent(e.getLevel(), e.getRandom(), e.getPos(), feature);
        NeoForge.EVENT_BUS.post(old);
        if (old.getFeature() != feature) e.setFeature(old.getFeature());
        if (legacyconnector.v1_20_1.ForgeApi1201.eventGetResult(old) == Event$Result.DENY) e.setCanceled(true);
    }

    /**
     * Lying down. Forge asked {@code PlayerSleepInBedEvent} before the game's rules, and {@code SleepingTimeCheckEvent} in place of the rule "not by day",
     * which stands after the dimension, the distance and the blocked bed and before the monsters. NeoForge asks once, after all of them.
     */
    private static void onCanSleep(CanPlayerSleepEvent e) {
        PlayerSleepInBedEvent old = new PlayerSleepInBedEvent(e.getEntity(), e.getPos());
        NeoForge.EVENT_BUS.post(old);
        if (old.getResultStatus() != null) {
            e.setProblem(old.getResultStatus());
            return;
        }
        var problem = e.getProblem();
        if (!reachesTimeRule(problem)) return;
        var time = new legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent(e.getEntity(), java.util.Optional.of(e.getPos()));
        NeoForge.EVENT_BUS.post(time);
        e.setProblem(afterTimeRule(problem, time.getResult(), () -> !e.getEntity().isCreative() && monstersNear(e.getEntity(), e.getPos())));
    }

    /** Whether the game got as far as the time of day with this answer. */
    static boolean reachesTimeRule(net.minecraft.world.entity.player.Player.BedSleepingProblem problem) {
        return problem == null || problem == net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_NOW
                || problem == net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_SAFE;
    }

    /** The game's answer with a mod's say in the time: DENY is "not now", ALLOW lifts "not now" and leaves the monsters. */
    static net.minecraft.world.entity.player.Player.BedSleepingProblem afterTimeRule(net.minecraft.world.entity.player.Player.BedSleepingProblem problem,
            Event$Result time, java.util.function.BooleanSupplier monsters) {
        if (time == Event$Result.DENY) return net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_NOW;
        if (time != Event$Result.ALLOW || problem != net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_NOW) return problem;
        return monsters.getAsBoolean() ? net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_SAFE : null;
    }

    /** The game's own look for monsters ({@code ServerPlayer.startSleepInBed}, 1.16.5 to 1.21.1). */
    private static boolean monstersNear(net.minecraft.server.level.ServerPlayer player, net.minecraft.core.BlockPos bed) {
        var at = net.minecraft.world.phys.Vec3.atBottomCenterOf(bed);
        var around = new net.minecraft.world.phys.AABB(at.x() - 8, at.y() - 5, at.z() - 8, at.x() + 8, at.y() + 5, at.z() + 8);
        return !player.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, around, m -> m.isPreventingPlayerRest(player)).isEmpty();
    }

    private static void onSleepingTime(net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent e) {
        var sleepPos = e.getEntity().getSleepingPos();
        if (sleepPos.isPresent()) {
            var location = new legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.SleepingLocationCheckEvent(e.getEntity(), sleepPos.get());
            NeoForge.EVENT_BUS.post(location);
            if (location.getResult() == Event$Result.ALLOW) e.setContinueSleeping(true);
            else if (location.getResult() == Event$Result.DENY) e.setContinueSleeping(false);
        }
        if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player player)) return;
        legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent old =
                new legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent(player, player.getSleepingPos());
        NeoForge.EVENT_BUS.post(old);
        if (old.getResult() == Event$Result.ALLOW) e.setContinueSleeping(true);
        else if (old.getResult() == Event$Result.DENY) e.setContinueSleeping(false);
    }

    private static void onEntitySize(net.neoforged.neoforge.event.entity.EntityEvent.Size e) {
        net.minecraft.world.entity.EntityDimensions size = e.getNewSize();
        if (size == null) return;
        legacyconnector.v1_20_1.net.minecraftforge.event.entity.EntityEvent$EyeHeight eye =
                new legacyconnector.v1_20_1.net.minecraftforge.event.entity.EntityEvent$EyeHeight(e.getEntity(), e.getPose(), size, size.eyeHeight());
        NeoForge.EVENT_BUS.post(eye);
        if (eye.getNewHeight() != eye.getOldHeight()) e.setNewSize(size.withEyeHeight(eye.getNewHeight()));
    }

    /** 1.21.1 asks per effect (particle options + visibility); 1.20.1 asked per entity (one blended colour). The old event gets the one effect and its colour. */
    private static void onEffectParticles(net.neoforged.neoforge.event.entity.living.EffectParticleModificationEvent e) {
        var options = e.getParticleOptions();
        if (!(options instanceof net.minecraft.core.particles.ColorParticleOption color)) return;
        int rgb = (Math.round(color.getRed() * 255.0F) << 16) | (Math.round(color.getGreen() * 255.0F) << 8) | Math.round(color.getBlue() * 255.0F);
        var old = new legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.PotionColorCalculationEvent(
                e.getEntity(), rgb, !e.isVisible(), java.util.List.of(e.getEffect()));
        NeoForge.EVENT_BUS.post(old);
        if (old.getColor() != rgb) e.setParticleOptions(net.minecraft.core.particles.ColorParticleOption.create(color.getType(), 0xFF000000 | old.getColor()));
        if (old.areParticlesHidden() == e.isVisible()) e.setVisible(!old.areParticlesHidden());
    }

    private static void onCropGrowPre(CropGrowEvent.Pre e) {
        Event$Result result = legacyconnector.v1_20_1.ForgeApi1201.eventGetResult(e);
        if (result == Event$Result.ALLOW) e.setResult(CropGrowEvent.Pre.Result.GROW);
        else if (result == Event$Result.DENY) e.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
    }

    private static void onCreateFluidSource(CreateFluidSourceEvent e) {
        Event$Result result = legacyconnector.v1_20_1.ForgeApi1201.eventGetResult(e);
        if (result == Event$Result.ALLOW) e.setCanConvert(true);
        else if (result == Event$Result.DENY) e.setCanConvert(false);
    }
}
