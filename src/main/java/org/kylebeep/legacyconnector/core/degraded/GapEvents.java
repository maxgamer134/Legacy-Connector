package org.kylebeep.legacyconnector.core.degraded;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The game's side of {@link Gaps}: notes what is done to content, reads each translated jar's list of marks, and writes
 * {@code logs/legacyconnector-gameplay.txt}. Nothing happens here when no jar has a mark; what listens are the rare events of a player's doing and one
 * look around every five seconds.
 */
public final class GapEvents {
    public static final String FILE = "legacyconnector-gameplay.txt";
    private static final String MANIFEST = "META-INF/legacyconnector/gap-hooks.tsv";
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Gaps");
    private static final int SAMPLE_TICKS = 100;
    private static final int RADIUS = 3;

    private static boolean loaded;
    private static final Map<String, Long> LEDGER = new HashMap<>();

    private GapEvents() {}

    public static void register(Dist dist) {
        if (!LedgerSwitches.enabled(Degraded.Ledger.GAPS)) return;
        var bus = NeoForge.EVENT_BUS;
        on(bus, EventPriority.HIGHEST, ServerAboutToStartEvent.class, e -> load());
        // LOWEST and not for cancelled events: only what really goes on to the block, item or entity
        on(bus, EventPriority.LOWEST, PlayerInteractEvent.RightClickBlock.class, GapEvents::useBlock);
        on(bus, EventPriority.LOWEST, PlayerInteractEvent.LeftClickBlock.class, e -> {
            if (server(e.getEntity()) && e.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) block(Trigger.BLOCK_ATTACK, e.getLevel().getBlockState(e.getPos()));
        });
        on(bus, EventPriority.LOWEST, PlayerInteractEvent.RightClickItem.class, e -> {
            if (server(e.getEntity())) item(Trigger.ITEM_USE, e.getItemStack());
        });
        on(bus, EventPriority.LOWEST, BlockEvent.BreakEvent.class, e -> {
            block(Trigger.BLOCK_BREAK, e.getState());
            if (Gaps.hasHooks() && harvests(e)) block(Trigger.BLOCK_HARVEST, e.getState());
            if (!e.getPlayer().isCreative()) item(Trigger.ITEM_MINE, e.getPlayer().getMainHandItem());
        });
        on(bus, EventPriority.LOWEST, BlockEvent.EntityPlaceEvent.class, e -> {
            if (e.getEntity() instanceof Player) block(Trigger.BLOCK_PLACE, e.getPlacedBlock());
        });
        on(bus, EventPriority.LOWEST, AttackEntityEvent.class, e -> {
            if (server(e.getEntity())) item(Trigger.ITEM_HIT, e.getEntity().getMainHandItem());
        });
        on(bus, EventPriority.LOWEST, LivingIncomingDamageEvent.class, e -> {
            if (!e.getEntity().level().isClientSide) entity(Trigger.ENTITY_HURT, e.getEntity());
        });
        on(bus, EventPriority.LOWEST, LivingDeathEvent.class, e -> {
            if (!e.getEntity().level().isClientSide) entity(Trigger.ENTITY_DIED, e.getEntity());
        });
        on(bus, EventPriority.LOWEST, PlayerInteractEvent.EntityInteract.class, e -> {
            if (server(e.getEntity())) entity(Trigger.ENTITY_INTERACT, e.getTarget());
        });
        on(bus, EventPriority.LOWEST, PlayerContainerEvent.Open.class, e -> {
            Class<?> menu = GapSubject.classOf(e.getContainer());
            Gaps.trigger(Trigger.MENU_OPEN, menu, Gaps.label(menu));
        });
        on(bus, EventPriority.NORMAL, ServerTickEvent.Post.class, e -> {
            if (Gaps.hasHooks() && e.getServer().getTickCount() % SAMPLE_TICKS == 0) sample(e.getServer());
        });
        on(bus, EventPriority.HIGHEST, ServerStoppingEvent.class, e -> stopping(e.getServer()));
        on(bus, EventPriority.NORMAL, RegisterCommandsEvent.class, e -> e.getDispatcher().register(Commands.literal("legacyconnector")
                .then(Commands.literal("gaps").requires(s -> s.hasPermission(2) || !s.getServer().isDedicatedServer())
                        .executes(c -> showSafely(c.getSource(), null))
                        .then(Commands.argument("mod", StringArgumentType.word()).executes(c -> showSafely(c.getSource(), StringArgumentType.getString(c, "mod")))))));
        Degraded.addFlushHook(() -> guarded(GapEvents::write));
        if (dist.isClient()) ClientHook.register();
    }

