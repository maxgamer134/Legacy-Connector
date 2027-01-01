package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AnvilRepairEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ArrowLooseEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ArrowNockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.BonemealEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.CriticalHitEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.FillBucketEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemFishedEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.UseHoeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * NeoForge player events fed into the 1.12.2 Forge bus: sleeping, waking and spawn points, bone meal, hoes, buckets, bows, anvils,
 * fishing and critical hits. What 1.12 handlers decide (cancel, results, changed values) is carried back to the modern event.
 */
public final class ForgeEvents1122 {
    /** 1.12.2's end portal asked for dimension 1 on both sides ({@code BlockEndPortal}: {@code changeDimension(1)}), for everything; from the End that meant the way out. */
    static int dimensionAsked(boolean endPortal, java.util.function.IntSupplier destination) {
        return endPortal ? 1 : destination.getAsInt();
    }

    /** Set while a legacy mod's {@code Entity.changeDimension} runs: the travel then posts the legacy EntityTravelToDimensionEvent, as Forge 1.12 did. */
    public static final ThreadLocal<Boolean> LEGACY_TRAVEL = new ThreadLocal<>();

    private static final ThreadLocal<HoeUse> HOE_USE = new ThreadLocal<>();

    private static final class HoeUse {
        final BlockToolModificationEvent event;
        boolean allowed;

        HoeUse(BlockToolModificationEvent event) {
            this.event = event;
        }
    }

    public record HoeResult(boolean canceled, boolean allowed, BlockState state) {}

    /** Keep ALLOW distinct from cancellation and from an explicit null replacement in the modern event. */
    public static HoeResult hoeUse(BlockState state, UseOnContext context) {
        return hoeUse(new BlockToolModificationEvent(state, context, ItemAbilities.HOE_TILL, false), NeoForge.EVENT_BUS);
    }

    static HoeResult hoeUse(BlockToolModificationEvent event, IEventBus bus) {
        var use = new HoeUse(event);
        var previous = HOE_USE.get();
        HOE_USE.set(use);
        try {
            bus.post(event);
            return new HoeResult(event.isCanceled(), use.allowed, event.getFinalState());
        } finally {
            if (previous == null) HOE_USE.remove();
            else HOE_USE.set(previous);
        }
    }

