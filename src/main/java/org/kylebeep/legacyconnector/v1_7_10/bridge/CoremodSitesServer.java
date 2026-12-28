package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.function.BooleanSupplier;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.ContainerWorkbench;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod places of round 8 on the server side: the biome mutation step of the shim's hills layer, zombie group data, the server loop's tick call
 * and the crafting table container's constructor. Keyed by the vanilla 1.7.10 method, as every place.
 */
public final class CoremodSitesServer {
    private CoremodSitesServer() {}

    private static final String HILLS = "net/minecraft/world/gen/layer/GenLayerHills.func_75904_a(IIII)[I";
    private static final Class<?>[] MUTATION = {GenLayer.class, int.class, int.class, int.class, int.class, int.class};

    /**
     * GenLayerHills.getInts, the {@code BiomeGenBase.getBiome(id + 128) != null} test of both mutation steps (rare river-noise mutation of a biome, and
     * the mutated hills variant): the hook decides whether the biome mutates. Values: layer, area x, area z, column, row, the biome id.
     */
    public static final Site MUTATION_TRY = CoremodSites.site("biome layer: biome may mutate", MUTATION,
            HILLS + "#replace:func_150568_d(I)Lnet/minecraft/world/biome/BiomeGenBase;").returns(boolean.class);

    /** GenLayerHills.getInts, the {@code + 128} of the mutated id it stores: the hook names the mutated biome id. Values as {@link #MUTATION_TRY}. */
    public static final Site MUTATION_GET = CoremodSites.site("biome layer: mutated biome id", MUTATION, HILLS + "#const:128").returns(int.class);

    /**
     * EntityZombie.onSpawnWithEgg, after the group data cast: the hook reads and changes the zombie's group data (baby, villager) before the zombie
     * applies it. Place: Zombie.finalizeSpawn where it tests its ZombieGroupData. Values: group data view, zombie.
     */
    public static final Site ZOMBIE_GROUP = CoremodSites.site("zombie group data", new Class<?>[] {EntityZombie.GroupData.class, EntityZombie.class},
            "net/minecraft/entity/monster/EntityZombie.func_110161_a(Lnet/minecraft/entity/IEntityLivingData;)Lnet/minecraft/entity/IEntityLivingData;"
                    + "#after:checkcast net/minecraft/entity/monster/EntityZombie$GroupData").returns(EntityZombie.GroupData.class);