    /** A listener of the recorder: nothing of it reaches the event's poster. */
    private static <E extends Event> void on(net.neoforged.bus.api.IEventBus bus, EventPriority priority, Class<E> type, java.util.function.Consumer<E> listener) {
        bus.addListener(priority, type, (E e) -> guarded(() -> listener.accept(e)));
    }

    private static void guarded(Runnable run) {
        try {
            run.run();
        } catch (Throwable e) {
            Gaps.failed(e);
        }
    }

    private static boolean server(Player player) {
        return !player.level().isClientSide;
    }

    private static void useBlock(PlayerInteractEvent.RightClickBlock e) {
        Player player = e.getEntity();
        // a spectator's click ends before the block and the item: it opens the block's window and nothing else
        if (!server(player) || player.isSpectator()) return;
        ItemStack held = e.getItemStack();
        boolean empty = player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty();
        // sneaking with something in hand goes past the block to the item
        if (e.getUseBlock() != TriState.FALSE && (empty || !player.isSecondaryUseActive())) {
            BlockState state = e.getLevel().getBlockState(e.getPos());
            if (empty && e.getHand() == InteractionHand.MAIN_HAND) block(Trigger.BLOCK_USE_EMPTY, state);
            else if (!held.isEmpty()) block(Trigger.BLOCK_USE_ITEM, state);
        }
        if (e.getUseItem() != TriState.FALSE) item(Trigger.ITEM_USE_ON, held);
    }

    /** Whether the game will run the block's harvest after this break (ServerPlayerGameMode.destroyBlock's own question). */
    private static boolean harvests(BlockEvent.BreakEvent e) {
        try {
            return !e.getPlayer().isCreative() && e.getState().canHarvestBlock(e.getLevel(), e.getPos(), e.getPlayer());
        } catch (RuntimeException | LinkageError error) {
            return false; // a mod's rule that throws: the break itself will say so
        }
    }

