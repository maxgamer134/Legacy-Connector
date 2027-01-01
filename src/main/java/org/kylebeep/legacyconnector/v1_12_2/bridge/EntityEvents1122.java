package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.12.2 entity, player and block events that Forge posted from the game's own code: item use, mounting, attacks, targets, knockback,
 * mobs breaking blocks, crop growth, pickups, healing, ender teleports, equipment changes, experience drops, lightning, broken items and
 * experience orbs. Each is posted from its NeoForge counterpart, only while a legacy handler listens, and what the handler changes or cancels
 * goes back into the modern event.
 */
public final class EntityEvents1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Events");
    private static final java.util.Map<Class<?>, Long> LAST_WARNING = new java.util.concurrent.ConcurrentHashMap<>();
    /** Set while the modern target event is fired for a change the legacy handlers were already told of ({@link #mcc$targetTold}). */
    private static final ThreadLocal<Boolean> IN_TARGET = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static boolean registered;

    /** Runs what fires the modern target event for a change the legacy handlers were already told of. */
    public static void mcc$targetTold(Runnable modern) {
        boolean before = IN_TARGET.get();
        IN_TARGET.set(Boolean.TRUE);
        try {
            modern.run();
        } finally {
            IN_TARGET.set(before);
        }
    }

    static boolean mcc$targetWasTold() {
        return IN_TARGET.get();
    }

    private EntityEvents1122() {}

    private static boolean wants(Class<? extends Event> type) {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(type);
    }

    /** Posts the event; true when it was canceled. A failing handler is logged (once a minute per type) instead of breaking the modern code. */
    private static boolean post(Event event) {
        try {
            return MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            long now = System.currentTimeMillis();
            Long last = LAST_WARNING.get(event.getClass());
            if (last == null || now - last > 60_000L) {
                LAST_WARNING.put(event.getClass(), now);
                LOG.warn("A 1.12.2 {} handler failed (repeats are logged once a minute): {}", event.getClass().getSimpleName(), e.toString(), e);
            }
            return false;
        }
    }

    private static Entity entity(net.minecraft.world.entity.Entity e) {
        return e == null ? null : EntityBridge1122.wrap(e);
    }

    private static EntityLivingBase living(net.minecraft.world.entity.Entity e) {
        return entity(e) instanceof EntityLivingBase l ? l : null;
    }

    private static EntityPlayer player(net.minecraft.world.entity.Entity e) {
        return entity(e) instanceof EntityPlayer p ? p : null;
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack(net.minecraft.world.item.ItemStack s) {
        return Stacks1122.fromModern(s == null ? net.minecraft.world.item.ItemStack.EMPTY : s);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos(net.minecraft.core.BlockPos p) {
        return new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY(), p.getZ());
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.World world(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof net.minecraft.world.level.Level l ? WorldBridge1122.wrap(l) : WorldBridge1122.wrap(level);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand(net.minecraft.world.InteractionHand h) {
        return h == null ? null : legacyconnector.v1_12_2.net.minecraft.util.EnumHand.mcc$of(h);
    }

    public static synchronized void register(IEventBus bus) {
        if (registered) return;
        registered = true;
        registerUse(bus);
        registerCombat(bus);
        registerWorld(bus);
        registerPlayer(bus);
        registerWorldListeners(bus);
    }

    // ------------------------------------------------------------------ world listeners

    private static void registerWorldListeners(IEventBus bus) {
        // 1.12.2's World.onEntityAdded / onEntityRemoved told every IWorldEventListener of the world
        bus.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) -> {
            if (e.isCanceled() || !legacyconnector.v1_12_2.net.minecraft.world.World.mcc$anyListener) return;
            Entity entity = entity(e.getEntity());
            var world = WorldBridge1122.wrap(e.getLevel());
            if (entity == null || world == null || world.mcc$listeners().isEmpty()) return;
            try {
                world.onEntityAdded(entity);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("A 1.12.2 world listener failed on an entity joining: {}", ex.toString());
            }
        });
        bus.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> {
            if (!legacyconnector.v1_12_2.net.minecraft.world.World.mcc$anyListener) return;
            Entity entity = entity(e.getEntity());
            var world = WorldBridge1122.wrap(e.getLevel());
            if (entity == null || world == null || world.mcc$listeners().isEmpty()) return;
            try {
                world.onEntityRemoved(entity);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("A 1.12.2 world listener failed on an entity leaving: {}", ex.toString());
            }
        });
    }

    // ------------------------------------------------------------------ item use

    private static void registerUse(IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Start.class) || !(living(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
            var use = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Start(player, stack(e.getItem()), e.getDuration());
            if (org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.mcc$post(player.mcc$player(), org.kylebeep.legacyconnector.core.ActingHand.using(player.mcc$player(), e.getItem()), use)) e.setCanceled(true);
            else e.setDuration(use.duration);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start e) -> {
            var type = legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start.class;
            if (!wants(type) || living(e.getEntity()) == null) return;
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start(living(e.getEntity()), stack(e.getItem()), e.getDuration());
            if (post(legacy)) e.setCanceled(true);
            else e.setDuration(legacy.getDuration());
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Tick.class) || !(living(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
            var use = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Tick(player, stack(e.getItem()), e.getDuration());
            if (org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.mcc$post(player.mcc$player(), org.kylebeep.legacyconnector.core.ActingHand.using(player.mcc$player(), e.getItem()), use)) e.setCanceled(true);
            else e.setDuration(use.duration);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick e) -> {
            var type = legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Tick.class;
            if (!wants(type) || living(e.getEntity()) == null) return;
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Tick(living(e.getEntity()), stack(e.getItem()), e.getDuration());
            if (post(legacy)) e.setCanceled(true);
            else e.setDuration(legacy.getDuration());
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Stop.class) || !(living(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
            var use = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Stop(player, stack(e.getItem()), e.getDuration());
            if (org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.mcc$post(player.mcc$player(), org.kylebeep.legacyconnector.core.ActingHand.using(player.mcc$player(), e.getItem()), use)) e.setCanceled(true);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop e) -> {
            var type = legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Stop.class;
            if (!wants(type) || living(e.getEntity()) == null) return;
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Stop(living(e.getEntity()), stack(e.getItem()), e.getDuration());
            if (post(legacy)) e.setCanceled(true);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish.class) || !(living(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return;
            var result = stack(e.getResultStack());
            var use = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish(player, stack(e.getItem()), e.getDuration(), result);
            org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.mcc$post(player.mcc$player(), org.kylebeep.legacyconnector.core.ActingHand.using(player.mcc$player(), e.getItem()), use);
            if (use.result != result) e.setResultStack(Stacks1122.toModern(use.result));
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish e) -> {
            var type = legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish.class;
            if (!wants(type) || living(e.getEntity()) == null) return;
            var result = stack(e.getResultStack());
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish(living(e.getEntity()), stack(e.getItem()), e.getDuration(), result);
            post(legacy);
            var after = legacy.getResultStack();
            if (after != result) e.setResultStack(Stacks1122.toModern(after));
        });
    }

    // ------------------------------------------------------------------ mounting, attacks, targets, knockback

    private static void registerCombat(IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.event.entity.EntityMountEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityMountEvent.class)) return;
            Entity rider = entity(e.getEntityMounting());
            Entity mount = entity(e.getEntityBeingMounted());
            if (rider == null || mount == null) return;
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityMountEvent(rider, mount, world(e.getLevel()), e.isMounting()))) e.setCanceled(true);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.player.AttackEntityEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AttackEntityEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            Entity target = entity(e.getTarget());
            if (p == null || target == null) return;
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AttackEntityEvent(p, target))) e.setCanceled(true);
        });
        // 1.12.2 posted it after the target was set; a handler that wants no target sets it again (setAttackTarget(null)), which is what goes through here
        bus.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) -> {
            if (e.isCanceled() || mcc$targetWasTold() || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent.class)) return;
            EntityLivingBase mob = living(e.getEntity());
            if (mob == null) return;
            var target = living(e.getNewAboutToBeSetTarget());
            org.kylebeep.legacyconnector.core.AttackTargets.tell(e, () -> post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent(mob, target)));
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingKnockBackEvent.class)) return;
            EntityLivingBase target = living(e.getEntity());
            if (target == null) return;
            var attacker = EntityLivingBase.mcc$knocker(target, () -> entity(e.getEntity().getLastAttacker()));
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingKnockBackEvent(target, attacker, e.getStrength(), e.getRatioX(), e.getRatioZ());
            if (post(legacy)) {
                e.setCanceled(true);
                return;
            }
            e.setStrength(legacy.getStrength());
            e.setRatioX(legacy.getRatioX());
            e.setRatioZ(legacy.getRatioZ());
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingHealEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingHealEvent.class)) return;
            EntityLivingBase entity = living(e.getEntity());
            if (entity == null) return;
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingHealEvent(entity, e.getAmount());
            if (post(legacy)) e.setCanceled(true);
            else e.setAmount(legacy.getAmount());
        });
        bus.addListener((net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity e) -> enderTeleport(e, e.getEntityLiving(), 0.0F));
        bus.addListener((net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderPearl e) -> enderTeleport(e, e.getPlayer(), e.getAttackDamage()));
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent.class)) return;
            EntityLivingBase entity = living(e.getEntity());
            var slot = equipmentSlot(e.getSlot());
            if (entity == null || slot == null) return;
            post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent(entity, slot, stack(e.getFrom()), stack(e.getTo())));
        });
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingExperienceDropEvent.class)) return;
            EntityLivingBase entity = living(e.getEntity());
            if (entity == null) return;
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingExperienceDropEvent(entity, player(e.getAttackingPlayer()), e.getOriginalExperience());
            legacy.setDroppedExperience(e.getDroppedExperience());
            if (post(legacy)) e.setCanceled(true);
            else e.setDroppedExperience(legacy.getDroppedExperience());
        });
        bus.addListener((net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityStruckByLightningEvent.class)) return;
            Entity entity = entity(e.getEntity());
            if (entity == null || !(entity(e.getLightning()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt)) return;
            boolean goneBefore = e.getEntity().isRemoved();
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityStruckByLightningEvent(entity, bolt)) || org.kylebeep.legacyconnector.core.StruckByLightning.leaveOut(e.getEntity(), goneBefore,
                    e.getEntity() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122, false)) e.setCanceled(true);
        });
    }

    /** The old slot of a changed piece, or null for the horse armour's: 1.12.2 went over its six slots, so horse armour posted no event. */
    static legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot equipmentSlot(net.minecraft.world.entity.EquipmentSlot slot) {
        return slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.ANIMAL_ARMOR ? null : EntityLivingBase.mcc$slot(slot);
    }

    private static void enderTeleport(net.neoforged.neoforge.event.entity.EntityTeleportEvent e, net.minecraft.world.entity.LivingEntity who, float damage) {
        if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.EnderTeleportEvent.class)) return;
        EntityLivingBase entity = living(who);
        if (entity == null) return;
        var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.EnderTeleportEvent(entity, e.getTargetX(), e.getTargetY(), e.getTargetZ(), damage);
        if (post(legacy)) {
            e.setCanceled(true);
            return;
        }
        e.setTargetX(legacy.getTargetX());
        e.setTargetY(legacy.getTargetY());
        e.setTargetZ(legacy.getTargetZ());
        if (e instanceof net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderPearl pearl) pearl.setAttackDamage(legacy.getAttackDamage());
    }

    // ------------------------------------------------------------------ blocks

    private static void registerWorld(IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingDestroyBlockEvent.class)) return;
            EntityLivingBase entity = living(e.getEntity());
            if (entity == null) return;
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingDestroyBlockEvent(entity, pos(e.getPos()), StatesBridge1122.toLegacy(e.getState())))) {
                e.setCanceled(true);
            }
        });
        bus.addListener((net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.CropGrowEvent.Pre.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            var legacy = new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.CropGrowEvent.Pre(world(level), pos(e.getPos()), StatesBridge1122.toLegacy(e.getState()));
            post(legacy);
            if (legacy.getResult() == Event.Result.DENY) e.setResult(net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre.Result.DO_NOT_GROW);
            else if (legacy.getResult() == Event.Result.ALLOW) e.setResult(net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre.Result.GROW);
        });
        bus.addListener((net.neoforged.neoforge.event.level.block.CropGrowEvent.Post e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.CropGrowEvent.Post.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            post(new legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent.CropGrowEvent.Post(world(level), pos(e.getPos()),
                    StatesBridge1122.toLegacy(e.getOriginalState()), StatesBridge1122.toLegacy(e.getState())));
        });
    }

    // ------------------------------------------------------------------ players

    private static void registerPlayer(IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre e) -> Pickups1122.ask(e, EntityEvents1122::post));
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerXpEvent.PickupXp e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerPickupXpEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null || !(entity(e.getOrb()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb orb)) return;
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerPickupXpEvent(p, orb))) e.setCanceled(true);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDestroyItemEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p != null) post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDestroyItemEvent(p, stack(e.getOriginal()), hand(e.getHand())));
        });
    }
}
