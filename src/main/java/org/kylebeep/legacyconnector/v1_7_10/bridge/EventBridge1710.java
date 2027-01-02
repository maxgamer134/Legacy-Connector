package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.EventBus;
import legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.PlayerEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.TickEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerAboutToStartEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStartedEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStartingEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStoppedEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStoppingEvent;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSourceIndirect;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityJoinWorldEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingAttackEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingDeathEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityInteractEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingFallEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingHurtEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.ItemTooltipEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerInteractEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.BlockEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.WorldEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.v1_7_10.Platform1710;

/**
 * Feeds NeoForge game events into the 1.7.10 event buses ({@code MinecraftForge.EVENT_BUS} for gameplay,
 * {@code FMLCommonHandler.instance().bus()} for ticks and player connection events), and writes legacy results
 * (cancellation, modified damage, allow/deny decisions) back into the modern event.
 *
 * <p>Legacy event objects are only built if a legacy listener exists for that event type.</p>
 */
public final class EventBridge1710 {
    /** Victims whose legacy LivingHurtEvent is being handled right now (value: the damage that is being posted), see the incoming-damage listener. */
    private static final ThreadLocal<java.util.IdentityHashMap<net.minecraft.world.entity.LivingEntity, Float>> HURT_ACTIVE = ThreadLocal.withInitial(java.util.IdentityHashMap::new);

    private EventBridge1710() {}