    static void onHoeUse(BlockToolModificationEvent e) {
        if (e.getItemAbility() != ItemAbilities.HOE_TILL || e.isSimulated()) return;
        EntityPlayer p = player(e.getPlayer());
        if (p == null || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
        var event = new UseHoeEvent(p, Stacks1122.view(e.getHeldItemStack()), WorldBridge1122.wrap(level), BlockPos.mcc$of(e.getPos()));
        if (post(event)) {
            e.setCanceled(true);
        } else if (event.getResult() == Event.Result.ALLOW) {
            // The legacy handler already tilled it; cancel only the default action, not the legacy hoe's success result.
            e.setCanceled(true);
            var use = HOE_USE.get();
            if (use != null && use.event == e) use.allowed = true;
            var context = e.getContext();
            context.getItemInHand().hurtAndBreak(1, e.getPlayer(), net.minecraft.world.entity.LivingEntity.getSlotForHand(context.getHand()));
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Events");
    private static final Map<Class<?>, Long> LAST_WARNING = new ConcurrentHashMap<>();

    private ForgeEvents1122() {}

    /** Posts the event (a failing handler is logged once a minute per type); true when it was canceled. */
    static boolean post(Event event) {
        try {
            return MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 event " + event.getClass().getSimpleName() + " handler", null, e);
            long now = System.currentTimeMillis();
            Long last = LAST_WARNING.get(event.getClass());
            if (last == null || now - last > 60_000L) {
                LAST_WARNING.put(event.getClass(), now);
                LOG.warn("A 1.12.2 {} handler failed (repeats are logged once a minute): {}", event.getClass().getSimpleName(), e.toString(), e);
            }
            return false;
        }
    }

    /** The bow an old bow's own code shoots with: the event hands the mods that object, not another view of it. */
    private record Bow(net.minecraft.world.item.ItemStack modern, legacyconnector.v1_12_2.net.minecraft.item.ItemStack held) {}

    private static final ThreadLocal<Bow> SHOOTING = new ThreadLocal<>();

    public static int shooting(net.minecraft.world.item.ItemStack modern, legacyconnector.v1_12_2.net.minecraft.item.ItemStack held, java.util.function.IntSupplier event) {
        Bow outer = SHOOTING.get();
        SHOOTING.set(new Bow(modern, held));
        try {
            return event.getAsInt();
        } finally {
            if (outer == null) SHOOTING.remove();
            else SHOOTING.set(outer);
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack bow(net.minecraft.world.item.ItemStack modern) {
        Bow shot = SHOOTING.get();
        return shot != null && shot.modern == modern ? shot.held : Stacks1122.view(modern);
    }

    private static EntityPlayer player(net.minecraft.world.entity.player.Player p) {
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer ep ? ep : null;
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand(net.minecraft.world.InteractionHand h) {
        return h == net.minecraft.world.InteractionHand.OFF_HAND ? legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND
                : legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND;
    }

    /** A mod's own harvest check of a player is running on this thread. */
    private static final ThreadLocal<Boolean> HARVEST_ASKED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Posts the harvest check a mod asked for itself ({@code EntityPlayer.canHarvestBlock}, {@code ForgeEventFactory.doPlayerHarvestCheck}). */
    public static boolean mcc$harvestAsked(net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck event) {
        boolean before = HARVEST_ASKED.get();
        HARVEST_ASKED.set(Boolean.TRUE);
        try {
            return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).canHarvest();
        } finally {
            HARVEST_ASKED.set(before);
        }
    }

    public static void register(net.neoforged.bus.api.IEventBus game) {
        Looting1122.register(game);
        org.kylebeep.legacyconnector.core.HostedBeds.install(game);
        org.kylebeep.legacyconnector.core.HostedBeds.askMobs((mob, sleeper) -> mob instanceof Host1122 host && HostForwards1122.keepsAwake(host.mcc$legacy(), player(sleeper)));
        org.kylebeep.legacyconnector.core.HostedBeds.askTime((player, pos, bed) -> {
            boolean otherVersions = bed.getBlock() instanceof org.kylebeep.legacyconnector.core.HostedBeds.Host
                    && !(bed.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block);
            return otherVersions || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent.class)
                    ? null : sleepingTime(player(player), BlockPos.mcc$of(pos));
        });
        PotionEvents1122.register(game);
        org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionBeds1122.register(game);
        EnteringChunk1122.register(game);
        org.kylebeep.legacyconnector.v1_11_2.bridge.Achievements1112.register(game);
        org.kylebeep.legacyconnector.core.commands.OldGameRules.add("1.12.2", new legacyconnector.v1_12_2.net.minecraft.command.CommandGameRule.Mcc$Table());
        org.kylebeep.legacyconnector.core.GameRuleChanges.add((server, rule) -> legacyconnector.v1_12_2.net.minecraft.command.CommandGameRule.mcc$changed(
                legacyconnector.v1_12_2.net.minecraft.world.GameRules.mcc$of(server.getGameRules(), server), rule,
                legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance()));
        game.addListener((net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent e) -> {
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var event = new PlayerSleepInBedEvent(p, BlockPos.mcc$of(e.getPos()));
            post(event);
            var r = event.getResultStatus();
            if (r == null) return;
            // a status a mod added (EnumHelper.addStatus): some other problem
            e.setProblem(r.ordinal() > legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.SleepResult.NOT_SAFE.ordinal()
                    ? net.minecraft.world.entity.player.Player.BedSleepingProblem.OTHER_PROBLEM : switch (r) {
                case OK -> null;
                case NOT_POSSIBLE_HERE -> net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_HERE;
                case NOT_POSSIBLE_NOW -> net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_NOW;
                case TOO_FAR_AWAY -> net.minecraft.world.entity.player.Player.BedSleepingProblem.TOO_FAR_AWAY;
                case NOT_SAFE -> net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_SAFE;
                default -> net.minecraft.world.entity.player.Player.BedSleepingProblem.OTHER_PROBLEM;
            });
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var state = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(e.getTargetBlock());
            // ForgeHooks.canHarvestBlock asked nobody about a block any hand harvests; a mod that asks the player itself is always answered
            if (!HARVEST_ASKED.get() && state != null && state.getMaterial().isToolNotRequired()) return;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck(p, state, e.canHarvest());
            post(event);
            e.setCanHarvest(event.canHarvest());
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent e) -> {
            EntityPlayer p = player(e.getEntity());
            if (p != null) post(new PlayerWakeUpEvent(p, e.wakeImmediately(), e.updateLevel(),
                    org.kylebeep.legacyconnector.core.HostedBeds.setsSpawn(e.getEntity().level().isClientSide(), e.wakeImmediately())));
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent e) -> {
            if (org.kylebeep.legacyconnector.core.event.SpawnSet.changesNothing(e)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            if (post(new PlayerSetSpawnEvent(p, e.getNewSpawn() == null ? null : BlockPos.mcc$of(e.getNewSpawn()), e.isForced()))) e.setCanceled(true);
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.BonemealEvent e) -> {
            if (!(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            // a dispenser's bone meal was applied by the fake player of its world
            EntityPlayer p = player(e.getPlayer() == null && level instanceof net.minecraft.server.level.ServerLevel server
                    ? net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(server) : e.getPlayer());
            if (p == null) return;
            var given = legacyconnector.v1_12_2.net.minecraft.item.ItemDye.mcc$given(e.getStack());
            var event = new BonemealEvent(p, WorldBridge1122.wrap(level), BlockPos.mcc$of(e.getPos()), StatesBridge1122.toLegacy(e.getState()),
                    given != null ? given.hand() : legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND, given != null ? given.stack() : Stacks1122.view(e.getStack()));
            boolean canceled = post(event);
            if (canceled) e.setCanceled(true);
            else if (event.getResult() == Event.Result.ALLOW) {
                // the handler grew the block itself: one bone meal is used up, which the game does not do for an answered event
                if (org.kylebeep.legacyconnector.core.EventRules.usesBonemeal(true, level.isClientSide())) e.getStack().shrink(1);
                e.setSuccessful(true);
            }
        });
        game.addListener(ForgeEvents1122::onHoeUse);
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST, AnimalItems1122::rightClick);
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> {
            if (!(e.getItemStack().getItem() instanceof net.minecraft.world.item.BucketItem)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var modern = e.getEntity();
            var hit = modern.pick(modern.blockInteractionRange(), 1.0F, e.getItemStack().is(net.minecraft.world.item.Items.BUCKET));
            var event = new FillBucketEvent(p, Stacks1122.view(e.getItemStack()), WorldBridge1122.wrap(e.getLevel()),
                    hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? null : legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.mcc$of(hit));
            if (post(event)) {
                e.setCanceled(true);
                e.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
            } else if (event.getResult() == Event.Result.ALLOW && event.getFilledBucket() != null) {
                var filled = Stacks1122.toModern(event.getFilledBucket());
                if (!modern.getAbilities().instabuild) {
                    e.getItemStack().shrink(1);
                    if (e.getItemStack().isEmpty()) modern.setItemInHand(e.getHand(), filled);
                    else if (!modern.getInventory().add(filled)) modern.drop(filled, false);
                }
                e.setCanceled(true);
                e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            }
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.ArrowLooseEvent e) -> {
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var event = new ArrowLooseEvent(p, bow(e.getBow()), WorldBridge1122.wrap(e.getLevel()), e.getCharge(), e.hasAmmo());
            if (post(event)) e.setCanceled(true);
            else e.setCharge(event.getCharge());
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.ArrowNockEvent e) -> {
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var event = new ArrowNockEvent(p, Stacks1122.view(e.getBow()), hand(e.getHand()), WorldBridge1122.wrap(e.getLevel()), e.hasAmmo());
            boolean cancelled = post(event);
            var action = event.getAction();
            if (cancelled) {
                // cancelled: no bow is drawn. 1.8 put the event's result into the hand, 1.12 left the bow there and answered a failed click
                e.setAction(event.result != event.getBow() ? net.minecraft.world.InteractionResultHolder.success(Stacks1122.toModernLive(event.result))
                        : net.minecraft.world.InteractionResultHolder.fail(e.getBow()));
            } else if (action != null) {
                var stack = Stacks1122.toModernLive(action.getResult());
                e.setAction(switch (action.getType()) {
                    case SUCCESS -> net.minecraft.world.InteractionResultHolder.success(stack);
                    case FAIL -> net.minecraft.world.InteractionResultHolder.fail(stack);
                    default -> net.minecraft.world.InteractionResultHolder.pass(stack);
                });
            }
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.AnvilRepairEvent e) -> {
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var event = new AnvilRepairEvent(p, Stacks1122.fromModern(e.getLeft()), Stacks1122.fromModern(e.getRight()), Stacks1122.fromModern(e.getOutput()));
            event.setBreakChance(e.getBreakChance());
            post(event);
            e.setBreakChance(event.getBreakChance());
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.ItemFishedEvent e) -> {
            java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> drops = new java.util.ArrayList<>();
            for (var s : e.getDrops()) drops.add(Stacks1122.fromModern(s));
            var hook = EntityBridge1122.wrap(e.getHookEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook h ? h : null;
            if (hook == null || hook.getAngler() == null) return;
            var event = new ItemFishedEvent(drops, e.getRodDamage(), hook);
            if (post(event)) e.setCanceled(true);
            // a cancelled catch wears the rod by what the event says too
            if (event.getRodDamage() != e.getRodDamage()) e.damageRodBy(Math.max(0, event.getRodDamage()));
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.CriticalHitEvent e) -> {
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var event = new CriticalHitEvent(p, EntityBridge1122.wrap(e.getTarget()), e.getDamageMultiplier(), e.isVanillaCritical());
            post(event);
            if (event.getResult() == Event.Result.ALLOW) e.setCriticalHit(true);
            else if (event.getResult() == Event.Result.DENY) e.setCriticalHit(false);
            if (event.getDamageModifier() != event.getOldDamageModifier()) e.setDamageMultiplier(event.getDamageModifier());
        });
        game.addListener((net.neoforged.neoforge.event.brewing.PotionBrewEvent.Pre e) -> {
            var stacks = brewStacks(e);
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.brewing.PotionBrewEvent.Pre(stacks);
            boolean canceled = post(event);
            brewWriteBack(e, stacks);
            if (canceled) e.setCanceled(true);
        });
        game.addListener((net.neoforged.neoforge.event.brewing.PotionBrewEvent.Post e) -> {
            var stacks = brewStacks(e);
            post(new legacyconnector.v1_12_2.net.minecraftforge.event.brewing.PotionBrewEvent.Post(stacks));
            brewWriteBack(e, stacks);
        });
        game.addListener((net.neoforged.neoforge.event.brewing.PlayerBrewedPotionEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.brewing.PlayerBrewedPotionEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p != null) post(new legacyconnector.v1_12_2.net.minecraftforge.event.brewing.PlayerBrewedPotionEvent(p, Stacks1122.view(e.getStack())));
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerFlyableFallEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerFlyableFallEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p == null) return;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerFlyableFallEvent(p, e.getDistance(), e.getMultiplier());
            post(event);
            e.setDistance(event.getDistance());
            e.setMultiplier(event.getMultiplier());
        });
        game.addListener((net.neoforged.neoforge.event.enchanting.EnchantmentLevelSetEvent e) -> {
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.enchanting.EnchantmentLevelSetEvent(WorldBridge1122.wrap(e.getLevel()),
                    BlockPos.mcc$of(e.getPos()), e.getEnchantRow(), e.getPower(), Stacks1122.view(e.getItem()), e.getOriginalLevel());
            post(event);
            if (event.getLevel() != e.getEnchantLevel()) e.setEnchantLevel(event.getLevel());
        });
        registerEntityEvents(game);
    }

    /** The slots of a brewing stand as live legacy stacks. */
    private static legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> brewStacks(
            net.neoforged.neoforge.event.brewing.PotionBrewEvent e) {
        var list = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.withSize(e.getLength(), legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        for (int i = 0; i < e.getLength(); i++) list.set(i, Stacks1122.view(e.getItem(i)));
        return list;
    }

    /** Slots a handler replaced go back into the brewing stand (untouched slots keep their modern stack and components). */
    private static void brewWriteBack(net.neoforged.neoforge.event.brewing.PotionBrewEvent e,
            legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stacks) {
        for (int i = 0; i < stacks.size() && i < e.getLength(); i++) {
            var now = stacks.get(i);
            if (now == Stacks1122.view(e.getItem(i))) continue;
            e.setItem(i, Stacks1122.toModernLive(now));
        }
    }

    /** Forge 1.12.2 posted it for every player who came, also one without a file yet ({@code SaveHandler.readPlayerData}): mods set up new players there. */
    public static void loadFromFile(net.minecraft.world.entity.player.Player player, java.io.File directory, String uuid) {
        if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile.class)) return;
        EntityPlayer p = player(player);
        if (p != null) post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile(p, directory, uuid));
    }

    static boolean wants(Class<? extends Event> type) {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(type);
    }

    private static legacyconnector.v1_12_2.net.minecraft.entity.Entity entity(net.minecraft.world.entity.Entity e) {
        return e == null ? null : EntityBridge1122.wrap(e);
    }

    /**
     * {@code EntityPlayer.onUpdate} for a sleeper on the server: {@code isInBed} (the location event, else the bed) first, and only for one in bed the time event,
     * else the daylight ({@link org.kylebeep.legacyconnector.core.SleepAsk}).
     */
    static void goesOnSleeping(net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent e) {
        if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player modern)) return;
        boolean time = wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent.class);
        boolean location = wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingLocationCheckEvent.class);
        if (!time && !location) return;
        var place = org.kylebeep.legacyconnector.core.SleepAsk.place(modern);
        if (place == org.kylebeep.legacyconnector.core.SleepAsk.Place.BED) {
            Boolean settled = org.kylebeep.legacyconnector.core.SleepAsk.settled();
            if (settled != null) e.setContinueSleeping(settled);
            return;
        }
        EntityPlayer p = player(modern);
        if (p == null) return;
        var pos = modern.getSleepingPos().map(BlockPos::mcc$of).orElse(null);
        if (place == org.kylebeep.legacyconnector.core.SleepAsk.Place.TIME) {
            if (!org.kylebeep.legacyconnector.core.SleepAsk.inBed(e, modern, there -> location ? sleepingPlace(p, pos) : null)) return;
        } else if (location) {
            Boolean here = sleepingPlace(p, pos);
            if (here != null) e.setContinueSleeping(here);
            if (Boolean.FALSE.equals(here)) return;
        }
        if (!time) return;
        Boolean now = sleepingTime(p, pos);
        if (now != null) e.setContinueSleeping(now);
    }

    /** Forge's {@code ForgeEventFactory.fireSleepingLocationCheck}: null leaves it to the bed. */
    private static Boolean sleepingPlace(EntityPlayer player, BlockPos pos) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingLocationCheckEvent(player, pos);
        post(event);
        return event.getResult() == Event.Result.DEFAULT ? null : event.getResult() == Event.Result.ALLOW;
    }

    /** Forge's {@code ForgeEventFactory.fireSleepingTimeCheck}, asked when lying down and in every tick of sleep: null leaves it to the time of day. */
    static Boolean sleepingTime(EntityPlayer player, BlockPos pos) {
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent(player, pos);
        post(event);
        return event.getResult() == Event.Result.DEFAULT ? null : event.getResult() == Event.Result.ALLOW;
    }

    private static final Class<?>[] SPAWN_PARAMS = {legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class};

    /**
     * {@code Block.canEntitySpawn(state, entity)}: {@code EntityLiving.getCanSpawnHere} asked the block under a mob that was about to spawn. Not when a chunk is
     * generated: the old game did not ask then. A mod's CheckSpawn handler comes later and may still allow the spawn. A 1.12.2 mod's own mob asks through
     * the shim's getCanSpawnHere, if its class gets there.
     */
    static void groundRefuses(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck e) {
        if (!org.kylebeep.legacyconnector.core.SpawnAsk.due(e.getSpawnType()) || e.getSpawnType() == net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION || e.getEntity() instanceof MobHost1122 || !asksTheGround(e.getEntity().getClass())) return;
        var ground = e.getLevel().getBlockState(net.minecraft.core.BlockPos.containing(e.getX(), e.getY(), e.getZ()).below());
        if (refusesSpawn(ground, e.getEntity())) e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.FAIL);
    }

    /** The game's kinds whose 1.12.2 getCanSpawnHere went past EntityLiving's (EntityOcelot, EntityWaterMob, EntityMagmaCube, EntityPigZombie), and their modern relatives. */
    static boolean asksTheGround(Class<?> mob) {
        for (Class<?> never : new Class<?>[] {net.minecraft.world.entity.animal.Ocelot.class, net.minecraft.world.entity.animal.Cat.class,
                net.minecraft.world.entity.animal.WaterAnimal.class, net.minecraft.world.entity.monster.MagmaCube.class,
                net.minecraft.world.entity.monster.ZombifiedPiglin.class}) {
            if (never.isAssignableFrom(mob)) return false;
        }
        return true;
    }

    /** Whether the mod's block under a mob keeps it from spawning; false for any other block. */
    public static boolean refusesSpawn(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.entity.Entity mob) {
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block host)) return false;
        var block = host.mcc$core().legacy();
        if (!org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block.overrides(block, "canEntitySpawn", SPAWN_PARAMS)) return false;
        try {
            return !block.canEntitySpawn(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state), entity(mob));
        } catch (RuntimeException | LinkageError failed) {
            Hosts1122.failed(block.getClass(), "canEntitySpawn", failed);
            return false;
        }
    }

    /** The sound a legacy caller's {@code ForgeEventFactory.onPlaySoundAtEntity} is about to hand to modern listeners. */
    private static final ThreadLocal<Object[]> SOUND_TOLD = new ThreadLocal<>();

    /** Runs what fires the modern sound event for a sound the legacy handlers were already told of. */
    public static <T> T mcc$soundTold(net.minecraft.world.entity.Entity entity, net.minecraft.sounds.SoundEvent sound, java.util.function.Supplier<T> modern) {
        Object[] before = SOUND_TOLD.get();
        SOUND_TOLD.set(new Object[] {entity, sound});
        try {
            return modern.get();
        } finally {
            SOUND_TOLD.set(before);
        }
    }

    /** True once for the sound being handed over; a sound a modern listener plays meanwhile is another and is told. */
    static boolean mcc$soundWasTold(Object entity, Object sound) {
        Object[] told = SOUND_TOLD.get();
        if (told == null || told[0] != entity || told[1] != sound) return false;
        SOUND_TOLD.remove();
        return true;
    }

    private static Event.Result checkSpawn(net.minecraft.world.entity.Entity modern, net.minecraft.world.level.LevelAccessor level, double x, double y, double z,
            net.minecraft.world.level.BaseSpawner spawner) {
        if (!(entity(modern) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving mob)) return Event.Result.DEFAULT;
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent.CheckSpawn(mob, WorldBridge1122.wrap(level),
                (float) x, (float) y, (float) z, Spawners1122.logic(spawner));
        post(event);
        return event.getResult();
    }

    /** {@code MobSpawnerBaseLogic.updateSpawner} asked about every mob it had made, also where the mob's own rule says no. */
    static final org.kylebeep.legacyconnector.core.SpawnerRules.Question SPAWNER = new org.kylebeep.legacyconnector.core.SpawnerRules.Question() {
        @Override
        public boolean listens() {
            return wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent.CheckSpawn.class);
        }

        @Override
        public boolean allows(net.minecraft.world.entity.Mob mob, net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.BaseSpawner spawner) {
            return checkSpawn(mob, level, mob.getX(), mob.getY(), mob.getZ(), spawner) == Event.Result.ALLOW;
        }
    };

    /** Entity, spawn, sound, container, dimension, taming, sleeping, minecart and save-file events (only built when a mod listens). */
    private static void registerEntityEvents(net.neoforged.bus.api.IEventBus game) {
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, ForgeEvents1122::groundRefuses);
        org.kylebeep.legacyconnector.core.SpawnerRules.ask(SPAWNER);
        game.addListener((net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck e) -> {
            if (!org.kylebeep.legacyconnector.core.SpawnAsk.due(e.getSpawnType()) || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent.CheckSpawn.class)) return;
            Event.Result result = checkSpawn(e.getEntity(), e.getLevel(), e.getX(), e.getY(), e.getZ(), e.getSpawner());
            if (result == Event.Result.ALLOW) e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.SUCCEED);
            else if (result == Event.Result.DENY) e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.FAIL);
        });
        game.addListener((net.neoforged.neoforge.event.entity.living.SpawnClusterSizeEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingPackSizeEvent.class)) return;
            if (!(entity(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving mob)) return;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingPackSizeEvent(mob);
            post(event);
            if (event.getResult() == Event.Result.ALLOW) e.setSize(event.getMaxPackSize());
        });
        game.addListener((net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent e) -> {
            if (!org.kylebeep.legacyconnector.core.SpawnAsk.special1122(e.getSpawnType())) return;
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent.SpecialSpawn.class)) return;
            if (!(entity(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving mob)) return;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent.SpecialSpawn(mob, WorldBridge1122.wrap(e.getLevel()),
                    (float) e.getX(), (float) e.getY(), (float) e.getZ(), Spawners1122.ofOwner(e.getSpawner()));
            if (post(event)) e.setCanceled(true);
        });
        game.addListener((net.neoforged.neoforge.event.entity.living.MobDespawnEvent e) -> {
            if (!org.kylebeep.legacyconnector.core.DespawnAsk.due(e.getEntity()) || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent.AllowDespawn.class)) return;
            if (!(entity(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving mob)) return;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingSpawnEvent.AllowDespawn(mob);
            post(event);
            if (event.getResult() == Event.Result.ALLOW) e.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.ALLOW);
            else if (event.getResult() == Event.Result.DENY) e.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.DENY);
        });
        org.kylebeep.legacyconnector.core.EntitySounds.add(EntitySounds1122.LANE);
        game.addListener((net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity e) -> {
            if (e.getSound() == null || mcc$soundWasTold(e.getEntity(), e.getSound().value())) return;
            var view = entity(e.getEntity());
            if (view != null) EntitySounds1122.ask(view, e);
        });
        game.addListener((net.neoforged.neoforge.event.entity.living.LivingEvent.LivingVisibilityEvent e) -> {
            if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player)
                    || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.Visibility.class)) {
                return;
            }
            EntityPlayer p = player((net.minecraft.world.entity.player.Player) e.getEntity());
            if (p == null) return;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.Visibility(p);
            post(event);
            if (event.getVisibilityModifier() != 1.0D) e.modifyVisibility(event.getVisibilityModifier());
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Open e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerContainerEvent.Open.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p != null) post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerContainerEvent.Open(p, MenuView1122.of(e.getContainer())));
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Close e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerContainerEvent.Close.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p != null) post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerContainerEvent.Close(p, MenuView1122.of(e.getContainer())));
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.LoadFromFile e) -> {
            loadFromFile(e.getEntity(), e.getPlayerDirectory(), e.getPlayerUUID());
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.SaveToFile e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.SaveToFile.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p != null) {
                post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.SaveToFile(p, e.getPlayerDirectory(), e.getPlayerUUID()));
            }
        });
        game.addListener((net.neoforged.neoforge.event.entity.living.AnimalTameEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.AnimalTameEvent.class)) return;
            EntityPlayer p = player(e.getTamer());
            if (p == null || !(entity(e.getAnimal()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal animal)) return;
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.AnimalTameEvent(animal, p))) e.setCanceled(true);
        });
        game.addListener((net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityTravelToDimensionEvent.class)) return;
            // Forge 1.12 posted it only for Entity.changeDimension (portals and mods that call it); commands, other mods' teleporters and
            // PlayerList.transferPlayerToDimension moved entities without it. The modern event fires for every dimension change: a mod that
            // gates portals (cancelling here) would otherwise block /tp, /execute in and every other teleport too.
            boolean endPortal = org.kylebeep.legacyconnector.core.entity.EndPortalAsks.throughEndPortal(e.getEntity(), e);
            if (!Boolean.TRUE.equals(LEGACY_TRAVEL.get()) && e.getEntity().portalProcess == null && !endPortal) return;
            var view = entity(e.getEntity());
            if (view == null) return;
            int id = dimensionAsked(endPortal, () -> org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.dimensionId(e.getDimension()));
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityTravelToDimensionEvent(view, id))) {
                e.setCanceled(true);
                org.kylebeep.legacyconnector.core.entity.EndPortalAsks.oldModRefused(e.getEntity());
            }
        });
        game.addListener((net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AdvancementEvent.class)) return;
            EntityPlayer p = player(e.getEntity());
            if (p != null) {
                post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AdvancementEvent(p,
                        legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.mcc$of(e.getAdvancement())));
            }
        });
        game.addListener((net.neoforged.neoforge.event.DifficultyChangeEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.DifficultyChangeEvent.class)) return;
            post(new legacyconnector.v1_12_2.net.minecraftforge.event.DifficultyChangeEvent(
                    legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.mcc$of(e.getDifficulty()),
                    legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.mcc$of(e.getOldDifficulty())));
        });
        game.addListener((net.neoforged.neoforge.event.entity.EntityMobGriefingEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityMobGriefingEvent.class)) return;
            var view = entity(e.getEntity());
            if (view == null) return;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityMobGriefingEvent(view);
            post(event);
            if (event.getResult() == Event.Result.ALLOW) e.setCanGrief(true);
            else if (event.getResult() == Event.Result.DENY) e.setCanGrief(false);
        });
        game.addListener((net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent e) -> {
            if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.BabyEntitySpawnEvent.class)) return;
            if (!(entity(e.getParentA()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving a)
                    || !(entity(e.getParentB()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving b)) {
                return;
            }
            var proposed = entity(e.getChild()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable c ? c : null;
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.BabyEntitySpawnEvent(a, b, proposed);
            if (post(event)) {
                e.setCanceled(true);
                return;
            }
            if (event.getChild() != proposed) {
                var child = event.getChild() == null ? null : event.getChild().mcc$entity;
                e.setChild(child instanceof net.minecraft.world.entity.AgeableMob m ? m : null);
            }
        });
        game.addListener(ForgeEvents1122::goesOnSleeping);
        game.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) -> {
            if (!(e.getTarget() instanceof net.minecraft.world.entity.vehicle.AbstractMinecart)
                    || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartInteractEvent.class)) {
                return;
            }
            EntityPlayer p = player(e.getEntity());
            if (p == null || !(entity(e.getTarget()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart cart)) return;
            if (post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartInteractEvent(cart, p, hand(e.getHand())))) {
                e.setCanceled(true);
                e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            }
        });
        game.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof net.minecraft.world.entity.vehicle.AbstractMinecart modern) || modern.level().isClientSide()
                    || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartUpdateEvent.class)) {
                return;
            }
            if (entity(modern) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart cart) {
                post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartUpdateEvent(cart, BlockPos.mcc$of(modern.blockPosition())));
            }
        });
    }

    /** The same for a mob of the game, asked while its loot table rolls (LootContext.getLootingModifier): what it drops more needs a living killer. */
    static int lootingLevel(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.damagesource.DamageSource cause, int level) {
        if (cause == null || !(cause.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return level;
        if (!wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LootingLevelEvent.class)) return level;
        if (!(entity(victim) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target)) return level;
        return Math.max(0, lootingLevel(target, legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(cause), level));
    }

    /** ForgeHooks.getLootingLevel: the looting level of a kill after the 1.12 handlers changed it. */
    public static int lootingLevel(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, legacyconnector.v1_12_2.net.minecraft.util.DamageSource cause,
            int level) {
        if (target == null || !wants(legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LootingLevelEvent.class)) return level;
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LootingLevelEvent(target, cause, level);
        post(event);
        return event.getLootingLevel();
    }
}