    /**
     * MinecraftServer.run: stands in for the loop's {@code tick()} call. The hook runs the tick by calling the server's {@code tick()}, or leaves it
     * out (a paused server). Place: MinecraftServer.runServer's tickServer call. Values: the server.
     */
    public static final Site SERVER_TICK = CoremodSites.site("server loop tick",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.class}, "net/minecraft/server/MinecraftServer.run()V#replace:func_71217_p()V");

    private static final Class<?>[] SERVER = {legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.class};

    /**
     * MinecraftServer.run, first thing (the server thread has started, the server has not): true leaves the whole run out. Place: the start of 1.21.1's
     * {@code MinecraftServer.runServer}, on the same thread before {@code initServer}. Values: the server.
     */
    public static final Site SERVER_RUN = CoremodSites.site("server thread start", SERVER, "net/minecraft/server/MinecraftServer.run()V#head-cancel",
            "net/minecraft/server/MinecraftServer.run()V#head");

    /**
     * MinecraftServer.run, last thing: its only return, after the server stopped, crashed or could not start (not when an error left the method). Place: the
     * only return of {@code runServer}. Values: the server.
     */
    public static final Site SERVER_RUN_END = CoremodSites.site("server thread end", SERVER, "net/minecraft/server/MinecraftServer.run()V#tail");

    /**
     * MinecraftServer.updateTimeLightAndEntities, first thing: after the tick was counted, before the worlds, connections and players tick; true leaves all of
     * that out. Place: the start of 1.21.1's {@code MinecraftServer.tickChildren}, which {@code tickServer} calls at the same point (not in a paused
     * singleplayer world, as in 1.7.10). Values: the server.
     */
    public static final Site SERVER_LEVELS = CoremodSites.site("server tick of worlds and connections", SERVER,
            "net/minecraft/server/MinecraftServer.func_71190_q()V#head-cancel", "net/minecraft/server/MinecraftServer.func_71190_q()V#head");

    /**
     * ContainerWorkbench's constructor, last thing: the hook sets up the container (a field it added: the crafting player). Place: the shim
     * container's constructor, and the crafting table view that legacy recipes get for a 1.21 crafting table. Values: container, player inventory,
     * world, x, y, z.
     */
    public static final Site WORKBENCH_INIT = CoremodSites.site("crafting table container created",
            new Class<?>[] {ContainerWorkbench.class, InventoryPlayer.class, World.class, int.class, int.class, int.class},
            "net/minecraft/inventory/ContainerWorkbench.<init>(Lnet/minecraft/entity/player/InventoryPlayer;Lnet/minecraft/world/World;III)V#tail");

    /**
     * CraftingManager.addRecipe (shaped), where it reads the key (character, ingredient pairs): the hook reads it in its place and returns the
     * character to ingredient map. Values: index of the first pair, whether ore names may stand for their entries (false: vanilla's shaped recipe
     * holds stacks only), the parameters. DragonAPI resolves strings as registry names ({@code modid:name[:meta]}) there.
     */
    public static final Site SHAPED_KEYS = CoremodSites.site("shaped recipe key read", new Class<?>[] {int.class, boolean.class, Object[].class},
            "net/minecraft/item/crafting/CraftingManager.func_92103_a(Lnet/minecraft/item/ItemStack;[Ljava/lang/Object;)Lnet/minecraft/item/crafting/ShapedRecipes;"
                    + "#replace:<init>(Lnet/minecraft/item/Item;)V").returns(java.util.HashMap.class);

    /** {@link #SHAPED_KEYS}: the hook's map, or null when no hook answered (the shim reads the key as 1.7.10 did). */
    public static java.util.Map<?, ?> shapedKeys(int first, Object[] params) {
        if (!SHAPED_KEYS.listed() || !SHAPED_KEYS.active()) return null;
        Object[] a = SHAPED_KEYS.answer(first, false, params);
        return a != null && a[0] instanceof java.util.Map<?, ?> m ? m : null;
    }

    /** Registers the places in the report. */
    public static void touch() {}

    // ------------------------------------------------------------------ biome mutation

    /** {@link #MUTATION_TRY}: whether {@code biome} mutates here, or {@code vanilla} when no hook answered. */
    public static boolean mutationAllowed(GenLayer layer, int x, int z, int column, int row, int biome, boolean vanilla) {
        if (!MUTATION_TRY.listed() || !MUTATION_TRY.active()) return vanilla;
        Object[] a = MUTATION_TRY.answer(layer, x, z, column, row, biome);
        return a != null && a[0] instanceof Boolean b ? b : vanilla;
    }

    /** {@link #MUTATION_GET}: the mutated id of {@code biome}, or {@code biome + 128} when no hook answered. */
    public static int mutatedId(GenLayer layer, int x, int z, int column, int row, int biome) {
        if (!MUTATION_GET.listed() || !MUTATION_GET.active()) return biome + 128;
        Object[] a = MUTATION_GET.answer(layer, x, z, column, row, biome);
        return a != null && a[0] instanceof Integer id ? id : biome + 128;
    }

    // ------------------------------------------------------------------ zombie group data

    /**
     * {@link #ZOMBIE_GROUP} with the 1.21 data: a 1.7.10 group data view (child = baby; villager = the zombie is a zombie villager) goes to the hooks;
     * a changed child flag becomes new zombie data. A changed villager flag is not applied: a villager zombie is its own entity type in 1.21,
     * chosen before finalizeSpawn runs (the view still tells the hook which kind this is).
     */
    public static net.minecraft.world.entity.SpawnGroupData zombieGroup(net.minecraft.world.entity.monster.zombie.Zombie zombie,
            net.minecraft.world.entity.SpawnGroupData data) {
        if (!ZOMBIE_GROUP.listed() || !ZOMBIE_GROUP.active() || !(data instanceof net.minecraft.world.entity.monster.zombie.Zombie.ZombieGroupData zd)) return data;
        Object legacy = EntityBridge.wrap(zombie);
        if (!(legacy instanceof EntityZombie z)) return data;
        boolean villager = zombie instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager;
        EntityZombie.GroupData view = new EntityZombie.GroupData(zd.isBaby, villager);
        Object[] a = ZOMBIE_GROUP.answer(view, z);
        EntityZombie.GroupData out = a != null && a[0] instanceof EntityZombie.GroupData g ? g : view;
        boolean baby = out.field_142048_a;
        return baby == zd.isBaby ? data : new net.minecraft.world.entity.monster.zombie.Zombie.ZombieGroupData(baby, zd.canSpawnJockey);
    }

    // ------------------------------------------------------------------ server loop

    /** The legacy server of this server thread, for its last hook: the view of a stopped server is released before the thread ends. */
    private static final ThreadLocal<legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer> RUNNING = new ThreadLocal<>();

    /** {@link #SERVER_RUN}: true when a hook leaves the run out. */
    public static boolean runStarts(net.minecraft.server.MinecraftServer server) {
        if (!SERVER_RUN.listed() && !SERVER_RUN_END.listed()) return false;
        var legacy = legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap(server);
        RUNNING.set(legacy);
        return SERVER_RUN.active() && SERVER_RUN.cancels(legacy);
    }

    /** {@link #SERVER_RUN_END}. */
    public static void runEnds() {
        var legacy = RUNNING.get();
        RUNNING.remove();
        if (legacy != null && SERVER_RUN_END.active()) SERVER_RUN_END.fire(legacy);
    }

    /** {@link #SERVER_LEVELS}: true when a hook leaves the tick of the worlds, connections and players out. */
    public static boolean levelsTick(net.minecraft.server.MinecraftServer server) {
        return SERVER_LEVELS.listed() && SERVER_LEVELS.active() && SERVER_LEVELS.cancels(legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap(server));
    }

    /** The tick a {@link #SERVER_TICK} hook may run through the server's {@code tick()} (on the server thread only). */
    private static Runnable pendingTick;
    /** The tick manager was frozen by a hook that left the tick out (and not by a player's /tick freeze). */
    private static boolean frozenByHook;

    /**
     * {@link #SERVER_TICK}: runs {@code tick} through the hooks. A hook that calls the server's {@code tick()} runs it; when no hook ran it, the server
     * is paused the 1.21 way: its tick manager is frozen for that tick (players stay connected and the world stands still, where 1.7.10 skipped the
     * whole tick, connections included), and unfrozen once a hook ticks again.
     */
    public static void tickServer(net.minecraft.server.MinecraftServer server, BooleanSupplier hasTime, java.util.function.Consumer<BooleanSupplier> tick) {
        if (!SERVER_TICK.listed() || !SERVER_TICK.active()) {
            tick.accept(hasTime);
            return;
        }
        var legacy = legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap(server);
        if (legacy == null) {
            tick.accept(hasTime);
            return;
        }
        boolean[] ran = {false};
        Runnable previous = pendingTick;
        pendingTick = () -> {
            if (ran[0]) return; // one tick per loop pass, however often the hook asks
            ran[0] = true;
            if (frozenByHook) {
                frozenByHook = false;
                server.tickRateManager().setFrozen(false);
            }
            tick.accept(hasTime);
        };
        try {
            SERVER_TICK.fire(legacy);
        } finally {
            pendingTick = previous;
        }
        if (ran[0]) return;
        if (!server.tickRateManager().isFrozen()) {
            frozenByHook = true;
            server.tickRateManager().setFrozen(true);
        }
        tick.accept(hasTime); // frozen: connections, players and commands still run
    }

    /** The shim server's {@code tick()}: runs the loop's tick a {@link #SERVER_TICK} hook stands in for; false when there is none (outside the hook). */
    public static boolean runPendingTick() {
        Runnable r = pendingTick;
        if (r == null || !isServerThread()) return false;
        r.run();
        return true;
    }

    private static boolean isServerThread() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && server.isSameThread();
    }

    // ------------------------------------------------------------------ crafting table

    /** {@link #WORKBENCH_INIT} for a container just built. */
    public static void workbenchCreated(ContainerWorkbench container, InventoryPlayer inventory, World world, int x, int y, int z) {
        if (!WORKBENCH_INIT.active()) return;
        WORKBENCH_INIT.fire(container, inventory, world, x, y, z);
    }

    /** The 1.21 crafting table a legacy recipe is being matched for (set around {@code CraftingMenu.slotChangedCraftingGrid}, server thread). */
    private static final ThreadLocal<ContainerWorkbench> CRAFTING = new ThreadLocal<>();

    /**
     * Around the 1.21 crafting table's recipe lookup: a legacy crafting table container view of that menu (built once per menu, hooks run on it as on
     * a new 1.7.10 container), which legacy recipes see as their grid's container; none for the player's own 2x2 grid. Returns the previous view, for {@link #endCrafting}.
     */
    public static ContainerWorkbench beginCrafting(net.minecraft.world.inventory.AbstractContainerMenu menu, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level) {
        ContainerWorkbench previous = CRAFTING.get();
        if (!WORKBENCH_INIT.active() || menu == null || player == null || level == null) return previous;
        // the player's own grid was no crafting table: its recipes see the ContainerPlayer (InventoryCrafting, through CraftingWindow)
        if (menu instanceof net.minecraft.world.inventory.InventoryMenu) {
            CRAFTING.remove();
            return previous;
        }
        // the game's crafting table: the one container player.openContainer answers too, its hook run when it was made
        if (menu instanceof net.minecraft.world.inventory.CraftingMenu
                && org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710.of(menu) instanceof ContainerWorkbench open) {
            CRAFTING.set(open);
            return previous;
        }
        ContainerWorkbench view = Tables.VIEWS.get(menu);
        if (view == null) {
            Object legacyPlayer = EntityBridge.wrap(player);
            if (!(legacyPlayer instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer p)) return previous;
            World world = World.mcc$wrap(level);
            var pos = player.blockPosition();
            view = ContainerWorkbench.mcc$view(p.inventory, world, pos.getX(), pos.getY(), pos.getZ());
            Tables.VIEWS.put(menu, view);
            workbenchCreated(view, p.inventory, world, pos.getX(), pos.getY(), pos.getZ());
        }
        CRAFTING.set(view);
        return previous;
    }

    public static void endCrafting(ContainerWorkbench previous) {
        if (previous == null) CRAFTING.remove();
        else CRAFTING.set(previous);
    }

    /** The crafting table view of the lookup in progress on this thread, or null. */
    public static ContainerWorkbench crafting() {
        return WORKBENCH_INIT.listed() ? CRAFTING.get() : null;
    }

    /** One view per open 1.21 menu; a class of its own, so that nothing listens before the first one is made. */
    private static final class Tables {
        static final java.util.Map<Object, ContainerWorkbench> VIEWS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

        static {
            // a view holds the player and with it the open menu: it goes when the table is closed (its grid is emptied before the event)
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Close e) -> VIEWS.remove(e.getContainer()));
            org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(VIEWS::clear);
        }
    }
}