    /** Players whose data file NeoForge reported loading since they last logged in. */
    private static final java.util.Set<String> LOADED_FROM_FILE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Forge 1.7.10 posted it for every player who came, also one without a file yet ({@code SaveHandler.readPlayerData}): mods set up new players there. */
    public static void loadFromFile(net.minecraft.world.entity.player.Player player, java.io.File directory, String uuid) {
        LOADED_FROM_FILE.add(uuid);
        if (wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile.class)) {
            forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile(player(player), directory, uuid));
        }
    }

    /**
     * 1.7.10's ItemBow.onPlayerStoppedUsing posted ArrowLooseEvent before it looked for arrows, so handlers fire with mod ammo only
     * (Thaumcraft's elemental arrows); the modern ArrowLooseEvent fires only when the bow has vanilla ammo. Called from
     * {@code BowItemLegacyLooseMixin} at the start of the vanilla release: true when a legacy handler cancelled it. The (possibly
     * changed) charge is handed to the modern ArrowLooseEvent that follows when there is vanilla ammo.
     */
    public static boolean mcc$arrowLoose(net.minecraft.world.item.ItemStack bow, net.minecraft.world.entity.player.Player p, int charge) {
        LOOSE_CHARGE.remove();
        if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.ArrowLooseEvent.class)) return false;
        var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.ArrowLooseEvent(player(p), ItemStack.mcc$wrap(bow), charge);
        if (org.kylebeep.legacyconnector.core.ActingHand.with(p, org.kylebeep.legacyconnector.core.ActingHand.holding(p, bow), () -> forge().post(legacy))) return true;
        if (legacy.charge != charge) LOOSE_CHARGE.set(legacy.charge);
        return false;
    }

    /** The game's own bow: a handler takes the held item for the bow, also when it is in the off hand. */
    public static void mcc$arrowNock(net.neoforged.neoforge.event.entity.player.ArrowNockEvent e) {
        if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.ArrowNockEvent.class)) return;
        var p = e.getEntity();
        var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.ArrowNockEvent(player(p), ItemStack.mcc$wrap(e.getBow()));
        if (!org.kylebeep.legacyconnector.core.ActingHand.with(p, e.getHand(), () -> forge().post(legacy))) return;
        var out = legacy.result == null ? net.minecraft.world.item.ItemStack.EMPTY : legacy.result.mcc$modern();
        if (out == null) out = net.minecraft.world.item.ItemStack.EMPTY;
        e.setAction(p.isUsingItem() ? net.minecraft.world.InteractionResultHolder.consume(out) : net.minecraft.world.InteractionResultHolder.fail(out));
    }

    /** A hoe, from either hand: to a handler it is the held item. */
    public static void mcc$useHoe(net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent e) {
        if (e.getItemAbility() != net.neoforged.neoforge.common.ItemAbilities.HOE_TILL || e.isSimulated() || e.getPlayer() == null
                || !(e.getLevel() instanceof net.minecraft.world.level.Level level)
                || !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.UseHoeEvent.class)) return;
        var p = e.getPos();
        var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.UseHoeEvent(player(e.getPlayer()),
                ItemStack.mcc$wrap(e.getHeldItemStack()), World.mcc$wrap(level), p.getX(), p.getY(), p.getZ());
        if (mcc$post(e.getPlayer(), e.getContext().getHand(), legacy)) {
            e.setCanceled(true);
        } else if (legacy.getResult() == Event.Result.ALLOW) {
            // the handler tilled the block itself; the modern change is skipped and the hoe is worn
            e.setCanceled(true);
            if (level.isClientSide()) e.getPlayer().swing(e.getContext().getHand()); // it was a click that did something
            var context = e.getContext();
            if (context.getPlayer() != null) context.getItemInHand().hurtAndBreak(1, context.getPlayer(),
                    net.minecraft.world.entity.LivingEntity.getSlotForHand(context.getHand()));
        }
    }

    /** Bone meal, from either hand: to a handler it is the held item. */
    public static void mcc$bonemeal(net.neoforged.neoforge.event.entity.player.BonemealEvent e) {
        var block = BlockBridge.legacyBlock(e.getState());
        var p = e.getPos();
        World world = World.mcc$wrap(e.getLevel());
        if (wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent.class)) {
            // a dispenser's bone meal was applied by the fake player of its world
            var user = e.getPlayer() == null && e.getLevel() instanceof net.minecraft.server.level.ServerLevel server
                    ? net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(server) : e.getPlayer();
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent(player(user), world,
                    block, p.getX(), p.getY(), p.getZ());
            if (mcc$post(user, user == null ? null : org.kylebeep.legacyconnector.core.ActingHand.holding(user, e.getStack()), legacy)) {
                e.setCanceled(true);
                return;
            }
            if (legacy.getResult() == Event.Result.ALLOW) {
                // a canceled event's item is not consumed by the game: 1.7.10 used one bone meal on ALLOW
                if (org.kylebeep.legacyconnector.core.EventRules.usesBonemeal(true, e.getLevel().isClientSide)) e.getStack().shrink(1);
                e.setSuccessful(true);
                e.setCanceled(true);
                return;
            }
        }
        if (block instanceof legacyconnector.v1_7_10.net.minecraft.block.IGrowable growable && !(e.getState().getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock)) {
            boolean remote = e.getLevel().isClientSide;
            if (growable.canFertilize(world, p.getX(), p.getY(), p.getZ(), remote)) {
                if (!remote && growable.shouldFertilize(world, world.rand, p.getX(), p.getY(), p.getZ())) {
                    growable.fertilize(world, world.rand, p.getX(), p.getY(), p.getZ());
                }
                if (!remote) e.getStack().shrink(1);
                e.setSuccessful(true);
            }
            e.setCanceled(true);
        }
    }

    /** Posts an event about the item in {@code hand}, which is the held one of 1.7.10's only hand. */
    private static boolean mcc$post(net.minecraft.world.entity.player.Player user, net.minecraft.world.InteractionHand hand, Event event) {
        return org.kylebeep.legacyconnector.core.ActingHand.with(user, hand, () -> forge().post(event));
    }

    private static boolean mcc$postUse(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent e, Event event) {
        var user = (net.minecraft.world.entity.player.Player) e.getEntity();
        return mcc$post(user, org.kylebeep.legacyconnector.core.ActingHand.using(user, e.getItem()), event);
    }

    /** An item in use, from either hand: to a handler it is the held item. */
    public static void mcc$useStart(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start e) {
        var legacy = playerUse(e, 0);
        if (legacy == null) return;
        if (mcc$postUse(e, legacy)) e.setCanceled(true);
        else e.setDuration(legacy.duration);
    }

    /** An item in use, from either hand: to a handler it is the held item. */
    public static void mcc$useTick(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick e) {
        var legacy = playerUse(e, 1);
        if (legacy == null) return;
        if (mcc$postUse(e, legacy)) e.setCanceled(true);
        else e.setDuration(legacy.duration);
    }

    /** An item in use, from either hand: to a handler it is the held item. */
    public static void mcc$useStop(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop e) {
        var legacy = playerUse(e, 2);
        if (legacy != null && mcc$postUse(e, legacy)) e.setCanceled(true);
    }

    /** An item in use, from either hand: to a handler it is the held item. */
    public static void mcc$useFinish(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish e) {
        if (!(playerUse(e, 3) instanceof legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish legacy)) return;
        ItemStack result = legacy.result;
        mcc$postUse(e, legacy);
        if (legacy.result != result) e.setResultStack(legacy.result == null ? net.minecraft.world.item.ItemStack.EMPTY : legacy.result.mcc$modern());
    }

    private static final ThreadLocal<Integer> LOOSE_CHARGE = new ThreadLocal<>();

    private static EventBus forge() {
        return MinecraftForge.EVENT_BUS;
    }

    private static EventBus fml() {
        return FMLCommonHandler.instance().bus();
    }

    private static boolean wants(EventBus bus, Class<? extends Event> type) {
        return bus.mcc$hasListeners(type);
    }

    /**
     * A player had room for a part of the item only: 1.7.10 told its mods as for a whole one ({@code addItemStackToInventory} answers true for a part),
     * the entity holding what was left. NeoForge posts nothing.
     */
    public static void partlyPickedUp(net.minecraft.world.entity.player.Player taker, net.minecraft.world.entity.item.ItemEntity entity) {
        if (entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost || !wants(fml(), PlayerEvent.ItemPickupEvent.class)) return;
        if (EntityBridge.wrap(entity) instanceof EntityItem item) fml().post(new PlayerEvent.ItemPickupEvent(player(taker), item));
    }

    private static final org.kylebeep.legacyconnector.core.worldgen.EarlyChunkLoads EARLY = new org.kylebeep.legacyconnector.core.worldgen.EarlyChunkLoads();

    /**
     * 1.7.10 populated a chunk after it was loaded: ChunkEvent.Load (a mod registers the chunk in its own storage there) preceded the
     * decoration of the chunk and its neighbours. The modern game posts it only when the chunk is promoted to a full chunk, after its
     * features; so before a chunk of a generation region is decorated the legacy Load goes out for it and the region's neighbours that are
     * still being generated, and the modern event of those chunks is not forwarded a second time.
     */
    public static void earlyLoad(net.minecraft.world.level.WorldGenLevel region, int cx, int cz) {
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.preview(region)) return; // no chunk of the level is loaded by it
        if ("false".equals(org.kylebeep.legacyconnector.core.flags.Flags.EARLY_CHUNK_LOAD.get())
                || !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Load.class) && !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Unload.class)) return;
        var level = region.getLevel();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int x = cx + dx, z = cz + dz;
                net.minecraft.world.level.chunk.ChunkAccess access;
                try {
                    if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x, z)) continue;
                    access = region.getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.EMPTY, false);
                } catch (RuntimeException ex) {
                    continue;
                }
                if (access == null || access instanceof net.minecraft.world.level.chunk.LevelChunk) continue;
                if (!EARLY.post(level, net.minecraft.world.level.ChunkPos.asLong(x, z))) continue;
                var event = new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Load(new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(World.mcc$wrap(level), access));
                legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.MCC_CHUNK_LOADING.set(Boolean.TRUE);
                try {
                    TerrainEvents1710.exclusive(() -> forge().post(event));
                } finally {
                    legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.MCC_CHUNK_LOADING.set(Boolean.FALSE);
                }
            }
        }
    }

    /**
     * 1.7.10's player update never wrote noClip, so what a mod set at the end of one tick (PlayerTickEvent's END) held for the next tick's
     * move. {@code Player.tick} starts with {@code noPhysics = isSpectator()} now: what the mod last wrote is put back before the move.
     */
    static boolean keepNoClip(net.minecraft.world.entity.player.Player player) {
        var view = EntityBridge.existing(player);
        if (!player.noPhysics && view != null && legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$heldNoClip(view)) player.noPhysics = true;
        return false;
    }

    /** Posts LivingUpdateEvent for a living entity; true when a handler cancelled the update. */
    static boolean livingUpdate(LivingEntity l) {
        if (!wants(forge(), LivingEvent.LivingUpdateEvent.class)) return false;
        // 1.7.10 had no armor stand: every non-player living entity was a mob, and handlers act on that (a worn jetpack flies its mob)
        if (l instanceof net.minecraft.world.entity.decoration.ArmorStand) return false;
        EntityLivingBase view = (EntityLivingBase) EntityBridge.wrap(l);
        // posted before the base update set prevPos; the server placed its players with setPositionAndRotation (prevPos = pos) each tick
        boolean before = !(l instanceof net.minecraft.server.level.ServerPlayer);
        if (before) view.mcc$beginEventTick();
        boolean cancelled;
        try {
            cancelled = forge().post(new LivingEvent.LivingUpdateEvent(view));
        } finally {
            if (before) view.mcc$endEventTick();
        }
        view.mcc$syncPreviousEquipment();
        return cancelled;
    }

    /** Posts HarvestDropsEvent; handlers edit its list of stacks, and the drops are rebuilt from it. */
    private static java.util.List<net.minecraft.world.item.ItemStack> harvested(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos p,
            net.minecraft.world.level.block.state.BlockState state, java.util.List<net.minecraft.world.item.ItemStack> items,
            net.minecraft.world.entity.Entity harvester, net.minecraft.world.item.ItemStack tool) {
        java.util.ArrayList<ItemStack> stacks = new java.util.ArrayList<>();
        // iron and gold ore dropped themselves in this version: shown so, and the raw metal again if no handler touches it
        for (var item : items) {
            var before = org.kylebeep.legacyconnector.core.OldOreDrops.asBefore(state, item);
            ItemStack shown = ItemStack.mcc$wrap(before != null ? before : item);
            if (before != null && shown != null) shown.mcc$shownAsOre = true;
            stacks.add(shown);
        }
        int fortune = 0;
        boolean silk = false;
        if (!tool.isEmpty()) {
            var enchantments = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            fortune = tool.getEnchantmentLevel(enchantments.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE));
            silk = tool.getEnchantmentLevel(enchantments.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH)) > 0;
        }
        BlockEvent.HarvestDropsEvent legacy = new BlockEvent.HarvestDropsEvent(p.getX(), p.getY(), p.getZ(), World.mcc$wrap(level),
                BlockBridge.legacyBlock(state), BlockBridge.legacyMeta(state), fortune, 1.0F, stacks,
                harvester instanceof net.minecraft.world.entity.player.Player pl ? player(pl) : null, silk);
        forge().post(legacy);
        java.util.List<net.minecraft.world.item.ItemStack> out = new java.util.ArrayList<>();
        for (ItemStack s : legacy.drops) {
            if (s == null) continue;
            var modern = ItemStack.mcc$dropped(s);
            if (modern.isEmpty() || legacy.dropChance < 1.0F && level.random.nextFloat() > legacy.dropChance) continue;
            out.add(modern);
        }
        return out;
    }

    /**
     * A sapling of the modern game grows a tree: the legacy terrain bus may veto it (Forge's SaplingGrowTreeEvent, which also gated the vanilla saplings);
     * through Forge's own method, which a coremod may have put code into, so also when nobody listens.
     */
    static void saplings(net.neoforged.bus.api.IEventBus gameBus) {
        boolean saplingHooked = CoremodSites.lists("net/minecraftforge/event/terraingen/TerrainGen.saplingGrowTree(Lnet/minecraft/world/World;Ljava/util/Random;III)");
        gameBus.addListener((net.neoforged.neoforge.event.level.BlockGrowFeatureEvent e) -> {
            var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS;
            if (!saplingHooked && !wants(bus, legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.SaplingGrowTreeEvent.class)
                    || !(e.getLevel() instanceof net.minecraft.world.level.Level level) || !org.kylebeep.legacyconnector.core.Saplings.growsTree(level.getBlockState(e.getPos()))) return;
            var at = e.getPos();
            if (!legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen.saplingGrowTree(World.mcc$wrap(level),
                    new java.util.Random(e.getRandom().nextLong()), at.getX(), at.getY(), at.getZ())) e.setCanceled(true);
        });
    }

    public static void register(IEventBus gameBus) {
        CustomItemEntities1710.register(gameBus);
        DeferredGenWrites.install();
        // the legacy ore names learn the modern ore blocks once the tags are there
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOW,
                (net.neoforged.neoforge.event.TagsUpdatedEvent e) -> OreDictBridge.publishModernOres());
        // registry ids remapped (a client joining a server, or back to the frozen ids): modern-only legacy ids are derived again
        gameBus.addListener((net.neoforged.neoforge.registries.IdMappingEvent e) -> IdCache.invalidate());
        // before anything else reads the ore dictionary with the new tags
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                (net.neoforged.neoforge.event.TagsUpdatedEvent e) -> OreDictBridge.tagsChanged());
        DimensionHooks1710.register(gameBus);
        // ---- FML bus: ticks
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.dropWaitingTicks());
        gameBus.addListener((ServerTickEvent.Pre e) -> {
            if (wants(fml(), TickEvent.ServerTickEvent.class)) fml().mcc$postTick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        });
        gameBus.addListener((ServerTickEvent.Post e) -> {
            if (wants(fml(), TickEvent.ServerTickEvent.class)) fml().mcc$postTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
        });
        gameBus.addListener((LevelTickEvent.Pre e) -> worldTick(e.getLevel(), TickEvent.Phase.START));
        gameBus.addListener((LevelTickEvent.Post e) -> worldTick(e.getLevel(), TickEvent.Phase.END));
        gameBus.addListener((PlayerTickEvent.Pre e) -> {
            if (!wants(fml(), TickEvent.PlayerTickEvent.class)) return;
            var player = player(e.getEntity());
            // before EntityPlayer.onUpdate: prevPos is still the previous tick's start (on the server the player was just placed, prevPos = pos)
            boolean before = e.getEntity().level().isClientSide();
            if (before) player.mcc$beginEventTick();
            try {
                fml().post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, player));
            } finally {
                if (before) player.mcc$endEventTick();
            }
        });
        gameBus.addListener((PlayerTickEvent.Post e) -> armorTick(e.getEntity()));
        // EntityPlayerMP.onUpdate told the open container's listeners about changed slots
        gameBus.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710.tick(sp.containerMenu);
        });
        gameBus.addListener((PlayerTickEvent.Post e) -> specialArmorDisplay(e.getEntity()));
        gameBus.addListener((PlayerTickEvent.Post e) -> {
            if (EntityBridge.existing(e.getEntity()) instanceof EntityPlayer swinging) swinging.mcc$armSwingTick();
            if (wants(fml(), TickEvent.PlayerTickEvent.class)) fml().post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player(e.getEntity())));
            if (e.getEntity().level().isClientSide() && EntityBridge.existing(e.getEntity()) instanceof EntityPlayer p) p.mcc$endTick();
        });

        // ---- Forge bus: player data files (Thaumcraft keeps research in <uuid>.thaum next to the player's .dat)
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.LoadFromFile e) -> {
            loadFromFile(e.getEntity(), e.getPlayerDirectory(), e.getPlayerUUID());
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.SaveToFile e) -> {
            if (wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.SaveToFile.class)) {
                forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.SaveToFile(player(e.getEntity()),
                        e.getPlayerDirectory(), e.getPlayerUUID()));
            }
        });

        // ---- FML bus: players
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            // The single-player host's data comes from level.dat, which fires no LoadFromFile; Forge 1.7.10 fired it for the host
            // too, and mods load their own player files there (Thaumcraft's research and starting entries).
            if (!LOADED_FROM_FILE.remove(e.getEntity().getStringUUID()) && e.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp
                    && wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile.class)) {
                java.io.File dir = sp.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).toFile();
                forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile(player(sp), dir, sp.getStringUUID()));
            }
            // FML 1.7.10 completed the connection's handshake (channel pipelines told) and fired the connection event just
            // before the login event
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp && sp.connection != null) {
                var manager = legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(sp.connection.getConnection());
                var handler = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$playerNetServerHandler(
                        (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) player(sp));
                FmlChannelBridge.fireHandshake(legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.SERVER,
                        legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher.get(manager), handler);
                if (wants(fml(), legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ServerConnectionFromClientEvent.class)) {
                    fml().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ServerConnectionFromClientEvent(handler, manager));
                }
            }
            legacyconnector.v1_7_10.net.minecraftforge.common.UsernameCache.setUsername(e.getEntity().getUUID(), e.getEntity().getGameProfile().getName());
            // Baubles came before the mods that need it
            if (legacyconnector.v1_7_10.baubles.common.network.PacketHandler.mcc$isOpen()
                    && player(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP wearer) {
                legacyconnector.v1_7_10.baubles.common.event.EventHandlerNetwork.mcc$cameIn(wearer);
            }
            if (wants(fml(), PlayerEvent.PlayerLoggedInEvent.class)) fml().post(new PlayerEvent.PlayerLoggedInEvent(player(e.getEntity())));
            notifyFailures(e.getEntity());
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (wants(fml(), PlayerEvent.PlayerLoggedOutEvent.class)) fml().post(new PlayerEvent.PlayerLoggedOutEvent(player(e.getEntity())));
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp && sp.connection != null
                    && wants(fml(), legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ServerDisconnectionFromClientEvent.class)) {
                fml().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ServerDisconnectionFromClientEvent(
                        legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$playerNetServerHandler((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) player(sp)),
                        legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(sp.connection.getConnection())));
            }
        });
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking e) -> {
            if (legacyconnector.v1_7_10.baubles.common.network.PacketHandler.mcc$isOpen() && e.getTarget() instanceof net.minecraft.world.entity.player.Player seen
                    && player(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP viewer) {
                legacyconnector.v1_7_10.baubles.common.event.EventHandlerNetwork.mcc$sendAll(player(seen), viewer);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) -> {
            if (wants(fml(), PlayerEvent.PlayerRespawnEvent.class)) fml().post(new PlayerEvent.PlayerRespawnEvent(player(e.getEntity())));
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (legacyconnector.v1_7_10.baubles.common.network.PacketHandler.mcc$isOpen()
                    && player(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP wearer) {
                legacyconnector.v1_7_10.baubles.common.event.EventHandlerNetwork.mcc$sendAll(wearer, wearer);
            }
            if (wants(fml(), PlayerEvent.PlayerChangedDimensionEvent.class)) {
                var event = new PlayerEvent.PlayerChangedDimensionEvent(player(e.getEntity()), WorldProvider.dimensionId(e.getFrom()), WorldProvider.dimensionId(e.getTo()));
                // a legacy transfer posts it once its teleporter placed the player, as FML did
                var held = legacyconnector.v1_7_10.net.minecraft.server.management.ServerConfigurationManager.MCC_HELD_EVENTS.get();
                if (held != null) held.add(() -> fml().post(event));
                else fml().post(event);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent e) -> {
            if (wants(fml(), PlayerEvent.ItemCraftedEvent.class)) {
                // Legacy handlers (Grimoire of Gaia's ICraftingHandler) read the grid: hand them the real crafting container.
                legacyconnector.v1_7_10.net.minecraft.inventory.IInventory matrix = e.getInventory() instanceof net.minecraft.world.inventory.CraftingContainer cc
                        ? new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting(cc) : null;
                fml().post(new PlayerEvent.ItemCraftedEvent(player(e.getEntity()), ItemStack.mcc$wrap(e.getCrafting()), matrix));
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemSmeltedEvent e) -> {
            // the game tells again of what is left in its hand after a shift-click: nothing
            if (!e.getSmelting().isEmpty() && wants(fml(), PlayerEvent.ItemSmeltedEvent.class)) {
                fml().post(new PlayerEvent.ItemSmeltedEvent(player(e.getEntity()), ItemStack.mcc$wrap(e.getSmelting())));
            }
        });
        gameBus.addListener((ItemEntityPickupEvent.Post e) -> {
            if (e.getItemEntity() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) return; // EntityItem.onCollideWithPlayer posts its own
            if (wants(fml(), PlayerEvent.ItemPickupEvent.class)) {
                EntityItem item = (EntityItem) EntityBridge.wrap(e.getItemEntity());
                item.mcc$pickedUp(e.getOriginalStack());
                fml().post(new PlayerEvent.ItemPickupEvent(player(e.getPlayer()), item));
            }
        });

        // ---- Forge bus: interaction
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) -> {
            if (!wants(forge(), PlayerInteractEvent.class)) return;
            var p = e.getPos();
            if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
                var main = org.kylebeep.legacyconnector.core.BlockClickOnce.offHand(e.getEntity(), p);
                if (main == null) return;
                if (main.canceled()) {
                    e.setCanceled(true);
                    if (e.getLevel().isClientSide()) org.kylebeep.legacyconnector.core.AfterClick.unsent();
                }
                e.setUseBlock(main.useBlock());
                e.setUseItem(main.useItem());
                return;
            }
            PlayerInteractEvent legacy = new PlayerInteractEvent(player(e.getEntity()), PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK,
                    p.getX(), p.getY(), p.getZ(), e.getFace() == null ? -1 : e.getFace().get3DDataValue(), World.mcc$wrap(e.getLevel()));
            // handlers that trace the player's look on the server see the click's aim, as onBlockActivated does (ClickAim)
            AutoCloseable aim = org.kylebeep.legacyconnector.core.ClickAim.begin(e.getEntity(), e.getHitVec() == null ? null : e.getHitVec().getLocation());
            try {
                forge().post(legacy);
            } finally {
                org.kylebeep.legacyconnector.core.ClickAim.end(aim);
            }
            if (legacy.isCanceled()) {
                e.setCanceled(true);
                // 1.7.10's client sent nothing for a click its own handlers cancelled: the server did not hear of it (multiparts placed by the client)
                if (e.getLevel().isClientSide()) org.kylebeep.legacyconnector.core.AfterClick.unsent();
            }
            e.setUseBlock(tri(legacy.useBlock));
            e.setUseItem(tri(legacy.useItem));
            var held = e.getEntity().getMainHandItem();
            boolean passesBlock = e.getEntity().isSecondaryUseActive() && !held.isEmpty() && !held.doesSneakBypassUse(e.getLevel(), p, e.getEntity());
            org.kylebeep.legacyconnector.core.BlockClickOnce.refuseItem(e.getEntity(), p.immutable(),
                    !e.getLevel().isClientSide() && itemRefusedToo(legacy.useBlock, legacy.useItem, passesBlock));
            org.kylebeep.legacyconnector.core.BlockClickOnce.mainHand(e.getEntity(), new org.kylebeep.legacyconnector.core.BlockClickOnce.Answer(
                    e.getPos().immutable(), legacy.isCanceled(), tri(legacy.useBlock), tri(legacy.useItem)));
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> {
            if (!wants(forge(), PlayerInteractEvent.class)) return;
            if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
                // an empty main hand posted nothing this click: what is stored is an earlier click's
                var main = e.getEntity().getMainHandItem().isEmpty() ? null : org.kylebeep.legacyconnector.core.BlockClickOnce.offHand(e.getEntity(), null);
                if (main != null && main.canceled()) e.setCanceled(true);
                return;
            }
            PlayerInteractEvent legacy = clickedAir(e.getEntity());
            org.kylebeep.legacyconnector.core.AfterClick.before(() -> forge().post(legacy)); // 1.7.10 posted it before the click's packet
            boolean refused = legacy.isCanceled() || legacy.useItem == Event.Result.DENY;
            if (refused) e.setCanceled(true);
            org.kylebeep.legacyconnector.core.BlockClickOnce.mainHand(e.getEntity(), new org.kylebeep.legacyconnector.core.BlockClickOnce.Answer(
                    null, refused, net.neoforged.neoforge.common.util.TriState.DEFAULT, net.neoforged.neoforge.common.util.TriState.DEFAULT));
        });
        // 1.7.10 fired RIGHT_CLICK_AIR on the client for an empty hand too (Fisk's Heroes shoots Spider-Man's web lines on it)
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickEmpty e) -> {
            if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !wants(forge(), PlayerInteractEvent.class)) return;
            forge().post(clickedAir(e.getEntity()));
        });
        // and after an empty hand on a block that took nothing (the server heard nothing of it: nothing was sent for an empty hand in the air)
        org.kylebeep.legacyconnector.core.EmptyHandClicks.add(player -> {
            if (!wants(forge(), PlayerInteractEvent.class)) return;
            forge().post(clickedAir(player));
        });
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.v1_7_10.entity.AnimalItems1710::rightClick);
        // 1.7.10's ItemBucket posted FillBucketEvent for every bucket use (Aether II lights its portal with a water bucket on glowstone);
        // 1.21.1 has no such event, so a vanilla bucket's right click asks the legacy handlers with the block the bucket would hit
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> {
            if (!(e.getItemStack().getItem() instanceof net.minecraft.world.item.BucketItem bucket)) return;
            var player = e.getEntity();
            var level = e.getLevel();
            boolean empty = bucket == net.minecraft.world.item.Items.BUCKET;
            boolean handlers = wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.FillBucketEvent.class);
            if (!handlers && !empty) return;
            var from = player.getEyePosition();
            var to = from.add(player.getViewVector(1.0F).scale(legacyconnector.v1_7_10.net.minecraft.item.Item.mcc$reach(player(player))));
            // 1.7.10's trace (World.rayTraceBlocks with stopOnLiquid for an empty bucket): mod fluid blocks have no modern fluid state, so the
            // modern fluid clip went through them and the handlers were asked about the block below the oil or fuel
            World world = World.mcc$wrap(level);
            var mop = world.rayTraceBlocks(legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(from.x, from.y, from.z),
                    legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(to.x, to.y, to.z), empty, !empty, false);
            if (mop == null) return;
            if (!handlers) {
                mcc$fillFromLegacyFluid(e, world, mop);
                return;
            }
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.FillBucketEvent(player(player),
                    legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(e.getItemStack()), World.mcc$wrap(level), mop);
            mcc$post(player, e.getHand(), legacy);
            if (legacy.isCanceled()) {
                e.setCanceled(true);
            } else if (legacy.getResult() == Event.Result.ALLOW && legacy.result != null) {
                e.setCanceled(true);
                if (!player.getAbilities().instabuild) {
                    var inHand = e.getItemStack();
                    var filled = legacy.result.mcc$modern();
                    inHand.shrink(1);
                    if (inHand.isEmpty()) player.setItemInHand(e.getHand(), filled);
                    else if (!player.getInventory().add(filled)) player.drop(filled, false);
                }
            } else if (empty) {
                mcc$fillFromLegacyFluid(e, world, mop);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e) -> {
            if (!org.kylebeep.legacyconnector.core.LeftClicks.posted1710(e.getAction(), e.getLevel().isClientSide())) return;
            if (!wants(forge(), PlayerInteractEvent.class)) return;
            var p = e.getPos();
            PlayerInteractEvent legacy = new PlayerInteractEvent(player(e.getEntity()), PlayerInteractEvent.Action.LEFT_CLICK_BLOCK,
                    p.getX(), p.getY(), p.getZ(), e.getFace() == null ? -1 : e.getFace().get3DDataValue(), World.mcc$wrap(e.getLevel()));
            org.kylebeep.legacyconnector.core.AfterClick.before(() -> forge().post(legacy));
            if (legacy.isCanceled()) e.setCanceled(true);
            else if (!e.getLevel().isClientSide()) { // the server asked these: the block is not told of the click, or not dug
                if (legacy.useBlock == Event.Result.DENY) e.setUseBlock(TriState.FALSE);
                if (legacy.useItem == Event.Result.DENY) {
                    e.setUseItem(TriState.FALSE);
                    org.kylebeep.legacyconnector.core.LeftClicks.refuseTool(e);
                }
            }
        });

        // ---- Forge bus: blocks and worlds
        gameBus.addListener((net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) -> {
            BlockEvent.BreakEvent pending = legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$takePendingBreak();
            if (!wants(forge(), BlockEvent.BreakEvent.class)) return;
            var p = e.getPos();
            if (pending != null) {
                if (e.isCanceled()) pending.setCanceled(true);
                if (forge().post(pending)) e.setCanceled(true);
                else if (e.isCanceled()) pending.setCanceled(true);
                return;
            }
            BlockEvent.BreakEvent legacy = new BlockEvent.BreakEvent(p.getX(), p.getY(), p.getZ(), World.mcc$wrap(e.getLevel()),
                    BlockBridge.legacyBlock(e.getState()), BlockBridge.legacyMeta(e.getState()), player(e.getPlayer()));
            if (forge().post(legacy)) e.setCanceled(true);
            else if (legacy.mcc$expSet() && e.getLevel() instanceof net.minecraft.world.level.Level level) {
                org.kylebeep.legacyconnector.core.BreakExperience.set(level, p, legacy.getExpToDrop(), e.getPlayer());
            }
        });
        gameBus.addListener(net.neoforged.neoforge.event.level.BlockDropsEvent.class, org.kylebeep.legacyconnector.core.BreakExperience::onDrops);
        // Forge's Item.onBlockStartBreak (NeoForge dropped the hook): after the break event, true cancels the break. Thaumcraft's elemental
        // axe fells the tree, the shovel and the crusher dig areas, Tinkers' hammers... Blocks legacy code breaks itself are no new start.
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) -> {
            if (e.isCanceled() || START_BREAK.get() || legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$inLegacyBreak()
                    || !(e.getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
            var stack = sp.getMainHandItem();
            if (stack.isEmpty() || !(stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder holder)
                    || !(holder.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item)) return;
            START_BREAK.set(true);
            try {
                if (Shears1710.asking(e.getLevel(), e.getPos(),
                        () -> org.kylebeep.legacyconnector.v1_7_10.adapter.ItemCallbacks.blockStartBreak(item, stack, e.getPos(), sp))) e.setCanceled(true);
            } finally {
                START_BREAK.set(false);
            }
        });
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, Shears1710::beforeBreak);
        gameBus.addListener((net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent e) -> {
            boolean multi = e instanceof net.neoforged.neoforge.event.level.BlockEvent.EntityMultiPlaceEvent;
            if (!wants(forge(), BlockEvent.PlaceEvent.class) && !(multi && wants(forge(), BlockEvent.MultiPlaceEvent.class))) return;
            if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player pl)) return;
            var p = e.getPos();
            var world = World.mcc$wrap(e.getLevel());
            BlockEvent.PlaceEvent legacy;
            if (e instanceof net.neoforged.neoforge.event.level.BlockEvent.EntityMultiPlaceEvent parts) {
                // beds, doors, tall plants: Forge posted one event with every replaced block
                var snapshots = new java.util.ArrayList<legacyconnector.v1_7_10.net.minecraftforge.common.util.BlockSnapshot>();
                for (var s : parts.getReplacedBlockSnapshots()) {
                    var at = s.getPos();
                    snapshots.add(new legacyconnector.v1_7_10.net.minecraftforge.common.util.BlockSnapshot(world, at.getX(), at.getY(), at.getZ(),
                            BlockBridge.legacyBlock(s.getState()), BlockBridge.legacyMeta(s.getState()), (legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound) null));
                }
                legacy = new BlockEvent.MultiPlaceEvent(snapshots, BlockBridge.legacyBlock(e.getPlacedAgainst()), player(pl));
            } else {
                legacy = new BlockEvent.PlaceEvent(p.getX(), p.getY(), p.getZ(), world,
                        BlockBridge.legacyBlock(e.getPlacedBlock()), BlockBridge.legacyMeta(e.getPlacedBlock()), BlockBridge.legacyBlock(e.getPlacedAgainst()),
                        player(pl), ItemStack.mcc$wrap(pl.getMainHandItem()));
            }
            if (forge().post(legacy)) e.setCanceled(true);
        });
        gameBus.addListener((net.neoforged.neoforge.event.level.BlockDropsEvent e) -> {
            var p = e.getPos();
            if (!wants(forge(), BlockEvent.HarvestDropsEvent.class)) return;
            var drops = harvested(e.getLevel(), p, e.getState(), e.getDrops().stream().map(net.minecraft.world.entity.item.ItemEntity::getItem).toList(),
                    e.getBreaker(), e.getTool());
            e.getDrops().clear();
            for (var modern : drops) {
                var item = new net.minecraft.world.entity.item.ItemEntity(e.getLevel(), p.getX() + 0.5D, p.getY() + 0.5D, p.getZ() + 0.5D, modern);
                item.setDefaultPickUpDelay();
                e.getDrops().add(item);
            }
        });
        // what an explosion drops passes the handlers too: no harvester, and no drop chance, which the explosion's decay has applied
        org.kylebeep.legacyconnector.core.ExplosionDrops.add((level, p, state, items) -> wants(forge(), BlockEvent.HarvestDropsEvent.class)
                ? harvested(level, p, state, items, null, net.minecraft.world.item.ItemStack.EMPTY) : items);
        // Bone meal, as 1.7.10's ItemDye.applyBonemeal: the legacy BonemealEvent first (handlers grow the block and answer ALLOW),
        // then a legacy IGrowable block (Thaumcraft's greatwood/silverwood saplings) is fertilized directly.
        gameBus.addListener(EventBridge1710::mcc$bonemeal);
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed.class)) return;
            var pos = e.getPosition().orElse(net.minecraft.core.BlockPos.ZERO);
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed(player(e.getEntity()),
                    BlockBridge.legacyBlock(e.getState()), BlockBridge.legacyMeta(e.getState()), e.getOriginalSpeed(), pos.getX(), pos.getY(), pos.getZ());
            legacy.newSpeed = e.getNewSpeed(); // what other mods made of it so far
            if (forge().post(legacy)) e.setCanceled(true);
            else e.setNewSpeed(legacy.newSpeed);
        });
        // 1.7.10's ItemBow.onItemRightClick posted ArrowNockEvent before it looked for arrows; the modern counterpart is NeoForge's
        // ArrowNockEvent from BowItem.use (also before the ammo check). Not the item-use Start event: a handler that draws the bow itself
        // calls setItemInUse, which starts the use again and would re-post the legacy event forever (#225).
        gameBus.addListener(EventBridge1710::mcc$arrowNock);
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.ArrowLooseEvent e) -> {
            Integer charge = LOOSE_CHARGE.get();
            if (charge == null) return;
            LOOSE_CHARGE.remove();
            e.setCharge(charge);
        });
        gameBus.addListener(EventBridge1710::mcc$useHoe);
        gameBus.addListener((net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.EnderTeleportEvent.class)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.EnderTeleportEvent((EntityLivingBase) EntityBridge.wrap(e.getEntityLiving()),
                    e.getTargetX(), e.getTargetY(), e.getTargetZ(), 0.0F);
            if (forge().post(legacy)) {
                e.setCanceled(true);
            } else {
                e.setTargetX(legacy.targetX);
                e.setTargetY(legacy.targetY);
                e.setTargetZ(legacy.targetZ);
            }
        });
        // the game's own ender pearls (legacy pearls post from EntityEnderPearl.onImpact themselves)
        gameBus.addListener((net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderPearl e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.EnderTeleportEvent.class)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.EnderTeleportEvent((EntityLivingBase) EntityBridge.wrap(e.getPlayer()),
                    e.getTargetX(), e.getTargetY(), e.getTargetZ(), e.getAttackDamage());
            if (forge().post(legacy)) {
                e.setCanceled(true);
            } else {
                e.setTargetX(legacy.targetX);
                e.setTargetY(legacy.targetY);
                e.setTargetZ(legacy.targetZ);
                e.setAttackDamage(legacy.attackDamage);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.ServerChatEvent e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.ServerChatEvent.class)) return;
            var player = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) EntityBridge.wrap(e.getPlayer());
            String text = org.kylebeep.legacyconnector.v1_6_4.bridge.ChatListeners164.text(e);
            var line = org.kylebeep.legacyconnector.core.ChatLines.line(e);
            var component = line != null
                    ? new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation("%s", legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(line))
                    : new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation("chat.type.text", player.getFormattedCommandSenderName(),
                            legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.newChatWithLinks(text));
            var given = component.mcc$toModern();
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.ServerChatEvent(player, text, component);
            if (forge().post(legacy)) e.setCanceled(true);
            else org.kylebeep.legacyconnector.core.ChatLines.answer(e, given, legacy.component == null ? null : legacy.component.mcc$toModern());
        });
        org.kylebeep.legacyconnector.core.ChatLines.listen();
        gameBus.addListener((net.neoforged.neoforge.event.entity.item.ItemTossEvent e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.item.ItemTossEvent.class)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.item.ItemTossEvent((EntityItem) EntityBridge.wrap(e.getEntity()), player(e.getPlayer()));
            if (forge().post(legacy)) e.setCanceled(true);
        });
        gameBus.addListener(EventBridge1710::askPickup);
        gameBus.addListener((net.neoforged.neoforge.event.AnvilUpdateEvent e) -> {
            // Forge asked with both places filled, and gave the cost of the earlier repairs of both to start from
            if (e.getLeft().isEmpty() || e.getRight().isEmpty() || !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.AnvilUpdateEvent.class)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.AnvilUpdateEvent(ItemStack.mcc$wrap(e.getLeft()), ItemStack.mcc$wrap(e.getRight()),
                    e.getName(), org.kylebeep.legacyconnector.core.AnvilCosts.before(e));
            if (forge().post(legacy)) {
                e.setCanceled(true);
            } else if (legacy.output != null) {
                e.setOutput(legacy.output.mcc$modern());
                e.setCost((long) legacy.cost);
                e.setMaterialCost(legacy.materialCost);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Load.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            if (EARLY.consume(level, e.getChunk().getPos().toLong())) return; // posted before this chunk's decoration (earlyLoad)
            // the chunk is not fetchable yet while its load event runs: chest views must not fill loot tables (setChanged would wait for it)
            legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.MCC_CHUNK_LOADING.set(Boolean.TRUE);
            try {
                var event = new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Load(new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(World.mcc$wrap(level), e.getChunk()));
                org.kylebeep.legacyconnector.core.NeighbourUpdates.arriving(level, () -> org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(level.isClientSide(), () -> forge().post(event)));
            } finally {
                legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.MCC_CHUNK_LOADING.set(Boolean.FALSE);
            }
        });
        org.kylebeep.legacyconnector.core.UnfinishedChunks.whenLeft(EventBridge1710::chunkLeft);
        gameBus.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof net.minecraft.world.level.Level ul) EARLY.consume(ul, e.getChunk().getPos().toLong());
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Unload.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)) return;
            var event = new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Unload(new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(World.mcc$wrap(level), e.getChunk()));
            org.kylebeep.legacyconnector.core.UnloadingChunk.during(level, e.getChunk(), false,
                    () -> org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(level.isClientSide(), () -> forge().post(event)));
        });
        saplings(gameBus);
        // the colours of biomes: a lookup asks the legacy mods only once one of them listens
        forge().mcc$whenListened(legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetGrassColor.class,
                () -> org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.add(org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.Kind.GRASS, BiomeColors1710.LANE));
        forge().mcc$whenListened(legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetFoliageColor.class,
                () -> org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.add(org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.Kind.FOLIAGE, BiomeColors1710.LANE));
        forge().mcc$whenListened(legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.BiomeEvent.GetWaterColor.class,
                () -> org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.add(org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.Kind.WATER, BiomeColors1710.LANE));
        // like Save: hook the modern event only once a 1.7.10 mod listens (other mods, ByePregen and C2ME among them, look for ChunkDataEvent listeners)
        forge().mcc$whenListened(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Load.class, () -> gameBus.addListener(net.neoforged.neoforge.event.level.ChunkDataEvent.Load.class, EventBridge1710::chunkRead));
        // a modern ChunkDataEvent.Save listener makes C2ME turn off optimizations: only hook it once a 1.7.10 mod listens
        forge().mcc$whenListened(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Save.class, org.kylebeep.legacyconnector.core.UnchangedChunkSaves::listen);
        forge().mcc$whenListened(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Save.class, () -> gameBus.addListener(net.neoforged.neoforge.event.level.ChunkDataEvent.Save.class, EventBridge1710::chunkSaved));
        gameBus.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Start e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ExplosionEvent.Start.class)) return;
            World world = World.mcc$wrap(e.getLevel());
            if (forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.world.ExplosionEvent.Start(world, legacyExplosion(world, e.getExplosion())))) {
                e.setCanceled(true);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) -> explosionDetonate(e));
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck e) -> {
            // SpawnerAnimals' natural spawning alone; a mob spawner's block and a new chunk's animals were not asked for before 1.8
            if (e.getSpawnType() != net.minecraft.world.entity.MobSpawnType.NATURAL || !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent.CheckSpawn.class)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent.CheckSpawn(
                    (EntityLivingBase) EntityBridge.wrap(e.getEntity()), World.mcc$wrap(e.getLevel()), (float) e.getX(), (float) e.getY(), (float) e.getZ());
            forge().post(legacy);
            if (legacy.getResult() == Event.Result.ALLOW) e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.SUCCEED);
            else if (legacy.getResult() == Event.Result.DENY) e.setResult(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.FAIL);
        });
        gameBus.addListener(org.kylebeep.legacyconnector.v1_7_10.entity.SpecialSpawns1710::announce);
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.SpawnClusterSizeEvent e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingPackSizeEvent.class)) return;
            if (!(EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving mob)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingPackSizeEvent(mob);
            forge().post(legacy);
            if (legacy.getResult() == Event.Result.ALLOW) e.setSize(legacy.maxPackSize);
        });
        // the value so far, not getFovModifier(): that one lacks the player's "FOV Effects" setting and what other mods changed, and writing it back
        // dropped both as soon as one legacy mod listened
        gameBus.addListener((net.neoforged.neoforge.client.event.ComputeFovModifierEvent e) -> {
            float before = e.getNewFovModifier();
            if (wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.FOVUpdateEvent.class)
                    && player(e.getPlayer()) instanceof legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP sp) {
                var legacy = new legacyconnector.v1_7_10.net.minecraftforge.client.event.FOVUpdateEvent(sp, before);
                forge().post(legacy);
                if (Float.isFinite(legacy.newfov)) e.setNewFovModifier(legacy.newfov);
            }
            org.kylebeep.legacyconnector.client.OldBowZoom.after1710(e, before);
        });
        // a mod dimension's generator belongs to the level that loads with it (two levels of one id: the named key and the old dim_<id>),
        // bound before the mods' WorldEvent.Load
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (LevelEvent.Load e) -> {
            if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel sl
                    && sl.getChunkSource().getGenerator() instanceof org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator g) g.bind(sl);
        });
        // which folder the mods get for a dimension is decided while a new one has no files yet (SaveFolders), whenever they ask first
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (LevelEvent.Load e) -> {
            if (!(e.getLevel() instanceof net.minecraft.server.level.ServerLevel sl)) return;
            Integer id = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(sl.dimension().location());
            if (id != null && !org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.placeholderId(id)
                    && World.mcc$wrap(sl) instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldServer w) w.getChunkSaveLocation();
        });
        org.kylebeep.legacyconnector.core.WeatherStep.register(gameBus, new OwnWeather1710());
        gameBus.addListener((LevelEvent.Load e) -> worldEvent(e.getLevel(), WorldEvent.Load::new));
        gameBus.addListener((LevelEvent.Unload e) -> {
            worldEvent(e.getLevel(), WorldEvent.Unload::new);
            if (e.getLevel() instanceof net.minecraft.world.level.Level level && level.isClientSide()) org.kylebeep.legacyconnector.core.LoadedChunks.ended(level);
        });
        gameBus.addListener((LevelEvent.Save e) -> worldEvent(e.getLevel(), WorldEvent.Save::new));
        gameBus.addListener((LevelEvent.CreateSpawnPosition e) -> {
            if (wants(forge(), WorldEvent.CreateSpawnPosition.class)) {
                World world = World.mcc$wrap(e.getLevel());
                legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings;
                try {
                    settings = new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings(world.getWorldInfo());
                } catch (RuntimeException ex) {
                    settings = new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings();
                }
                if (forge().post(new WorldEvent.CreateSpawnPosition(world, settings))) {
                    e.setCanceled(true);
                    return;
                }
            }
            // then, as WorldServer.createSpawnPosition went on: a legacy world type's own biome provider picks the spawn
            if (!e.isCanceled() && e.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                    && LegacySpawn1710.create(level, e.getSettings())) e.setCanceled(true);
        });

        // ---- Forge bus: entities
        EnteringChunk1710.register(gameBus);
        // Chunk.onChunkLoad told every entity it had read before it added them to the world
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts::readWithItsChunk);
        gameBus.addListener((EntityJoinLevelEvent e) -> {
            // lightning went to addWeatherEffect, which posted nothing in 1.7.10
            if (!wants(forge(), EntityJoinWorldEvent.class) || e.getEntity() instanceof net.minecraft.world.entity.LightningBolt) return;
            if (org.kylebeep.legacyconnector.core.EventRules.joinCancels(
                    forge().post(new EntityJoinWorldEvent(EntityBridge.wrap(e.getEntity()), World.mcc$wrap(e.getLevel()))),
                    e.getEntity() instanceof net.minecraft.world.entity.player.Player)) e.setCanceled(true);
        });
        // World.onEntityAdded / onEntityRemoved told every IWorldAccess of the world
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (EntityJoinLevelEvent e) -> {
            if (e.isCanceled() || !World.mcc$anyListener) return;
            World world = World.mcc$wrap(e.getLevel());
            if (world != null && world.mcc$hasListeners()) world.onEntityAdded(EntityBridge.wrap(e.getEntity()));
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> {
            if (!World.mcc$anyListener) return;
            World world = World.mcc$wrap(e.getLevel());
            if (world != null && world.mcc$hasListeners()) world.onEntityRemoved(EntityBridge.wrap(e.getEntity()));
        });
        org.kylebeep.legacyconnector.core.PlayerLivingUpdate.add(EventBridge1710::keepNoClip);
        // 1.7.10 posted LivingUpdateEvent first thing in EntityLivingBase.onUpdate, after the start of the player's own update, so a
        // handler's noClip or motion held for that tick's move: players get the event from Player.tick's super.tick() call
        // (PlayerLivingUpdateMixin), every other living entity before its tick.
        org.kylebeep.legacyconnector.core.PlayerLivingUpdate.add(EventBridge1710::livingUpdate);
        // a rider that is not a player is ticked without the event
        org.kylebeep.legacyconnector.core.PassengerTicks.add(e -> e instanceof LivingEntity l
                && !(e instanceof net.minecraft.world.entity.player.Player) && livingUpdate(l));
        gameBus.addListener((EntityTickEvent.Pre e) -> {
            if (!(e.getEntity() instanceof LivingEntity l) || l instanceof net.minecraft.world.entity.player.Player) return;
            if (livingUpdate(l)) e.setCanceled(true);
        });
        gameBus.addListener((EntityTickEvent.Post e) -> {
            // the next LivingUpdateEvent's prevPos (hosts and client players remember their own; no view is made here)
            if (!(e.getEntity() instanceof LivingEntity) || e.getEntity() instanceof net.minecraft.world.entity.player.Player
                    || !wants(forge(), LivingEvent.LivingUpdateEvent.class)) return;
            if (EntityBridge.existing(e.getEntity()) instanceof EntityLivingBase view && !view.mcc$hosted()) view.mcc$endTick();
        });
        // at the head of hurt, for every attempt on both sides, as attackEntityFrom started
        org.kylebeep.legacyconnector.core.AttackChecks.add((victim, source, amount) -> wants(forge(), LivingAttackEvent.class)
                && forge().post(new LivingAttackEvent((EntityLivingBase) EntityBridge.wrap(victim), legacySource(source), amount)));
        gameBus.addListener((LivingIncomingDamageEvent e) -> {
            boolean hurt = wants(forge(), LivingHurtEvent.class);
            if (!hurt) return;
            EntityLivingBase victim = (EntityLivingBase) EntityBridge.wrap(e.getEntity());
            DamageSource source = legacySource(e.getSource());
            var hit = e.getEntity();
            boolean cooling = org.kylebeep.legacyconnector.core.HurtCooldown.cooling(hit.invulnerableTime,
                    e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN));
            float last = cooling ? ((org.kylebeep.legacyconnector.mixin.LivingEntityHurtAccess) hit).legacyconnector$lastHurt() : 0.0F;
            float taken = org.kylebeep.legacyconnector.core.HurtCooldown.posted(e.getAmount(), cooling, last);
            if (hurt && taken > 0.0F) {
                // 1.7.10 posts LivingHurtEvent after it set the victim's hurt-resistance time and last damage, so a handler that damages the
                // victim again (a curse hitting it for extra) is turned away unless it hits harder; modern posts the incoming event before
                // that bookkeeping, so the handler would recurse until the stack overflowed.
                var active = HURT_ACTIVE.get();
                Float outer = active.get(e.getEntity());
                if (outer != null && e.getAmount() <= outer) {
                    e.setCanceled(true);
                    return;
                }
                active.put(e.getEntity(), e.getAmount());
                try {
                    LivingHurtEvent legacy = new LivingHurtEvent(victim, source, taken);
                    // a cancelled LivingHurtEvent only skipped damageEntity in 1.7.10: the hurt-resistance time, the hurt animation and the
                    // knockback of the hit stood (armour that absorbs whole hits still grants i-frames), so the hit goes on with no damage
                    if (forge().post(legacy)) e.setAmount(org.kylebeep.legacyconnector.core.HurtCooldown.back(0.0F, cooling, last));
                    else e.setAmount(org.kylebeep.legacyconnector.core.HurtCooldown.back(legacy.ammount, cooling, last));
                } finally {
                    if (outer == null) active.remove(e.getEntity());
                    else active.put(e.getEntity(), outer);
                }
            }
        });
        // Forge's ISpecialArmor: worn pieces that absorb damage by their own rules (ProjectE's matter armour: 80% less damage, none from
        // lava, drowning or mobs) take their share before the modern armour maths runs on what is left.
        // 1.7.10 sword blocking: a player blocking with a legacy item (EnumAction.block) takes (1 + damage) / 2 of any damage armour can stop,
        // from every side, after LivingHurtEvent and before armour; modern would turn the item into a shield that stops frontal hits whole
        gameBus.addListener((LivingIncomingDamageEvent e) -> legacyBlock(e));
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent e) -> {
            if (legacyBlocking(e.getEntity())) e.setBlocked(false);
        });
        gameBus.addListener((LivingIncomingDamageEvent e) -> specialArmor(e));
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) -> wearLegacyArmor(e));
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (!wants(forge(), LivingDeathEvent.class)) return;
            if (forge().post(new LivingDeathEvent((EntityLivingBase) EntityBridge.wrap(e.getEntity()), legacySource(e.getSource())))) e.setCanceled(true);
        });
        // a mob a mod moved into a proxy world (worldObj = its own WorldServer subclass, MineFactory's grinder) drops its loot and experience
        // there: the proxy's spawnEntityInWorld receives them, as the 1.7.10 death code spawned them through the entity's worldObj
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.entity.living.LivingDropsEvent e) -> {
            var view = EntityBridge.knownView(e.getEntity());
            if (view == null || view.mcc$worldProxy == null) return;
            var proxy = view.mcc$worldProxy;
            for (var item : new ArrayList<>(e.getDrops())) {
                if (EntityBridge.wrap(item) instanceof EntityItem legacyItem) proxy.spawnEntityInWorld(legacyItem);
            }
            e.setCanceled(true);
        });
        gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent e) -> {
            var view = EntityBridge.knownView(e.getEntity());
            if (view == null || view.mcc$worldProxy == null || e.getDroppedExperience() <= 0) return;
            var m = e.getEntity();
            view.mcc$worldProxy.spawnEntityInWorld(new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb(view.mcc$worldProxy, m.getX(), m.getY(), m.getZ(), e.getDroppedExperience()));
            e.setDroppedExperience(0);
        });
        gameBus.addListener(Drops1710::onDrops);
        gameBus.addListener(EventBridge1710::mcc$useStart);
        gameBus.addListener(EventBridge1710::mcc$useTick);
        gameBus.addListener(EventBridge1710::mcc$useStop);
        gameBus.addListener(EventBridge1710::mcc$useFinish);
        // 1.7.10 posted Watch after the chunk packet was sent and mods send their tile entities' data from it (IC2's initial data):
        // NeoForge's Watch fires while the chunk is only queued (the client does not know it yet), its Sent fires right after the packet.
        gameBus.addListener((net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkWatchEvent.Watch.class)) return;
            if (!(EntityBridge.wrap(e.getPlayer()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player)) return;
            forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkWatchEvent.Watch(
                    new legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair(e.getPos().x, e.getPos().z), player));
        });
        gameBus.addListener((net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkWatchEvent.UnWatch.class)) return;
            if (!(EntityBridge.wrap(e.getPlayer()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player)) return;
            forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkWatchEvent.UnWatch(
                    new legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair(e.getPos().x, e.getPos().z), player));
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone e) -> {
            if (EntityBridge.wrap(e.getOriginal()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP before
                    && EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP now) {
                legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$keepHandler(before, now);
                if (!e.isWasDeath() && before.mcc$hasExtended()) now.mcc$takeOverExtended(before);
            }
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.Clone.class)) return;
            if (!(EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer now)) return;
            if (!(EntityBridge.wrap(e.getOriginal()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer before)) return;
            forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.Clone(now, before, e.isWasDeath()));
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDestroyItemEvent.class)) return;
            if (!(EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player)) return;
            forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerDestroyItemEvent(player, ItemStack.mcc$wrap(e.getOriginal())));
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) -> {
            var held = e.getItemStack();
            // Legacy shears shear entities through their own itemInteractionForEntity; this is for the vanilla shears.
            if (!(held.getItem() instanceof net.minecraft.world.item.ShearsItem) || e.getLevel().isClientSide()) return;
            if (e.getTarget() instanceof net.minecraft.world.entity.Shearable) return; // the modern entities shear themselves
            if (!(EntityBridge.wrap(e.getTarget()) instanceof legacyconnector.v1_7_10.net.minecraftforge.common.IShearable shearable)) return;
            try {
                var target = e.getTarget();
                var view = World.mcc$wrap(e.getLevel());
                ItemStack tool = ItemStack.mcc$wrap(held);
                int x = target.getBlockX();
                int y = target.getBlockY();
                int z = target.getBlockZ();
                if (!shearable.isShearable(tool, view, x, y, z)) return;
                var sheared = shearable.onSheared(tool, view, x, y, z, legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(
                        legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.fortune.effectId, tool));
                if (sheared != null) {
                    for (ItemStack s : sheared) {
                        var modern = s == null ? net.minecraft.world.item.ItemStack.EMPTY : s.mcc$modern();
                        if (modern.isEmpty()) continue;
                        var drop = new net.minecraft.world.entity.item.ItemEntity(e.getLevel(), target.getX(), target.getY() + 1.0D, target.getZ(), modern);
                        drop.setDeltaMovement(drop.getDeltaMovement().add((e.getLevel().random.nextFloat() - e.getLevel().random.nextFloat()) * 0.1F, e.getLevel().random.nextFloat() * 0.05F,
                                (e.getLevel().random.nextFloat() - e.getLevel().random.nextFloat()) * 0.1F));
                        drop.setDefaultPickUpDelay();
                        e.getLevel().addFreshEntity(drop);
                    }
                }
                held.hurtAndBreak(1, e.getEntity(), net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                e.setCanceled(true);
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Shears").warn("Shearing {} failed: {}", e.getTarget(), ex.toString());
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract e) -> {
            if (!wants(forge(), EntityInteractEvent.class)) return;
            if (org.kylebeep.legacyconnector.core.EntityClickOnce.canceled(e.getEntity(), e.getTarget(), e.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND,
                    () -> forge().post(new EntityInteractEvent(player(e.getEntity()), EntityBridge.wrap(e.getTarget()))))) e.setCanceled(true);
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingFallEvent e) -> {
            if (!wants(forge(), LivingFallEvent.class)) return;
            LivingFallEvent legacy = new LivingFallEvent((EntityLivingBase) EntityBridge.wrap(e.getEntity()), e.getDistance());
            if (forge().post(legacy)) e.setCanceled(true);
            else e.setDistance(legacy.distance);
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent e) -> {
            if (!wants(forge(), LivingEvent.LivingJumpEvent.class)) return;
            if (EntityBridge.wrap(e.getEntity()) instanceof EntityLivingBase living) {
                forge().post(new LivingEvent.LivingJumpEvent(living));
            }
        });

        gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingHealEvent e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingHealEvent.class)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingHealEvent((EntityLivingBase) EntityBridge.wrap(e.getEntity()), e.getAmount());
            if (forge().post(legacy)) e.setCanceled(true);
            else e.setAmount(legacy.amount);
        });

        org.kylebeep.legacyconnector.core.LegacyArrowKnockback.register(gameBus);

        // ---- server lifecycle -> @Mod.EventHandler methods
        gameBus.addListener((ServerAboutToStartEvent e) -> Platform1710.dispatchServer(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.SERVER_ABOUT_TO_START,
                () -> new FMLServerAboutToStartEvent(MinecraftServer.mcc$wrap(e.getServer()))));
        gameBus.addListener((ServerStartingEvent e) -> Platform1710.dispatchServer(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.SERVER_STARTING,
                () -> new FMLServerStartingEvent(MinecraftServer.mcc$wrap(e.getServer()))));
        gameBus.addListener((ServerStartedEvent e) -> Platform1710.dispatchServer(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.SERVER_STARTED,
                () -> new FMLServerStartedEvent()));
        gameBus.addListener((ServerStoppingEvent e) -> Platform1710.dispatchServer(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.SERVER_STOPPING,
                () -> new FMLServerStoppingEvent()));
        gameBus.addListener((ServerStoppedEvent e) -> Platform1710.dispatchServer(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.SERVER_STOPPED,
                () -> new FMLServerStoppedEvent()));
        // DragonAPI's own events, which its coremod posted from patched vanilla code (mod-specific, removable)
        org.kylebeep.legacyconnector.v1_7_10.compat.dragonapi.DragonApiEvents.register(gameBus);
        PlayerSwaps1710.register(gameBus); // a coremod's subclass of the player class: its overrides are forwarded from the modern player
        CoremodSites.register(gameBus); // hooks of legacy coremods in Minecraft's own classes, replayed generically
        org.kylebeep.legacyconnector.v1_7_10.compat.fiskheroes.FiskHeroesHooks.register(gameBus);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_6_4.compat.craftingdead.CraftingDeadPlayers.register(gameBus);
    }

    /**
     * How far a render tick handler moved the own player's eye for this frame ({@code eyeHeight}). 1.7.10's camera stood at posY and never read that field
     * (EntityRenderer.orientCamera); the modern camera follows the eye of the last ticks. A mod that lowers the player's posY for the frame and gives the eye its
     * normal height back meanwhile (Morph) had its camera lowered twice, into the ground. Taken from the mod's field: the modern eye stays below the body's height.
     */
    private static float frameEye;

    public static float frameEye() {
        return frameEye;
    }

    /**
     * FML's RenderTickEvent.Phase.START: posted at {@code RenderFrameEvent.Pre}, before world &amp; camera rendering, so
     * mods that steer entities or update camera/render-view state here take effect in the same frame.
     */
    public static void renderTickStart(float partial) {
        frameShiftY = 0;
        frameEye = 0;
        if (!wants(fml(), TickEvent.RenderTickEvent.class) || org.kylebeep.legacyconnector.core.client.LegacyRenderTicks.transitionFrame()) return; // not in a world change's frames (LegacyRenderTicks)
        net.minecraft.world.entity.Entity local = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.localPlayer();
        var own = local == null ? null : EntityBridge.wrap(local);
        float eye = own instanceof EntityPlayer p ? EntityPlayer.mcc$get$eyeHeight(p) : 0;
        try {
            fml().post(new TickEvent.RenderTickEvent(TickEvent.Phase.START, partial));
            if (own instanceof EntityPlayer p) frameEye = EntityPlayer.mcc$get$eyeHeight(p) - eye;
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Hud").warn("A render tick handler failed: {}", e.toString());
        }
    }

    /**
     * Fallback for FML's RenderTickEvent.Phase.END when no HUD pass ran (e.g., while a screen is open).
     */
    public static void renderTickEndNoGui(float partial) {
        if (!wants(fml(), TickEvent.RenderTickEvent.class) || org.kylebeep.legacyconnector.core.client.LegacyRenderTicks.transitionFrame()) return; // not in a world change's frames (LegacyRenderTicks)
        try {
            fml().post(new TickEvent.RenderTickEvent(TickEvent.Phase.END, partial));
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Hud").warn("A render tick handler failed: {}", e.toString());
        }
    }

    /**
     * FML's RenderTickEvent: posted once per frame at the start and the end of the HUD pass, inside a GUI render frame so the
     * legacy drawing that mods do from it (oxygen and radiation meters, custom HUDs) has somewhere to draw.
     */
    public static void renderTick(TickEvent.Phase phase, float partial, net.minecraft.client.gui.GuiGraphics graphics) {
        if (!wants(fml(), TickEvent.RenderTickEvent.class) || org.kylebeep.legacyconnector.core.client.LegacyRenderTicks.transitionFrame()) return; // not in a world change's frames (LegacyRenderTicks)
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginGui(graphics);
        net.minecraft.world.entity.Entity local = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.localPlayer(); // via a client class: the verifier would load LocalPlayer on a server
        double before = 0;
        legacyconnector.v1_7_10.net.minecraft.entity.Entity legacyLocal = null;
        if (phase == TickEvent.Phase.START && local != null && EntityBridge.wrap(local) instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity le) {
            legacyLocal = le;
            before = le.mcc$y();
        }
        try {
            fml().post(new TickEvent.RenderTickEvent(phase, partial));
            if (legacyLocal != null) frameShiftY = legacyLocal.mcc$y() - before;
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Hud").warn("A render tick handler failed: {}", e.toString());
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
        }
    }

    /**
     * How far RenderTickEvent START handlers moved the local player's legacy posY (they undo it at END). 1.7.10 posted START before the
     * world was drawn, so the shift held while the player was drawn: the camera, the player and RenderManager.renderPosY all moved with
     * it (Morph lowers the eye to the mob's eye height this way, and draws the morph at ySize above posY - renderPosY). Here START comes
     * at the HUD, where moving the real entity would be seen by nothing; the shift is kept and applied to renderPosY while the local
     * player's render events are posted, so those handlers get the same difference between posY and renderPosY as they had.
     */
    private static double frameShiftY;
    private static double viewerShiftY;

    private static legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer legacyRenderPlayer;

    /** The one legacy player renderer handed to RenderPlayerEvent handlers. */
    private static synchronized legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer legacyRenderPlayer() {
        if (legacyRenderPlayer == null) legacyRenderPlayer = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.instance.mcc$playerRenderer();
        return legacyRenderPlayer;
    }

    /** The legacy PlayerUseItemEvent (kind 0 start, 1 tick, 2 stop, 3 finish) for a player using an item, or null when nothing listens. */
    private static legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent playerUse(
            net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent e, int kind) {
        if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player)) return null;
        Class<? extends legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent> type = switch (kind) {
            case 0 -> legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Start.class;
            case 1 -> legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Tick.class;
            case 2 -> legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Stop.class;
            default -> legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish.class;
        };
        if (!wants(forge(), type)) return null;
        if (!(EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player)) return null;
        ItemStack stack = ItemStack.mcc$wrap(e.getItem());
        int duration = e.getDuration();
        return switch (kind) {
            case 0 -> new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Start(player, stack, duration);
            case 1 -> new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Tick(player, stack, duration);
            case 2 -> new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Stop(player, stack, duration);
            default -> new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerUseItemEvent.Finish(player, stack, duration,
                    ItemStack.mcc$wrap(((net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish) e).getResultStack()));
        };
    }

    /** The legacy RenderLivingEvent for an entity about to be drawn, or null when nothing listens or the entity has no legacy view. */
    private static legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent livingRenderEvent(net.minecraft.world.entity.LivingEntity entity, boolean pre,
            double[] at) {
        boolean wanted = wants(forge(), pre ? legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Pre.class
                : legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Post.class);
        if (!wanted) return null;
        if (!(EntityBridge.wrap(entity) instanceof EntityLivingBase living)) return null;
        double x = at[0], y = at[1], z = at[2];
        var renderer = livingRenderer(living);
        return pre ? new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Pre(living, renderer, x, y, z)
                : new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Post(living, renderer, x, y, z);
    }

    private static final java.util.Map<Class<?>, legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RendererLivingEntity> LIVING_RENDERERS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The renderer a 1.7.10 RenderLivingEvent carries: the legacy one registered for the entity, else one stand-in per entity class (a
     * modern entity draws with its modern renderer, but 1.7.10 events always carried one: ChromatiCraft swaps the slime renderer's model
     * and threw on null for every slime drawn).
     */
    private static legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RendererLivingEntity livingRenderer(EntityLivingBase living) {
        try {
            if (legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.instance.getEntityRenderObject(living)
                    instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RendererLivingEntity r) return r;
        } catch (RuntimeException | LinkageError e) {
            // a stand-in
        }
        return LIVING_RENDERERS.computeIfAbsent(living.getClass(),
                c -> new legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RendererLivingEntity(null, 0.5F) {
                    @Override
                    protected legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
                        return null;
                    }
                });
    }

    /**
     * The 1.7.10 render position (relative to the camera) of an entity whose modern render event carries this pose: in the world the
     * pose is the camera-relative translation alone (the view rotation is elsewhere); in a GUI (the inventory's player) it is scaled,
     * and 1.7.10 drew such entities at 0, 0, 0.
     */
    /**
     * Where a level render puts the entity: its offset from the camera and a flag (index 3) set when the pose is the entity's world pose,
     * or {0, 0, 0, 0} for any other render (the inventory's player, a model preview). The pose may carry a scale (other mods scale the
     * entity before the event) so the diagonal is no test; the translation either is the entity's offset from the camera, with or without the
     * renderer's own offset (a crouching player), or it is not. See {@link org.kylebeep.legacyconnector.v1_7_10.client.LegacyRenderPlace}.
     */
    private static double[] legacyRenderPos(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.world.entity.Entity entity, float partial) {
        return legacyRenderPos(pose.last().pose(), entity, partial);
    }

    private static double[] legacyRenderPos(org.joml.Matrix4f m, net.minecraft.world.entity.Entity entity, float partial) {
        var cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double x = net.minecraft.util.Mth.lerp(partial, entity.xOld, entity.getX()) - cam.x;
        double y = net.minecraft.util.Mth.lerp(partial, entity.yOld, entity.getY()) - cam.y;
        double z = net.minecraft.util.Mth.lerp(partial, entity.zOld, entity.getZ()) - cam.z;
        double sink = entity instanceof net.minecraft.client.player.LocalPlayer own && own.isShiftKeyDown()
                ? org.kylebeep.legacyconnector.v1_7_10.client.LegacyRenderPlace.OWN_PLAYER_SNEAK : 0;
        return org.kylebeep.legacyconnector.v1_7_10.client.LegacyRenderPlace.find(new net.minecraft.world.phys.Vec3(m.m30(), m.m31(), m.m32()),
                new net.minecraft.world.phys.Vec3(x, y, z), renderOffset(entity, partial), entity instanceof net.minecraft.client.player.AbstractClientPlayer, sink);
    }

    /** The place RenderLivingEvents had: 1.7.10 posted them after RenderPlayer had lowered another sneaking player, the RenderPlayerEvents before. */
    private static double[] legacyLivingPos(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.world.entity.Entity entity, float partial) {
        return legacyLivingPos(pose.last().pose(), entity, partial);
    }

    private static double[] legacyLivingPos(org.joml.Matrix4f pose, net.minecraft.world.entity.Entity entity, float partial) {
        double[] at = legacyRenderPos(pose, entity, partial);
        return entity instanceof net.minecraft.client.player.AbstractClientPlayer && !(entity instanceof net.minecraft.client.player.LocalPlayer) && entity.isShiftKeyDown()
                ? org.kylebeep.legacyconnector.v1_7_10.client.LegacyRenderPlace.lowered(at, org.kylebeep.legacyconnector.v1_7_10.client.LegacyRenderPlace.OTHER_PLAYER_SNEAK) : at;
    }

    private static <T extends net.minecraft.world.entity.Entity> net.minecraft.world.phys.Vec3 renderOffset(T entity, float partial) {
        // an enderman's is a new random shake at every call
        if (entity instanceof net.minecraft.world.entity.monster.EnderMan) return net.minecraft.world.phys.Vec3.ZERO;
        return net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity).getRenderOffset(entity, partial);
    }

    /**
     * How far 1.7.10's drawing origin is from the camera for a world render ({@code at[3]} set): zero in first person; in third person the
     * origin stays at the viewing player (see {@link org.kylebeep.legacyconnector.v1_7_10.client.RenderEvents1710#legacyOrigin}), so a
     * handler that offsets by the player's position drew behind the camera. The events' x, y, z are relative to that origin.
     */
    private static double[] originShift(double[] at, float partial) {
        if (at.length <= 3 || at[3] == 0) return new double[3];
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        var shift = org.kylebeep.legacyconnector.v1_7_10.client.RenderEvents1710.legacyOrigin(camera, partial).subtract(camera.getPosition());
        return new double[] {shift.x, shift.y, shift.z};
    }

    /**
     * Posts a legacy render event with the drawing context its listeners expect: 1.7.10 fired these inside the entity renderer, with
     * the GL matrix at the camera and the entity at x, y, z, and listeners draw there (Witchery cancels the player's render and
     * draws its werewolf, wolf or bat form instead, which drew nothing without a context). The modern pose is at the entity, so it
     * is moved back to the camera first.
     */
    private static boolean postInWorld(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event event, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, double[] at, double[] shift) {
        return postInWorld(event, pose, buffers, light, at, shift, null, null);
    }

    /**
     * Also reads the matrix before the handlers ran and as they left it into {@code frames} (null: not asked). {@code start}: the matrix the handlers find
     * in place of the plain camera one, what an earlier event's handlers left (null: the camera).
     */
    private static boolean postInWorld(legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event event, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, double[] at, double[] shift,
            org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame[] frames, org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame start) {
        pose.pushPose();
        if (start != null) {
            start.put(pose);
        } else if (at.length > 3 && at[3] != 0) {
            // back to the camera, unscaled and unrotated: 1.7.10 events were posted with the GL matrix at the camera
            pose.last().pose().identity();
            pose.last().normal().identity();
            pose.translate(shift[0], shift[1], shift[2]);
        } else {
            pose.translate(-at[0], -at[1], -at[2]);
        }
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        // 1.7.10 posted these outside the glDisable(GL_CULL_FACE) around the model: see-through shields drawn from both sides came out twice as strong
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setCull(true);
        double renderPosX = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.renderPosX;
        double renderPosY = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.renderPosY;
        double renderPosZ = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.renderPosZ;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderEvents1710.renderPosition(
                new net.minecraft.world.phys.Vec3(renderPosX, renderPosY - viewerShiftY, renderPosZ)); // the origin already, as the pose
        if (frames != null) frames[0] = org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame.of(pose);
        try {
            boolean canceled = forge().post(event);
            // before the frame ends, which pops what the handlers left pushed
            if (frames != null) frames[1] = org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame.of(pose);
            return canceled;
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderEvents1710.renderPosition(new net.minecraft.world.phys.Vec3(renderPosX, renderPosY, renderPosZ));
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
            pose.popPose();
        }
    }

    /**
     * What a RenderPlayerEvent.Pre handler did to the legacy player model's parts ({@code showModel = false}: Legends' Kiryu hides the whole biped
     * and draws its own mech; or the part moved away) carries over to the modern model the game draws; the game sets every part visible again at the start of each render.
     */
    private static void syncHiddenParts(net.minecraft.client.model.PlayerModel<?> model,
            legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped legacy) {
        if (legacy == null) return;
        if (gone(legacy.bipedHead)) model.head.visible = false;
        if (gone(legacy.bipedHeadwear)) model.hat.visible = false;
        if (gone(legacy.bipedBody)) {
            model.body.visible = false;
            model.jacket.visible = false;
        }
        if (gone(legacy.bipedRightArm)) {
            model.rightArm.visible = false;
            model.rightSleeve.visible = false;
        }
        if (gone(legacy.bipedLeftArm)) {
            model.leftArm.visible = false;
            model.leftSleeve.visible = false;
        }
        if (gone(legacy.bipedRightLeg)) {
            model.rightLeg.visible = false;
            model.rightPants.visible = false;
        }
        if (gone(legacy.bipedLeftLeg)) {
            model.leftLeg.visible = false;
            model.leftPants.visible = false;
        }
    }

    /** Hidden, or moved out of sight: Fisk's Superheroes sets {@code offsetY} to 256 blocks on every part of a player inside a suit that covers him. */
    private static boolean gone(legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer part) {
        return part.isHidden || !part.showModel || org.kylebeep.legacyconnector.client.LegacyArmorPose.outOfSight(part.offsetX, part.offsetY, part.offsetZ);
    }

    /** The player whose RenderPlayerEvent.Pre left a mod's own hat part in the legacy model (render thread only; cleared by the Post event). */
    private static net.minecraft.world.entity.player.Player replacedHatPlayer;

    /**
     * A {@code RenderPlayerEvent.Pre} handler that put its own part in {@code bipedHeadwear} (a suit's smaller hat that stays inside the helmet,
     * #151) had 1.7.10 draw that part in the hat's place with the skin bound. The modern hat is hidden for that player (see the Pre listener) and the
     * part is drawn here, in the model's space, posed as the modern head.
     */
    public static void drawReplacedHat(net.minecraft.world.entity.player.Player player, net.minecraft.client.model.PlayerModel<?> model,
            com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        if (replacedHatPlayer != player || !(player instanceof net.minecraft.client.player.AbstractClientPlayer skinned)) return;
        var renderer = legacyRenderPlayer();
        if (!legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$hatReplaced(renderer.modelBipedMain)) return;
        var part = renderer.modelBipedMain.bipedHeadwear;
        // the skin's hat layer switched off in the skin options stays off
        if (part.isHidden || !part.showModel || player.isInvisible() || !skinned.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.HAT)) return;
        var head = model.head;
        part.rotateAngleX = head.xRot;
        part.rotateAngleY = head.yRot;
        part.rotateAngleZ = head.zRot;
        part.rotationPointX = head.x;
        part.rotationPointY = head.y;
        part.rotationPointZ = head.z;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, buffers, light,
                net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(player, 0.0F));
        try {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.bindModernSkin(skinned.getSkin().texture()); // 64x64, the part's boxes are 64x32
            part.render(0.0625F);
        } catch (RuntimeException | LinkageError ex) {
            if (hatFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("A mod's own hat part failed to draw", ex);
        } finally {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.endModernSkin();
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
        }
    }

    private static int hatFailures;

    /** The entity whose RenderLivingEvent.Specials.Pre was posted and not cancelled, until its Post (render thread only). */
    private static net.minecraft.world.entity.LivingEntity specialsOpen;

    /**
     * RenderLivingEvent.Specials.Pre around the name tag: 1.7.10 posted it after the model for every living entity, whether or not it had a tag to show,
     * and drew no tag when a handler cancelled it. Post follows in {@link #endSpecials}. An entity its own legacy renderer drew has had both events there.
     */
    private static void nameTag(net.neoforged.neoforge.client.event.RenderNameTagEvent e) {
        specialsOpen = null;
        if (!(e.getEntity() instanceof net.minecraft.world.entity.LivingEntity entity)) return;
        if (e.getEntityRenderer() instanceof org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityRenderer) {
            if (legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RendererLivingEntity.mcc$takeTagHidden(entity)) e.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
            return;
        }
        if (!(e.getEntityRenderer() instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?>)) return; // no Post would follow
        boolean pre = wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre.class);
        if (!pre && !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Post.class)) return;
        if (pre && postSpecials(entity, true, e.getPartialTick(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight())) {
            e.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
        } else {
            specialsOpen = entity;
        }
    }

    private static void endSpecials(net.neoforged.neoforge.client.event.RenderLivingEvent.Post<?, ?> e) {
        boolean open = specialsOpen == e.getEntity();
        specialsOpen = null;
        if (open && wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Post.class)) {
            postSpecials(e.getEntity(), false, e.getPartialTick(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
        }
    }

    private static boolean postSpecials(net.minecraft.world.entity.LivingEntity entity, boolean pre, float partial, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        if (!(EntityBridge.wrap(entity) instanceof EntityLivingBase living)) return false;
        // still inside what a RenderLivingEvent.Pre handler left: the mob's place is the one before it, the matrix the one it left
        var held = org.kylebeep.legacyconnector.core.client.CarriedPoses.held(pose);
        double[] at = legacyLivingPos(held == null ? pose.last().pose() : held.own(), entity, partial);
        double[] shift = originShift(at, partial);
        double x = at[0] - shift[0], y = at[1] - shift[1], z = at[2] - shift[2];
        var renderer = livingRenderer(living);
        return postInWorld(pre ? new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Pre(living, renderer, x, y, z)
                : new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Specials.Post(living, renderer, x, y, z), pose, buffers, light, at, shift, null, held == null ? null : held.left());
    }

    /** Whether a legacy handler wants RenderPlayerEvent.Specials (so the specials layer does any work). */
    public static boolean wantsPlayerSpecials() {
        return wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Pre.class)
                || wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Post.class)
                || org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.active();
    }

    /** The body model of the player renderer the handlers got, or null while no handler has asked for one. */
    public static legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped shownPlayerModel() {
        var renderer = legacyRenderPlayer;
        return renderer == null ? null : renderer.modelBipedMain;
    }

    /** The legacy player renderer the handlers get. */
    public static legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer playerRenderer() {
        return legacyRenderPlayer();
    }

    /**
     * RenderPlayerEvent.Specials.Pre and Post for a player's model, posted with the pose the specials layer draws in: 1.7.10 fired them from
     * {@code renderSpecials}, inside the model's matrix (translated to the player, turned to its body, flipped and lifted by 24/16), where the handlers
     * draw (Legends' Kiryu rotates 180 degrees about X and draws its mech model at 0, -1.625, 0).
     */
    public static void postPlayerSpecials(net.minecraft.world.entity.player.Player player, float partial, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, boolean first) {
        if (!wantsPlayerSpecials()) return;
        if (!(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacy)) return;
        double[] at = legacyRenderPos(pose, player, partial);
        double[] shift = originShift(at, partial); // the matrix stays the model's, the place is told from the origin
        double x = at[0] - shift[0], y = at[1] - shift[1], z = at[2] - shift[2];
        viewerShiftY = player == net.minecraft.client.Minecraft.getInstance().player ? frameShiftY : 0;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        double renderPosY = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.renderPosY;
        legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.renderPosY = renderPosY - viewerShiftY;
        try {
            var renderer = legacyRenderPlayer();
            if (player instanceof net.minecraft.client.player.AbstractClientPlayer skinned) {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.bindModernSkin(skinned.getSkin().texture()); // renderSpecials ran with the skin bound; legacy boxes are 64x32
            }
            if (first) {
                var pre = new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Pre(legacy, renderer, partial, x, y, z);
                boolean refused = forge().post(pre);
                org.kylebeep.legacyconnector.v1_7_10.client.HiddenSpecials.told(player, refused, pre.renderHelmet, pre.renderCape, pre.renderItem);
                return;
            }
            if (org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.active()) {
                org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.renderSpecials(renderer, legacy, partial);
            }
            forge().post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Specials.Post(legacy, renderer, partial, x, y, z));
        } finally {
            viewerShiftY = 0;
            legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.renderPosY = renderPosY;
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.endModernSkin();
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
        }
    }

    private static void postClientConnected(net.minecraft.network.Connection connection) {
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects.connected();
        if (wants(fml(), legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent.class)) {
            fml().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ClientConnectedToServerEvent(
                    legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(connection), "MODDED"));
        }
    }

    /** Client-only events. Registered from the client entrypoint so servers never load client classes. */
    public static void registerClient(IEventBus gameBus) {
        // before the first world of the connection and before the listener below, which the old handshake and clientLoggedIn followed
        org.kylebeep.legacyconnector.core.client.ServerConnected.listen(gameBus, EventBridge1710::postClientConnected);
        gameBus.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn e) -> {
            var manager = legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(e.getConnection());
            org.kylebeep.legacyconnector.v1_6_4.bridge.Players164.clientLoggedIn(manager);
            FmlChannelBridge.fireHandshake(legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.CLIENT,
                    legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher.get(manager),
                    legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE);
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
            specialsOpen = null;
            replacedHatPlayer = null;
            legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.mcc$connectionClosed();
            if (!wants(fml(), legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent.class)) return;
            org.kylebeep.legacyconnector.core.client.LeavingServer.during(e.getConnection() != null && e.getConnection().isMemoryConnection(), () ->
                    fml().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent(
                            legacyconnector.v1_7_10.net.minecraft.network.NetworkManager.mcc$of(e.getConnection()))));
        });
        org.kylebeep.legacyconnector.v1_7_10.client.DimensionSounds1710.register(gameBus);
        org.kylebeep.legacyconnector.v1_7_10.client.CoremodClientSites.register(gameBus); // client places of legacy coremod hooks
        // after the dimension scaling, which only scales sounds that do not tick
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyAttenuation.register(gameBus);
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyHorizon.register(gameBus);
        org.kylebeep.legacyconnector.v1_7_10.client.ClientEvents1710.register(gameBus);
        org.kylebeep.legacyconnector.core.client.LegacyVillagerHat.register(gameBus);
        gameBus.addListener((net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor e) -> {
            org.kylebeep.legacyconnector.v1_7_10.client.ClientEvents1710.fluidFogColor(e);
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.EntityViewRenderEvent.FogColors.class)) return;
            if (!(EntityBridge.wrap(e.getCamera().getEntity()) instanceof EntityLivingBase living)) return;
            var legacy = new legacyconnector.v1_7_10.net.minecraftforge.client.event.EntityViewRenderEvent.FogColors(living, e.getPartialTick(),
                    e.getRed(), e.getGreen(), e.getBlue());
            forge().post(legacy);
            e.setRed(legacy.red);
            e.setGreen(legacy.green);
            e.setBlue(legacy.blue);
        });
        // 1.7.10 fired these from its input loop while no screen was open, after updating the key bindings (as InputEvent.Key
        // and MouseButton.Post fire here): mods handle their key bindings in them (Fisk's Heroes' suit abilities)
        org.kylebeep.legacyconnector.core.input.KeyRepeats.install();
        gameBus.addListener((net.neoforged.neoforge.client.event.InputEvent.Key e) -> {
            if (e.getAction() == org.lwjgl.glfw.GLFW.GLFW_REPEAT || net.minecraft.client.Minecraft.getInstance().screen != null) return;
            legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.mcc$setEvent(org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.fromGlfw(e.getKey()),
                    e.getAction() == org.lwjgl.glfw.GLFW.GLFW_PRESS,
                    org.kylebeep.legacyconnector.core.input.KeyCharacters.of(e.getKey(), e.getScanCode(), e.getAction(), e.getModifiers()));
            // LWJGL 2 kept the last event it had read until the next one: mods poll Keyboard.getEventKey()/getEventKeyState() from tick handlers
            // (Legends' ability keys, together with KeyBinding.isPressed), so the event is NOT cleared after the KeyInputEvent
            if (wants(fml(), legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.KeyInputEvent.class)) {
                fml().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.KeyInputEvent());
            }
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.InputEvent.MouseButton.Post e) -> {
            if (net.minecraft.client.Minecraft.getInstance().screen != null) return;
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(e.getButton(), e.getAction() != 0);
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, true);
            try {
                if (wants(fml(), legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.MouseInputEvent.class)) {
                    fml().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.MouseInputEvent());
                }
            } finally {
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, false);
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(-1, false);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent e) -> {
            boolean input = wants(fml(), legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.MouseInputEvent.class);
            if (!input && !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.MouseEvent.class)) return;
            if (!mouseEventsInGame()) return;
            // LWJGL 2 coordinates (origin bottom left), as Mouse.getX/getY: mods compare them with displayHeight - y (DragonAPI's popup button)
            int wheel = (int) Math.signum(e.getScrollDeltaY()) * 120;
            var event = new legacyconnector.v1_7_10.net.minecraftforge.client.event.MouseEvent(legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getX(),
                    legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getY(), 0, 0,
                    wheel, -1, false);
            // handlers read the wheel through LWJGL (Mouse.getEventDWheel()), as vanilla did, not from the event: without the event's own wheel it
            // answered the last SCREEN scroll, always the same direction (Fisk's speedsters could lower their speed setting but never raise it)
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(wheel, true);
            try {
                if (forge().post(event)) e.setCanceled(true);
            } finally {
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, false);
            }
            // for the wheel too, once the hotbar has turned (Minecraft.runTick: changeCurrentItem, then fireMouseInput)
            if (input && !e.isCanceled()) org.kylebeep.legacyconnector.core.input.WheelTurns.after(() -> {
                if (e.isCanceled()) return;
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(wheel, true);
                try {
                    fml().post(new legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.InputEvent.MouseInputEvent());
                } finally {
                    legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, false);
                }
            });
        });
        // Forge 1.7.10 posted MouseEvent for plain mouse movement too (button -1, dx/dy = movement, positive y up)
        double[] lastPos = {Double.NaN, Double.NaN};
        gameBus.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            var mh = mc.mouseHandler;
            double x = mh.xpos(), y = mh.ypos(), px = lastPos[0], py = lastPos[1];
            lastPos[0] = x;
            lastPos[1] = y;
            if (mc.screen != null || mc.player == null || Double.isNaN(px) || !mh.isMouseGrabbed()) return;
            int dx = (int) Math.round(x - px), dy = (int) Math.round(py - y);
            if ((dx == 0 && dy == 0) || !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.MouseEvent.class)) return;
            if (!mouseEventsInGame()) return;
            // a movement has no wheel: without its own 0, Mouse.getEventDWheel() answered the total of earlier SCREEN scrolling and a handler that reads
            // it there (a distance or speed set with the wheel) took another scroll step with every turn of the view
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, true);
            try {
                forge().post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.MouseEvent((int) x, (int) y, dx, dy, 0, -1, false));
            } finally {
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, false);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.MouseEvent.class)) return;
            if (!mouseEventsInGame()) return;
            // LWJGL 2 coordinates (origin bottom left), as Mouse.getX/getY
            var event = new legacyconnector.v1_7_10.net.minecraftforge.client.event.MouseEvent(legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getX(),
                    legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getY(), 0, 0, 0,
                    e.getButton(), e.getAction() != 0);
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(e.getButton(), e.getAction() != 0);
            legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, true); // a click has no wheel movement either
            try {
                if (forge().post(event)) e.setCanceled(true);
            } finally {
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEventWheel(0, false);
                legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(-1, false);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e) -> {
            if (org.kylebeep.legacyconnector.v1_7_10.client.LegacyPlayerRendererOverride.registered(e.getEntity()) != null && !e.isCanceled()) {
                // a mod replaced the player renderer: it draws every player (JBRA), the modern draw is skipped when it did
                double[] mine = legacyRenderPos(e.getPoseStack(), e.getEntity(), e.getPartialTick());
                viewerShiftY = e.getEntity() == net.minecraft.client.Minecraft.getInstance().player ? frameShiftY : 0;
                try {
                    if (org.kylebeep.legacyconnector.v1_7_10.client.LegacyPlayerRendererOverride.draw(e.getEntity(), e.getPartialTick(), e.getPoseStack(),
                            e.getMultiBufferSource(), e.getPackedLight(), mine)) {
                        e.setCanceled(true);
                        return;
                    }
                } finally {
                    viewerShiftY = 0;
                }
            }
            // add-ons of the old player renderer hook API draw through the legacy renderer too
            boolean hooked = org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.active()
                    && org.kylebeep.legacyconnector.v1_6_4.bridge.RenderPlayerHooks.drawsPlayers(legacyRenderPlayer());
            if (!hooked && !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Pre.class)) {
                // the one legacy model keeps what a Post handler hid for the next player drawn (a mask that covers the head)
                if (wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Post.class)) {
                    syncHiddenParts(e.getRenderer().getModel(), legacyRenderPlayer().modelBipedMain);
                }
                return;
            }
            if (!(EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player)) return;
            float partial = e.getPartialTick();
            double[] at = legacyRenderPos(e.getPoseStack(), e.getEntity(), partial);
            double[] shift = originShift(at, partial);
            double x = at[0] - shift[0], y = at[1] - shift[1], z = at[2] - shift[2];
            viewerShiftY = e.getEntity() == net.minecraft.client.Minecraft.getInstance().player ? frameShiftY : 0;
            boolean prevInRenderPlayer = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$inRenderPlayerEvent;
            legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$inRenderPlayerEvent = true;
            try {
                var shown = legacyRenderPlayer();
                org.kylebeep.legacyconnector.core.client.LegacyShadows.remember(shown, shown.mcc$shadowSize());
                var pre = new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Pre(player, shown, partial, x, y, z);
                boolean canceled = postInWorld(pre, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), at, shift);
                org.kylebeep.legacyconnector.core.client.LegacyShadows.forward(e.getRenderer(), shown, shown.mcc$shadowSize());
                if (canceled) {
                    e.setCanceled(true);
                    return;
                }
                var renderer = legacyRenderPlayer();
                boolean drawn = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$partsReplaced(renderer.modelBipedMain)
                        ? org.kylebeep.legacyconnector.v1_7_10.client.LegacyPlayerRendererOverride.drawBound(renderer, e.getEntity(), partial,
                                e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), at)
                        : hooked && org.kylebeep.legacyconnector.v1_7_10.client.LegacyPlayerRendererOverride.drawHooked(renderer, e.getEntity(), partial,
                                e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), at);
                if (drawn) {
                    // a handler bound its own model parts: 1.7.10 drew the player through them; the modern post event will not come, so it is posted here
                    e.setCanceled(true);
                    postInWorld(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Post(player, renderer, partial, x, y, z),
                            e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), at, shift);
                    return;
                }
                // Specials.Pre/Post are posted from the specials layer (inside the model's matrix, as 1.7.10's renderSpecials did), see postPlayerSpecials
                syncHiddenParts(e.getRenderer().getModel(), legacyRenderPlayer().modelBipedMain);
                if (legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$hatReplaced(renderer.modelBipedMain)) {
                    // the handler's own hat part is drawn in the modern hat's place by the specials layer (drawReplacedHat), until its Post event resets it
                    e.getRenderer().getModel().hat.visible = false;
                    replacedHatPlayer = e.getEntity();
                }
            } finally {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$inRenderPlayerEvent = prevInRenderPlayer;
                viewerShiftY = 0;
            }
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.RenderPlayerEvent.Post e) -> {
            replacedHatPlayer = null;
            var shownModel = shownPlayerModel();
            if (shownModel != null) shownModel.aimedBow = false; // as RenderPlayer did, before the event
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Post.class)) return;
            if (!(EntityBridge.wrap(e.getEntity()) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player)) return;
            float partial = e.getPartialTick();
            double[] at = legacyRenderPos(e.getPoseStack(), e.getEntity(), partial);
            double[] shift = originShift(at, partial);
            double x = at[0] - shift[0], y = at[1] - shift[1], z = at[2] - shift[2];
            viewerShiftY = e.getEntity() == net.minecraft.client.Minecraft.getInstance().player ? frameShiftY : 0;
            boolean prevInRenderPlayer = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$inRenderPlayerEvent;
            legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$inRenderPlayerEvent = true;
            try {
                postInWorld(new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderPlayerEvent.Post(player, legacyRenderPlayer(), partial, x, y, z),
                        e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), at, shift);
            } finally {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.mcc$inRenderPlayerEvent = prevInRenderPlayer;
                viewerShiftY = 0;
            }
        });
        // (every living entity drawn, every frame: nothing is computed or wrapped unless a legacy listener wants the event)
        gameBus.addListener((net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?, ?> e) -> {
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Pre.class)) return;
            double[] at = legacyLivingPos(e.getPoseStack(), e.getEntity(), e.getPartialTick());
            double[] shift = originShift(at, e.getPartialTick());
            var legacy = livingRenderEvent(e.getEntity(), true, new double[] {at[0] - shift[0], at[1] - shift[1], at[2] - shift[2]});
            if (legacy == null) return;
            var shown = legacy.renderer;
            if (shown != null) org.kylebeep.legacyconnector.core.client.LegacyShadows.remember(shown, shown.mcc$shadowSize());
            var frames = new org.kylebeep.legacyconnector.core.client.CarriedPoses.Frame[2];
            boolean canceled = postInWorld(legacy, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), at, shift, frames, null);
            if (shown != null) org.kylebeep.legacyconnector.core.client.LegacyShadows.forward(e.getRenderer(), shown, shown.mcc$shadowSize());
            if (canceled) e.setCanceled(true);
            else if (frames[1] != null) org.kylebeep.legacyconnector.core.client.CarriedPoses.carry(e.getPoseStack(), frames[0], frames[1]);
        });
        gameBus.addListener(EventBridge1710::nameTag);
        gameBus.addListener((net.neoforged.neoforge.client.event.RenderLivingEvent.Post<?, ?> e) -> {
            if (specialsOpen != null) endSpecials(e);
            org.kylebeep.legacyconnector.core.client.CarriedPoses.drop(e.getPoseStack());
            if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderLivingEvent.Post.class)) return;
            double[] at = legacyLivingPos(e.getPoseStack(), e.getEntity(), e.getPartialTick());
            double[] shift = originShift(at, e.getPartialTick());
            var legacy = livingRenderEvent(e.getEntity(), false, new double[] {at[0] - shift[0], at[1] - shift[1], at[2] - shift[2]});
            if (legacy != null) postInWorld(legacy, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), at, shift);
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) -> {
            if (wants(fml(), TickEvent.ClientTickEvent.class)) org.kylebeep.legacyconnector.v1_7_10.client.TickDrawing.during(() -> fml().post(new TickEvent.ClientTickEvent(TickEvent.Phase.START)));
        });
        gameBus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
            if (wants(fml(), TickEvent.ClientTickEvent.class)) org.kylebeep.legacyconnector.v1_7_10.client.TickDrawing.during(() -> fml().post(new TickEvent.ClientTickEvent(TickEvent.Phase.END)));
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) -> {
            if (!wants(forge(), ItemTooltipEvent.class) || e.getItemStack().isEmpty()) return;
            // the creative search index builds tooltips with no player; 1.7.10 handlers read event.entityPlayer.worldObj unguarded
            net.minecraft.world.entity.player.Player tipPlayer = e.getEntity() != null ? e.getEntity() : org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.localPlayer();
            if (tipPlayer == null) return;
            List<String> lines = new ArrayList<>();
            for (Component c : e.getToolTip()) lines.add(c.getString());
            List<Component> shown = List.copyOf(e.getToolTip());
            List<String> original = List.copyOf(lines);
            forge().post(new ItemTooltipEvent(ItemStack.mcc$wrap(e.getItemStack()), player(tipPlayer), lines,
                    e.getFlags().isAdvanced()));
            if (lines.equals(original)) return;
            e.getToolTip().clear();
            e.getToolTip().addAll(org.kylebeep.legacyconnector.core.TooltipLines.merge(shown, original, lines, LegacyText::literal));
        });
    }

    public static legacyconnector.v1_7_10.net.minecraft.world.Explosion legacyExplosion(World world, net.minecraft.world.level.Explosion modern) {
        return legacyconnector.v1_7_10.net.minecraft.world.Explosion.mcc$of(world, modern);
    }

    /**
     * A chunk was read from the disk: the mods get what they saved with it. An unfinished one comes to them if its save did; that of a legacy provider's land
     * always did.
     */
    static void chunkRead(net.neoforged.neoforge.event.level.ChunkDataEvent.Load e) {
        var level = org.kylebeep.legacyconnector.core.UnfinishedChunks.level(e);
        if (level == null || !(e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk)
                && !org.kylebeep.legacyconnector.core.UnfinishedChunks.wasTold(e, "1.7.10")
                && !(modsLand(level) && org.kylebeep.legacyconnector.core.UnfinishedChunks.made(e.getChunk(), true))) return;
        EARLY.forget(level, e.getChunk().getPos().toLong());
        if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Load.class)) return;
        EARLY.know(level, e.getChunk().getPos().toLong());
        org.kylebeep.legacyconnector.core.ArrivingChunks.reading(level, e.getChunk(), () -> org.kylebeep.legacyconnector.core.ChunkLevelTag.during(e.getData(),
                data -> forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Load(
                        new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(World.mcc$wrap(level), e.getChunk()),
                        new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(data)))));
    }

    /**
     * A chunk was made into data: the mods add theirs. AnvilChunkLoader.saveChunk posted this for every chunk that had its land, whether it was populated or not.
     */
    static void chunkSaved(net.neoforged.neoforge.event.level.ChunkDataEvent.Save e) {
        if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Save.class) || !(e.getLevel() instanceof net.minecraft.world.level.Level level)
                || !org.kylebeep.legacyconnector.core.UnfinishedChunks.made(e.getChunk(), modsLand(level))) return;
        org.kylebeep.legacyconnector.core.UnchangedChunkSaves.saving(e.getChunk(), () -> org.kylebeep.legacyconnector.core.UnloadingChunk.during(level, e.getChunk(), true,
                () -> org.kylebeep.legacyconnector.core.ChunkLevelTag.during(e.getData(),
                        data -> forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Save(
                                new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(World.mcc$wrap(level), e.getChunk()),
                                new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(data))))));
        org.kylebeep.legacyconnector.core.UnfinishedChunks.told(e, "1.7.10");
    }

    /**
     * A chunk goes that had no unload event, because it was never in the world: the mods that know it, from its load event ({@link #earlyLoad}) or their saved data, get its
     * unload event. ChunkProviderServer.unloadQueuedChunks posted it for every chunk, before it was saved.
     */
    static void chunkLeft(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (!EARLY.gone(level, chunk.getPos().toLong()) || !wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Unload.class)) return;
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Unload(new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(World.mcc$wrap(level), chunk));
        org.kylebeep.legacyconnector.core.UnloadingChunk.during(level, chunk, false, () -> org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(false, () -> forge().post(event)));
    }

    /** Whether a legacy provider makes this level's land. */
    private static boolean modsLand(net.minecraft.world.level.Level level) {
        return level instanceof net.minecraft.server.level.ServerLevel server && org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.isLegacy(server);
    }

    /** Legacy listeners see the blocks and entities the explosion hits; what they remove is spared. */
    private static void explosionDetonate(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) {
        if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.world.ExplosionEvent.Detonate.class)) return;
        World world = World.mcc$wrap(e.getLevel());
        detonate(world, legacyExplosion(world, e.getExplosion()), e.getAffectedBlocks(), e.getAffectedEntities());
    }

    static void detonate(World world, legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion, List<net.minecraft.core.BlockPos> blocks,
            List<net.minecraft.world.entity.Entity> hit) {
        explosion.mcc$takeBlocks(blocks);
        List<legacyconnector.v1_7_10.net.minecraft.entity.Entity> entities = new ArrayList<>();
        for (net.minecraft.world.entity.Entity entity : hit) entities.add(EntityBridge.wrap(entity));
        List<legacyconnector.v1_7_10.net.minecraft.entity.Entity> before = new ArrayList<>(entities);
        forge().post(new legacyconnector.v1_7_10.net.minecraftforge.event.world.ExplosionEvent.Detonate(world, explosion, entities));
        explosion.mcc$giveBlocks(blocks);
        org.kylebeep.legacyconnector.core.ExplosionViews.entities(hit, before, entities, legacyconnector.v1_7_10.net.minecraft.entity.Entity::mcc$entity);
    }

    /** Provider classes that declare their own {@code updateWeather} and {@code calculateInitialWeather} (a mod's dimension), by class. */
    private static final ClassValue<boolean[]> OWN_WEATHER = new ClassValue<>() {
        @Override
        protected boolean[] computeValue(Class<?> type) {
            return new boolean[] {declares(type, "updateWeather"), declares(type, "calculateInitialWeather")};
        }

        private static boolean declares(Class<?> type, String method) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, method)) return true;
            }
            return false;
        }
    };
    private static final java.util.Set<Class<?>> WEATHER_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * 1.7.10's World.tick called {@code provider.updateWeather()} every tick on both sides, and mods' dimensions keep their state
     * there: Witchery's dream world finds out there whether a sleeper has a nightmare (dark sky, disturbed cotton drops instead of
     * wispy cotton). Only providers that declare their own are called; on the server theirs is the weather step ({@code WeatherStep}).
     */
    static boolean providerWeather(net.minecraft.world.level.Level level, boolean start) {
        if (level instanceof net.minecraft.server.level.ServerLevel sl && org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.emptyPlaceholder(sl)) return false;
        World world = World.mcc$wrap(level);
        var provider = world == null ? null : World.mcc$get$provider(world);
        if (provider == null || !OWN_WEATHER.get(provider.getClass())[start ? 1 : 0]) return false;
        try {
            if (start) {
                org.kylebeep.legacyconnector.core.WeatherStep.clear(level);
                provider.calculateInitialWeather();
            } else {
                provider.updateWeather();
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (WEATHER_FAILURES.add(provider.getClass())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Events").warn("The weather of {} failed (logged once)", provider.getClass().getName(), e);
            return false;
        }
    }

    /** The 1.7.10 dimensions' own weather. */
    static final class OwnWeather1710 implements org.kylebeep.legacyconnector.core.WeatherStep.Own {
        @Override
        public boolean step(net.minecraft.server.level.ServerLevel level) {
            return providerWeather(level, false);
        }

        @Override
        public void start(net.minecraft.world.level.Level level) {
            providerWeather(level, true);
        }
    }

    private static void worldTick(net.minecraft.world.level.Level level, TickEvent.Phase phase) {
        if (level instanceof net.minecraft.server.level.ServerLevel sl && org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.emptyPlaceholder(sl)) return; // no world of 1.7.10's
        if (phase == TickEvent.Phase.START && level.isClientSide && org.kylebeep.legacyconnector.core.WorldRuns.now(level)) providerWeather(level, false);
        if (phase == TickEvent.Phase.END) World.mcc$wrap(level).mcc$dropMarked();
        // 1.7.10 posted WorldTickEvent for server worlds only (the client had ClientTickEvent); handlers cast event.world to
        // WorldServer without checking the side (Galacticraft's TickHandlerServer).
        if (level.isClientSide) return;
        if (wants(fml(), TickEvent.WorldTickEvent.class)) {
            fml().mcc$postTick(new TickEvent.WorldTickEvent(Side.SERVER, phase, World.mcc$wrap(level)));
        }
    }

    /** Load, Unload and Save: the interest check must use the concrete event class (listeners subscribe to {@code WorldEvent.Load}, not to the base class). */
    private static void worldEvent(LevelAccessor level, java.util.function.Function<World, WorldEvent> factory) {
        if (level instanceof net.minecraft.server.level.ServerLevel sl && org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.emptyPlaceholder(sl)) return;
        WorldEvent event = factory.apply(World.mcc$wrap(level));
        if (!wants(forge(), event.getClass())) return;
        forge().post(event);
    }

    /** {@code EntityItemPickupEvent}, by the rules of Forge's {@code EntityItem.onCollideWithPlayer} ({@code ItemPickups}). */
    private static void askPickup(ItemEntityPickupEvent.Pre e) {
        var entity = e.getItemEntity();
        if (entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) return; // EntityItem.onCollideWithPlayer posts its own
        if (!wants(forge(), legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityItemPickupEvent.class)
                || !org.kylebeep.legacyconnector.core.ItemPickups.asks(e)) return;
        var games = entity.getItem();
        var before = games.copy();
        EntityItem item = (EntityItem) EntityBridge.wrap(entity);
        EntityPlayer player = player(e.getPlayer());
        var legacy = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.EntityItemPickupEvent(player, item);
        boolean cancelled = forge().post(legacy), allow = legacy.getResult() == Event.Result.ALLOW;
        // the game goes on with the stack it read before the event; the old one read it afterwards
        if (!cancelled && !allow && entity.getItem() == games && !games.isEmpty()) return;
        e.setCanPickup(TriState.FALSE);
        if (cancelled) return;
        org.kylebeep.legacyconnector.core.ItemPickups.rest1710(org.kylebeep.legacyconnector.core.ItemPickups.ground(entity, e.getPlayer(), () -> {
            item.mcc$pickedUp(before);
            item.mcc$achievements(player, ItemStack.mcc$wrap(before).getItem());
        }), allow, before);
    }

    private static EntityPlayer player(net.minecraft.world.entity.player.Player p) {
        return (EntityPlayer) EntityBridge.wrap(p);
    }

    /** A click in the air: 1.7.10 named no place for it (0, 0, 0 and no side). */
    static PlayerInteractEvent clickedAir(net.minecraft.world.entity.player.Player player) {
        return new PlayerInteractEvent(player(player), PlayerInteractEvent.Action.RIGHT_CLICK_AIR, 0, 0, 0, -1, World.mcc$wrap(player.level()));
    }

    /**
     * Whether a refused block also keeps the held item from it: 1.7.10's server used the item then only when a handler allowed the item by name. A
     * sneaking player whose item goes past the block never asked the block.
     */
    static boolean itemRefusedToo(Event.Result useBlock, Event.Result useItem, boolean passesBlock) {
        return !passesBlock && useBlock == Event.Result.DENY && useItem != Event.Result.ALLOW;
    }

    private static TriState tri(Event.Result r) {
        return switch (r) {
            case ALLOW -> TriState.TRUE;
            case DENY -> TriState.FALSE;
            default -> TriState.DEFAULT;
        };
    }

    static DamageSource legacySource(net.minecraft.world.damagesource.DamageSource modern) {
        String type = modern.getMsgId();
        // 1.7.10's anvil and falling-block damage had no entity; the modern ones carry the falling block entity, which legacy mobs would take
        // as their attacker (EntityMob.attackEntityFrom keeps the source's entity as its target and casts it to a living entity)
        if (type.equals("anvil")) return DamageSource.anvil;
        if (type.equals("fallingBlock") || type.equals("fallingStalactite")) return DamageSource.fallingBlock;
        if (modern.getDirectEntity() != null || modern.getEntity() != null) return DamageSource.mcc$wrap(modern);
        // Vanilla environmental sources are the legacy singletons (mods compare with == or read the flags: ProjectE's fire immunity).
        switch (type) {
            case "inFire": return DamageSource.inFire;
            case "onFire": return DamageSource.onFire;
            case "lava": return DamageSource.lava;
            case "inWall": return DamageSource.inWall;
            case "drown": return DamageSource.drown;
            case "starve": return DamageSource.starve;
            case "cactus": return DamageSource.cactus;
            case "fall": return DamageSource.fall;
            case "outOfWorld": return DamageSource.outOfWorld;
            // the /kill command: 1.7.10's dealt outOfWorld damage, which mods' damage guards (shields, death prevention) let through
            case "genericKill": return DamageSource.outOfWorld;
            case "generic": return DamageSource.generic;
            case "magic": return DamageSource.magic;
            case "wither": return DamageSource.wither;
            case "anvil": return DamageSource.anvil;
            case "fallingBlock": return DamageSource.fallingBlock;
            default: break;
        }
        return DamageSource.mcc$wrap(modern); // keeps the flags (fire, projectile, ...)
    }

    private static void notifyFailures(net.minecraft.world.entity.player.Player player) {
        if (player.hasPermissions(2)) showNotice(player, "pending-risk-notice.txt");
        // the owner of a single-player world without cheats is no operator, but the one who can change the mods
        if (player.hasPermissions(2) || player.getServer() != null && player.getServer().isSingleplayerOwner(player.getGameProfile()))
            showNotice(player, "pending-library-notice.txt");
        var failures = org.kylebeep.legacyconnector.core.LegacyLifecycle.failures();
        if (failures.isEmpty() || !player.hasPermissions(2)) return;
        player.sendSystemMessage(Component.literal("§c[MC Compatibility] " + org.kylebeep.legacyconnector.core.LegacyLifecycle.failureSummary()
                + " See logs/latest.log and logs/legacyconnector-report.txt."));
    }

    /** A once-per-mod-set text of the loader (risky translated mods: {@code RiskyMods}; a library of the wrong version: {@code LibraryMismatch}), in chat instead of FML's loading screen. */
    private static void showNotice(net.minecraft.world.entity.player.Player player, String file) {
        try {
            java.nio.file.Path f = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(".legacyconnector").resolve(file);
            if (!java.nio.file.Files.isRegularFile(f)) return;
            String text = java.nio.file.Files.readString(f, java.nio.charset.StandardCharsets.UTF_8);
            java.nio.file.Files.deleteIfExists(f);
            player.sendSystemMessage(Component.literal("§e" + text));
        } catch (java.io.IOException | RuntimeException ignored) {
            // only a courtesy message
        }
    }

    private static final ThreadLocal<Boolean> START_BREAK = ThreadLocal.withInitial(() -> false);
    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
    private static int armorTickFailures;
    private static int specialArmorFailures;

    /**
     * 1.7.10 {@code EntityPlayer.damageArmor}: every worn {@code ItemArmor} loses max(1, damage / 4) durability for a hit that does not
     * bypass armor. The modern game wears down only {@code ArmorItem}s, which a legacy armor item (an adapter) is not, so mods' armor
     * (IC2's bronze, Thaumcraft's thaumium) never lost durability. {@code ISpecialArmor} pieces take theirs in {@link #specialArmor}
     * (Forge's {@code damageArmor} of the piece).
     */
    private static void wearLegacyArmor(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player player) || player.level().isClientSide()) return;
        var source = e.getSource();
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR) || e.getOriginalDamage() <= 0.0F) return;
        int amount = Math.max(1, (int) (e.getOriginalDamage() / 4.0F));
        for (var slot : ARMOR_SLOTS) {
            var stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || stack.getItem() instanceof net.minecraft.world.item.ArmorItem
                    || !stack.isDamageableItem() && org.kylebeep.legacyconnector.v1_7_10.adapter.OwnWear1710.view(stack) == null
                    || !(stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter adapter)
                    || !(adapter.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor)
                    || adapter.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraftforge.common.ISpecialArmor) continue;
            // the legacy armor rule wore these out in ApplyArmor
            if (org.kylebeep.legacyconnector.core.LegacyConfig.legacyArmor() && ((legacyconnector.v1_7_10.net.minecraft.item.ItemArmor) adapter.legacyItem()).damageReduceAmount > 0) continue;
            if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) && stack.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT)) continue;
            stack.hurtAndBreak(amount, player, slot); // all of it: LargeHits.left keeps the per-point loops short
        }
    }

    /** Applies the {@code ISpecialArmor} pieces a living entity wears to incoming damage (1.7.10 slots: 0 boots .. 3 helmet). */
    /** A player using a legacy item whose use action is {@code block} (a 1.7.10 sword held up). */
    public static boolean legacyBlocking(net.minecraft.world.entity.LivingEntity living) {
        if (!(living instanceof net.minecraft.world.entity.player.Player player) || !player.isUsingItem()) return false;
        var stack = player.getUseItem();
        return !stack.isEmpty() && (stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter
                || stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockItemAdapter)
                && stack.getUseAnimation() == net.minecraft.world.item.UseAnim.BLOCK;
    }

    private static void legacyBlock(LivingIncomingDamageEvent e) {
        if (e.isCanceled() || e.getAmount() <= 0.0F || !legacyBlocking(e.getEntity())) return;
        if (legacySource(e.getSource()).isUnblockable()) return;
        e.setAmount((1.0F + e.getAmount()) * 0.5F);
    }

    private static void specialArmor(LivingIncomingDamageEvent e) {
        if (e.isCanceled() || e.getAmount() <= 0.0F || specialArmorFailures > 20) return;
        var living = e.getEntity();
        boolean formula = org.kylebeep.legacyconnector.core.LegacyConfig.legacyArmor();
        ItemStack[] worn = null;
        boolean plain = false;
        for (int i = 0; i < 4; i++) {
            var stack = living.getItemBySlot(ARMOR_SLOTS[3 - i]);
            if (stack.isEmpty() || !(stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter adapter)) continue;
            Object legacy = adapter.legacyItem();
            boolean special = legacy instanceof legacyconnector.v1_7_10.net.minecraftforge.common.ISpecialArmor;
            boolean plainPiece = formula && legacy instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor && armor.damageReduceAmount > 0;
            if (!special && !plainPiece) continue;
            if (worn == null) worn = new ItemStack[4];
            worn[i] = ItemStack.mcc$wrap(stack);
            plain |= plainPiece || special && formula;
        }
        if (worn == null) return;
        try {
            EntityLivingBase victim = (EntityLivingBase) EntityBridge.wrap(living);
            float left = legacyconnector.v1_7_10.net.minecraftforge.common.ISpecialArmor.ArmorProperties.ApplyArmor(victim, worn,
                    legacySource(e.getSource()), e.getAmount());
            // the amount stays the raw hit (lastHurt, i-frames, hurt animation and knockback as in 1.7.10, also when the armor absorbs
            // it whole); the legacy result is applied at the game's armor-reduction stage
            if (e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) {
                // the game skips its armor stage for these (fall, drowning, ...): the legacy result goes in the amount
                if (plain) LegacyArmor1710.excludeFromModernArmor(e.getContainer(), living);
                if (left <= 0.0F) e.setCanceled(true);
                else e.setAmount(left);
            } else {
                LegacyArmor1710.applyLegacyReduction(e.getContainer(), living, left, plain);
            }
        } catch (RuntimeException | LinkageError ex) {
            if (specialArmorFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Events").error("ISpecialArmor of {} failed", living, ex);
        }
    }

    private static int armorDisplayFailures;
    private static final net.minecraft.resources.ResourceLocation ARMOR_DISPLAY =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_armor_display");

    /**
     * The armor bar of worn {@code ISpecialArmor} pieces. Forge 1.7.10 showed {@code ForgeHooks.getTotalArmorValue}: such a piece counted
     * its {@code getArmorDisplay(player, stack, slot)} (slots 0 boots .. 3 helmet), which may follow its charge (an empty energy suit shows
     * no armor), any other armor piece its {@code damageReduceAmount}. The pieces' own item modifiers carry {@code damageReduceAmount}; a
     * transient armor modifier adds the difference, every 10 ticks on the server (the attribute syncs to the client). Its id starts with
     * {@code legacy_armor_}, so the damage maths leaves it out like the pieces' own ({@link LegacyArmor1710}): the legacy rule already
     * applied these pieces, the bar only shows them. Under the modern armor rule ({@code combat.legacyArmor} false) nothing is added.
     */
    private static void specialArmorDisplay(net.minecraft.world.entity.player.Player player) {
        if (player.level().isClientSide() || player.tickCount % 10 != 0 || armorDisplayFailures > 20) return;
        var armor = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        if (armor == null) return;
        double extra = 0;
        boolean any = false;
        if (org.kylebeep.legacyconnector.core.LegacyConfig.legacyArmor()) {
            for (int i = 0; i < 4; i++) {
                var stack = player.getItemBySlot(ARMOR_SLOTS[3 - i]);
                if (stack.isEmpty() || !(stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter adapter)
                        || !(adapter.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraftforge.common.ISpecialArmor special)) continue;
                any = true;
                try {
                    int shown = special.getArmorDisplay(player(player), ItemStack.mcc$wrap(stack), i);
                    int carried = adapter.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor plain && plain.armorType == 3 - i
                            ? Math.max(0, plain.damageReduceAmount) : 0;
                    extra += shown - carried;
                } catch (RuntimeException | LinkageError ex) {
                    if (armorDisplayFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Events").error("getArmorDisplay of {} failed", adapter.legacyItem().getClass().getName(), ex);
                }
            }
        }
        var current = armor.getModifier(ARMOR_DISPLAY);
        if (!any || extra == 0) {
            if (current != null) armor.removeModifier(ARMOR_DISPLAY);
            return;
        }
        if (current != null && current.amount() == extra) return;
        armor.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(ARMOR_DISPLAY, extra,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
    }

    /** 1.7.10 called {@code Item.onArmorTick} for every worn armor stack on every player tick (boots of the traveller, hover armor, ...). */
    private static void armorTick(net.minecraft.world.entity.player.Player player) {
        if (armorTickFailures > 20) return;
        for (var slot : ARMOR_SLOTS) {
            var stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter adapter)
                    || !(adapter.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item)) continue;
            try {
                item.onArmorTick(World.mcc$wrap(player.level()), player(player), ItemStack.mcc$wrap(stack));
            } catch (RuntimeException | LinkageError ex) {
                if (armorTickFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Events").error("onArmorTick of {} failed", item.getClass().getName(), ex);
            }
        }
    }

    /**
     * 1.7.10 posted MouseEvent from the in-game input loop only: a world loaded and no screen open (or one that let input through).
     * Posted on the title or loading screen, handlers found no player (Witchery's onMouseEvent threw).
     */
    private static boolean mouseEventsInGame() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null && mc.level != null && mc.screen == null;
    }

    /**
     * An empty bucket on a source block of a legacy fluid that no handler took: filled through Forge's {@code FluidContainerRegistry} (the
     * filled bucket the fluid's mod registered for the empty bucket), the block drained through {@code IFluidBlock.drain} or removed. 1.7.10
     * left this to each mod's own FillBucketEvent handler, and mods without one had buckets that only poured.
     */
    private static void mcc$fillFromLegacyFluid(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem e, World world,
            legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition mop) {
        int x = mop.blockX, y = mop.blockY, z = mop.blockZ;
        var state = e.getLevel().getBlockState(new net.minecraft.core.BlockPos(x, y, z));
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter) || BlockBridge.legacyMeta(state) != 0) return;
        legacyconnector.v1_7_10.net.minecraft.block.Block block = BlockBridge.legacyBlock(state);
        legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.lookupFluidForBlock(block);
        var fluidBlock = block instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidBlock fb ? fb : null;
        if (fluid == null && fluidBlock != null) fluid = fluidBlock.getFluid();
        if (fluid == null) return;
        var filled = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidContainerRegistry.fillFluidContainer(
                new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(fluid, 1000),
                new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.bucket));
        if (filled == null || fluidBlock != null && !mcc$givesABucket(fluidBlock, world, x, y, z)) return;
        var player = e.getEntity();
        var level = e.getLevel();
        if (!level.isClientSide) {
            if (fluidBlock != null) fluidBlock.drain(world, x, y, z, true);
            if (BlockBridge.legacyBlock(level.getBlockState(new net.minecraft.core.BlockPos(x, y, z))) == block) world.setBlockToAir(x, y, z);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.BUCKET_FILL,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide));
        if (player.getAbilities().instabuild) return;
        var modern = filled.mcc$modern();
        var inHand = e.getItemStack();
        inHand.shrink(1);
        if (inHand.isEmpty()) player.setItemInHand(e.getHand(), modern);
        else if (!player.getInventory().add(modern)) player.drop(modern, false);
    }

    /** Whether the block holds a whole bucket: a finite fluid can always be drained, its lowest layer of an eighth too. */
    static boolean mcc$givesABucket(legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidBlock block, World world, int x, int y, int z) {
        if (!block.canDrain(world, x, y, z)) return false;
        var drained = block.drain(world, x, y, z, false);
        return drained != null && drained.amount >= 1000;
    }
}