    private static void block(Trigger trigger, BlockState state) {
        if (Gaps.hasHooks()) Gaps.trigger(trigger, GapSubject.classOf(state.getBlock()), BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    private static void item(Trigger trigger, ItemStack stack) {
        if (Gaps.hasHooks() && !stack.isEmpty()) Gaps.trigger(trigger, GapSubject.classOf(stack.getItem()), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    private static void entity(Trigger trigger, Entity entity) {
        if (Gaps.hasHooks()) Gaps.trigger(trigger, GapSubject.classOf(entity), BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
    }

    /** What is there: carried items, living entities and the block entities round the players (round the spawn point when nobody is on). */
    private static void sample(MinecraftServer server) {
        try {
            Gaps.runSamplers();
            for (ServerLevel level : server.getAllLevels()) {
                // the players of the levels: the test driver's player is in no player list
                for (ServerPlayer p : level.players()) {
                    for (int i = 0; i < p.getInventory().getContainerSize(); i++) item(Trigger.ITEM_HELD, p.getInventory().getItem(i));
                }
                for (Entity e : level.getAllEntities()) {
                    if (e != null && e.tickCount >= 40) entity(Trigger.ENTITY_EXISTS, e);
                }
                java.util.Set<ChunkPos> chunks = new java.util.HashSet<>();
                for (ServerPlayer p : level.players()) around(chunks, p.blockPosition());
                if (level.players().isEmpty() && level == server.overworld()) around(chunks, level.getSharedSpawnPos());
                for (ChunkPos pos : chunks) {
                    // only chunks whose block entities tick
                    if (!level.isPositionEntityTicking(pos.getWorldPosition())) continue;
                    LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        String id = String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()));
                        Gaps.trigger(Trigger.BLOCK_ENTITY_EXISTS, GapSubject.classOf(be), id);
                        // a ticker is often a lambda of the block's class
                        Gaps.trigger(Trigger.BLOCK_ENTITY_EXISTS, GapSubject.classOf(be.getBlockState().getBlock()), id);
                    }
                }
            }
        } catch (Throwable e) {
            LOG.debug("gap sample failed: {}", e.toString());
        }
    }

    private static void around(java.util.Set<ChunkPos> out, BlockPos centre) {
        ChunkPos c = new ChunkPos(centre);
        for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) out.add(new ChunkPos(c.x + x, c.z + z));
    }

    /** Reads each jar's list of marks, once, and counts the events its listeners wait for. */
    private static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            for (var info : ModList.get().getModFiles()) {
                Path list = info.getFile().findResource("META-INF", "legacyconnector", "gap-hooks.tsv");
                if (list != null && Files.exists(list)) Files.readAllLines(list, StandardCharsets.UTF_8).forEach(Gaps::addLine);
            }
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("Could not read the lists of {}: {}", MANIFEST, e.toString());
        }
        for (String name : Gaps.awaitedEvents()) count(name);
        Gaps.watchEvents();
        Gaps.lifecycle();
    }

    @SuppressWarnings("unchecked")
    private static void count(String name) {
        try {
            Class<?> type = Class.forName(name.replace('/', '.'), false, GapEvents.class.getClassLoader());
            if (!Event.class.isAssignableFrom(type) || net.neoforged.fml.event.IModBusEvent.class.isAssignableFrom(type)) return;
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, (Class<Event>) type, (Event e) -> guarded(() -> Gaps.posted(name)));
        } catch (Throwable e) {
            // a mod's own, an abstract or a generic event: its listeners stay "not tried"
        }
    }

    /** For the test driver: looks round once, as every five seconds. */
    public static void look(MinecraftServer server) {
        if (Gaps.hasHooks()) sample(server);
    }

    /** What the marks say now. */
    public static Gaps.Result result() {
        load();
        return Gaps.compare();
    }

    /** The report file and the ledger entries, whenever the ledgers are written. */
    private static synchronized void write() {
        if (!Gaps.hasHooks()) return;
        try {
            Gaps.Result r = result();
            for (Gaps.Finding f : r.findings()) {
                long before = LEDGER.getOrDefault(f.hook().key(), 0L);
                if (f.count() <= before) continue;
                LEDGER.put(f.hook().key(), f.count());
                Ledgers.count(f.tier() == Gaps.Tier.SURE ? Degraded.Category.GAP_SURE : Degraded.Category.GAP_SUSPECT, f.mod(), f.line().substring(8), f.count() - before);
            }
            Path file = FMLPaths.GAMEDIR.get().resolve("logs").resolve(FILE);
            Files.createDirectories(file.getParent());
            Files.write(file, Gaps.report(r, null), StandardCharsets.UTF_8);
        } catch (Throwable e) {
            LOG.debug("could not write {}: {}", FILE, e.toString());
        }
    }

    private static void stopping(MinecraftServer server) {
        if (!Gaps.hasHooks()) return;
        sample(server);
        write();
        List<String> lines = Gaps.report(result(), null);
        LOG.info("{} (all of it: logs/{})", lines.get(0), FILE);
        lines.stream().filter(l -> l.startsWith("  GAP ")).limit(10).forEach(l -> LOG.info("{}", l));
    }

    private static int showSafely(CommandSourceStack source, String mod) {
        guarded(() -> show(source, mod));
        return 1;
    }

    private static int show(CommandSourceStack source, String mod) {
        write();
        List<String> lines = Gaps.report(result(), mod);
        for (String line : lines.subList(0, Math.min(lines.size(), 30))) source.sendSuccess(() -> Component.literal(line), false);
        if (lines.size() > 30) source.sendSuccess(() -> Component.literal("... " + (lines.size() - 30) + " more lines in logs/" + FILE), false);
        return 1;
    }

    /** Client-only event classes stay out of this class's linkage on a server. */
    private static final class ClientHook {
        static void register() {
            on(NeoForge.EVENT_BUS, EventPriority.NORMAL, net.neoforged.neoforge.client.event.ScreenEvent.Init.Post.class,
                    e -> {
                        Class<?> screen = GapSubject.classOf(e.getScreen());
                        Gaps.trigger(Trigger.SCREEN_OPEN, screen, Gaps.label(screen));
                    });
            on(NeoForge.EVENT_BUS, EventPriority.NORMAL, net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, e -> item(Trigger.ITEM_TOOLTIP, e.getItemStack()));
        }
    }
}
