package org.kylebeep.legacyconnector.v1_16_5.migrate;

import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;
import java.util.Map;
import net.minecraft.core.BlockPos;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import org.joml.Vector3f;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Small 1.16.5 API whose shape 1.17 changed (forward stage A1, {@code forward/1.16.5/mc-calls.tsv}). */
public final class Misc1165 {
    /** Each block's own {@code RANDOM} (1.16's {@code AbstractBlock} field), made on first read. */
    private static final java.util.Map<Object, java.util.Random> BLOCK_RANDOMS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The mob's random, which 1.19's {@code populateDefaultEquipmentEnchantments(random, difficulty)} takes (1.16 used the mob's own). */
    public static net.minecraft.util.RandomSource mobRandom(net.minecraft.world.entity.Mob mob) {
        return mob.getRandom();
    }

    /** 1.16's {@code self.calculateEntityAnimation(entity, flying)}: the given entity's walk animation (1.21.1 animates the receiver). */
    public static void entityAnimation(net.minecraft.world.entity.LivingEntity self, net.minecraft.world.entity.LivingEntity entity, boolean flying) {
        entity.calculateEntityAnimation(flying);
    }

    /** 1.16's {@code AbstractBlock.RANDOM}: a block's own {@code new Random()} (gone in 1.17, which hands each call a RandomSource). */
    public static java.util.Random blockRandom(Object block) {
        return BLOCK_RANDOMS.computeIfAbsent(block, b -> new java.util.Random());
    }

    private static final org.apache.logging.log4j.Logger ENTITY_LOGGER = org.apache.logging.log4j.LogManager.getLogger("net.minecraft.world.entity.Entity");
    private static final org.apache.logging.log4j.Logger BLOCK_LOGGER = org.apache.logging.log4j.LogManager.getLogger("net.minecraft.world.level.block.Block");

    /** 1.16's {@code Entity.LOGGER} (protected log4j logger; 1.21.1's is a private slf4j one). */
    public static org.apache.logging.log4j.Logger entityLogger() {
        return ENTITY_LOGGER;
    }

    /** 1.16's {@code Block.LOGGER} (protected log4j logger; 1.21.1's is a private slf4j one). */
    public static org.apache.logging.log4j.Logger blockLogger() {
        return BLOCK_LOGGER;
    }

    /** 1.16's {@code TorchBlock.flameParticle}: the torch's flame; a redstone torch (no longer a TorchBlock) answers its dust, as 1.16's did. */
    public static net.minecraft.core.particles.ParticleOptions flameParticle(Object block) {
        if (block instanceof net.minecraft.world.level.block.TorchBlock torch) return torch.flameParticle;
        return net.minecraft.core.particles.DustParticleOptions.REDSTONE;
    }

    /** jopt-simple 5's {@code joptsimple.internal.Strings.join(pieces, separator)} (gone in the 6.0 NeoForge ships). */
    public static String joptJoin(String[] pieces, String separator) {
        return joptJoin(java.util.Arrays.asList(pieces), separator);
    }

    /** jopt-simple 5's {@code joptsimple.internal.Strings.join(pieces, separator)} (gone in the 6.0 NeoForge ships). */
    public static String joptJoin(Iterable<?> pieces, String separator) {
        StringBuilder out = new StringBuilder();
        for (java.util.Iterator<?> it = pieces.iterator(); it.hasNext(); ) {
            out.append(it.next());
            if (it.hasNext()) out.append(separator);
        }
        return out.toString();
    }

    private Misc1165() {}

    /** {@code Mth.sqrt(double)}: 1.17 kept only the float overload (1.16 answered a float for both). */
    public static float sqrt(double value) {
        return (float) Math.sqrt(value);
    }

    /** {@code Inventory.getCarried()}: since 1.17 the stack on the cursor belongs to the open menu. */
    public static ItemStack getCarried(Inventory inventory) {
        return cursorMenu(inventory.player).getCarried();
    }

    public static void setCarried(Inventory inventory, ItemStack stack) {
        cursorMenu(inventory.player).setCarried(stack);
    }

    /**
     * {@code player.containerMenu = menu} in a mod's code: the stack on the cursor goes along, as it did when it was the player's. The game's own opening and
     * closing of menus does not come here.
     */
    public static void putMenu(Player player, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        net.minecraft.world.inventory.AbstractContainerMenu before = player.containerMenu;
        player.containerMenu = menu;
        if (before == null || menu == null || before == menu) return;
        ItemStack carried = before.getCarried();
        if (carried.isEmpty()) return;
        before.setCarried(ItemStack.EMPTY);
        hold(player, menu, carried);
    }

    /**
     * The player's one cursor is this menu's now. A stack the menu still held (1.21.1 leaves one on the inventory's while another menu is open) goes to the
     * inventory, or to the ground when that is full, as from a menu that closes; on the client the server's answer shows it.
     */
    private static void hold(Player player, net.minecraft.world.inventory.AbstractContainerMenu menu, ItemStack carried) {
        if (carried.isEmpty()) return;
        ItemStack held = menu.getCarried();
        menu.setCarried(carried);
        if (!held.isEmpty() && player instanceof net.minecraft.server.level.ServerPlayer) player.getInventory().placeItemBackInInventory(held);
    }

    /** {@code level.getEntity(id)}: on the server also a part of an entity ({@code PartEntity}), which 1.21.1 only answers through {@code getEntityOrPart}. */
    public static Entity entityOrPart(Level level, int id) {
        Entity entity = level.getEntity(id);
        return entity == null && level instanceof net.minecraft.server.level.ServerLevel server ? server.getEntityOrPart(id) : entity;
    }

    /** The menu an old mod clicks although another is open, and the player who does. */
    private record Clicked(net.minecraft.world.inventory.AbstractContainerMenu menu, Player player) {}

    private static final ThreadLocal<Clicked> CLICKED = new ThreadLocal<>();

    /** The menu that holds the player's cursor: the open one, or the one being clicked in its place. */
    private static net.minecraft.world.inventory.AbstractContainerMenu cursorMenu(Player player) {
        Clicked clicked = CLICKED.get();
        return clicked != null && clicked.player == player ? clicked.menu : player.containerMenu;
    }

    /**
     * {@code menu.clicked(...)} on a menu that is not the open one (a mod clicks a menu inside its own, or fills one by clicks). The cursor was the player's up to
     * 1.16.5, so such a click took from and left on the same one; now each menu has its own. The open menu's stack is lent to the clicked menu and given back.
     * A click on the open menu, the only kind the game makes, passes through.
     */
    public static void clicked(net.minecraft.world.inventory.AbstractContainerMenu menu, Player player, Runnable click) {
        net.minecraft.world.inventory.AbstractContainerMenu open = player == null ? null : cursorMenu(player);
        if (open == null || open == menu || !oldClick(menu)) click.run();
        else lend(menu, open, player, click);
    }

    static void lend(net.minecraft.world.inventory.AbstractContainerMenu menu, net.minecraft.world.inventory.AbstractContainerMenu open, Player player, Runnable click) {
        Clicked outer = CLICKED.get();
        ItemStack carried = open.getCarried();
        // emptied first: a menu may pass its cursor on to another (the creative screen's to the inventory's), and then the two are one
        open.setCarried(ItemStack.EMPTY);
        ItemStack own = menu.getCarried();
        menu.setCarried(carried);
        CLICKED.set(new Clicked(menu, player));
        try {
            click.run();
        } finally {
            if (outer == null) CLICKED.remove();
            else CLICKED.set(outer);
            ItemStack left = menu.getCarried();
            menu.setCarried(own);
            // the click may have closed the open menu or opened another
            net.minecraft.world.inventory.AbstractContainerMenu now = cursorMenu(player);
            hold(player, now == null ? open : now, left);
        }
    }

    /** Whether a mod of 1.16.5 or older wrote the menu or makes the click. */
    private static boolean oldClick(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return cursorOfThePlayer(menu.getClass()) || StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                .walk(s -> s.map(StackWalker.StackFrame::getDeclaringClass).anyMatch(Misc1165::cursorOfThePlayer));
    }

    private static boolean cursorOfThePlayer(Class<?> c) {
        String version = org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(c);
        return version.startsWith("1.16") || version.startsWith("1.15") || version.startsWith("1.14") || version.startsWith("1.13");
    }

    private static final Map<Class<?>, Optional<OwnMethods1201.Own>> OWN_AIR = new ConcurrentHashMap<>();

    /**
     * Forge 25 to 36 {@code isAir(world, pos)}: the block's own answer where its class wrote one, else whether its material is air, which a mod's
     * light block may be without being air to the chunk ({@code isAir()}). A Forge block or state call and {@code isEmptyBlock} ask this.
     */
    public static boolean isAir(BlockState state, BlockGetter level, BlockPos pos) {
        Block block = state.getBlock();
        OwnMethods1201.Own own = OWN_AIR.computeIfAbsent(block.getClass(), c -> Optional.ofNullable(OwnMethods1201.nearest(c,
                OwnMethods1201::belowTheGame, "isAir", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class))).orElse(null);
        return own != null ? (Boolean) OwnMethods1201.invoke(own.handle(), block, state, level, pos) : defaultAir(state);
    }

    public static boolean isAir(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        return isAir(state, level, pos);
    }

    /** {@code super.isAir(state, world, pos)} of a mod's override: what Forge's own answered, without asking the override again. */
    public static boolean plainAir(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        return defaultAir(state);
    }

    private static boolean defaultAir(BlockState state) {
        return state.isAir() || org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.given(state) == org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192.AIR;
    }

    /** {@code LevelReader.isEmptyBlock(pos)}, which Forge 28 to 36 patched to ask {@code isAir(world, pos)}. The game's own calls ask 1.21.1's. */
    public static boolean isEmptyBlock(net.minecraft.world.level.LevelReader level, BlockPos pos) {
        return level.isEmptyBlock(pos) || isAir(level.getBlockState(pos), level, pos);
    }

    /** {@code LevelReader.super.isEmptyBlock(pos)} of a mod's own level: what stands there, without asking the level's own answer again. */
    public static boolean isEmptyBlockByDefault(net.minecraft.world.level.LevelReader level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.isAir() || isAir(state, level, pos);
    }

    /** 1.16 {@code Slot.onTake} answered the stack it was given; 1.17's returns nothing. */
    public static ItemStack onTake(Slot slot, net.minecraft.world.entity.player.Player player, ItemStack stack) {
        slot.onTake(player, stack);
        return stack;
    }

    /** Forge 36's {@code IForgeBlock.hasTileEntity(state)} default: an {@code ITileEntityProvider} has one ({@link TileProvider1165}). */
    public static boolean baseHasTileEntity(Block block, BlockState state) {
        return TileProvider1165.is(block);
    }

    /** {@code super.createTileEntity(state, world)}, Forge 36's {@code IForgeBlock} default: what the provider's {@code newBlockEntity(world)} makes. */
    public static net.minecraft.world.level.block.entity.BlockEntity baseCreateTileEntity(Block block, BlockState state, BlockGetter world) {
        return TileProvider1165.make(block, state, world);
    }

    /** {@code block.hasTileEntity(state)}: the block's own override when a legacy class declares one. */
    public static boolean hasTileEntity(Block block, BlockState state) {
        java.lang.invoke.MethodHandle m = Harvest1165.override(block.getClass(), "hasTileEntity", boolean.class, BlockState.class);
        return m != null ? (Boolean) Harvest1165.invoke(m, block, state) : baseHasTileEntity(block, state);
    }

    /** 1.16 {@code Entity.hasPassenger(Class)}: 1.17+ replaced it with {@code hasPassenger(Predicate)}. */
    public static boolean hasPassenger(Entity entity, Class<?> cls) {
        if (entity == null || cls == null) return false;
        return entity.hasPassenger(cls::isInstance);
    }

    /** 1.16 {@code Block.is(Block)}: removed in 1.17+ (blocks are singletons, so identity check). */
    public static boolean isBlock(Block self, Block other) {
        return self == other;
    }

    /** 1.16 {@code BlockGetter.traverseBlocks(ClipContext, BiFunction, Function)}: 1.17+ takes explicit {@code (from, to, context, ...)}. */
    public static <T> T traverseBlocks(net.minecraft.world.level.ClipContext ctx,
            java.util.function.BiFunction<net.minecraft.world.level.ClipContext, BlockPos, T> blockTester,
            java.util.function.Function<net.minecraft.world.level.ClipContext, T> onMiss) {
        return net.minecraft.world.level.BlockGetter.traverseBlocks(ctx.getFrom(), ctx.getTo(), ctx, blockTester, onMiss);
    }

    /** 1.16 {@code Entity.inChunk} field read: 1.17+ tracks chunk membership via {@code isAddedToLevel()} (1.21.1: {@code isAddedToLevel}). */
    public static boolean isInChunk(Entity entity) {
        return entity != null && entity.isAddedToLevel();
    }

    /** 1.16 {@code Entity.inChunk} field write: managed internally by chunk section tracking in 1.17+. */
    public static void setInChunk(Entity entity, boolean inChunk) {
    }

    // ------------------------------------------------------------------ menus

    /** 1.16's {@code clicked} answered a stack ({@link ClickResult1165}); 1.17's is void. */
    public static ItemStack clicked(net.minecraft.world.inventory.AbstractContainerMenu menu, int slotId, int button,
            net.minecraft.world.inventory.ClickType type, Player player) {
        return ClickResult1165.around(menu, slotId, button, type, () -> menu.clicked(slotId, button, type, player));
    }

    /** The stack of a new item entity that is given its stack later. */
    public static ItemStack emptyStack() {
        return ItemStack.EMPTY;
    }

    // ---- batch 4 (2026-12-14): 1.17 API breaks the ATM 6 survey ranks next

    /** {@code CollisionContext.getEntity()}: since 1.17 only an entity's context has an entity (1.16 answered null for the empty one). */
    public static Entity collisionEntity(CollisionContext context) {
        return context instanceof EntityCollisionContext e ? e.getEntity() : null;
    }

    /** {@code DyeColor.getColorValue()}: the colour without alpha (1.21.1's texture diffuse colour carries an opaque alpha byte). */
    public static int dyeColorValue(DyeColor color) {
        return color.getTextureDiffuseColor() & 0xFFFFFF;
    }

    /** {@code RegistryAccess.createRegistry(key)} (1.16's {@code DynamicRegistries.getRegistry}): the registry of the access. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static WritableRegistry writableRegistry(RegistryAccess access, ResourceKey key) {
        Registry r = access.registryOrThrow(key);
        return r instanceof WritableRegistry w ? w : null;
    }

    /** {@code ChunkMap.getPlayers(pos, boundaryOnly)} answered a stream until 1.17. */
    public static Stream<ServerPlayer> players(ChunkMap map, ChunkPos pos, boolean boundaryOnly) {
        return map.getPlayers(pos, boundaryOnly).stream();
    }

    /** {@code LivingEntity.knockback(float, double, double)}: the strength is a double since 1.17. */
    public static void knockback(LivingEntity entity, float strength, double x, double z) {
        entity.knockback(strength, x, z);
    }

    /** The strength a 1.16 {@code knockback} override gets. */
    public static float strength(double strength) {
        return (float) strength;
    }

    /** The strength a hook of {@code knockback(float, ...)} answered: the game's own double where the hook left it alone. */
    public static double withStrength(double now, float replaced) {
        return replaced == (float) now ? now : replaced;
    }

    /** {@code ForgeHooks.getBurnTime(stack)}: Forge 37 added the recipe type; null is "any furnace". */
    public static int burnTime(ItemStack stack) {
        return stack.getBurnTime(null);
    }

    /** {@code Vec3i.distSqr(x, y, z, useCenter)}: from the block's centre or its low corner. */
    public static double distSqr(Vec3i pos, double x, double y, double z, boolean useCenter) {
        return useCenter ? pos.distToCenterSqr(x, y, z) : pos.distToLowCornerSqr(x, y, z);
    }

    /** {@code new DustParticleOptions(r, g, b, scale)}: the colour is a vector since 1.17. */
    public static Vector3f vec3f(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    /**
     * The state id of a slot packet built with the 1.16 constructor (1.17 added it). 0 matches no menu's state: the client's next click then carries
     * a stale id and the server answers with a full resync, as for any out-of-date client.
     */
    public static int unknownStateId() {
        return 0;
    }

    /** {@code block.getPickBlock(...)} (Forge 36): Forge 37's {@code getCloneItemStack}, which takes a level reader. */
    public static ItemStack getPickBlock(Block block, BlockState state, HitResult hit, BlockGetter level, BlockPos pos, Player player) {
        if (level instanceof LevelReader reader) return block.getCloneItemStack(state, hit, reader, pos, player);
        return new ItemStack(block);
    }

    /** {@code super.getPickBlock(...)}: Forge's default, the vanilla clone stack (not the override, which would call back here). */
    public static ItemStack getPickBlockDefault(Block block, BlockState state, HitResult hit, BlockGetter level, BlockPos pos, Player player) {
        if (level instanceof LevelReader reader) return state.getBlock().getCloneItemStack(reader, pos, state);
        return new ItemStack(block);
    }

    /** {@code block.removedByPlayer(...)} (Forge 36): Forge's {@code onDestroyedByPlayer} since 1.19, same parameters. */
    public static boolean removedByPlayer(Block block, BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.BlockBreaks1201.removed(block, state, level, pos, player, willHarvest, fluid);
    }

    /** {@code super.removedByPlayer(...)}: Forge's default (the block's destroy hook, then the fluid's block in its place). */
    public static boolean removedByPlayerDefault(Block block, BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.BlockBreaks1201.removedDefault(block, state, level, pos, player, willHarvest, fluid);
    }

    /** {@code item.showDurabilityBar(stack)} (Forge 36): 1.17's {@code isBarVisible}. */
    public static boolean showDurabilityBar(Item item, ItemStack stack) {
        return item.isBarVisible(stack);
    }

    /** {@code super.showDurabilityBar(stack)}: Forge 36's default. */
    public static boolean showDurabilityBarDefault(Item item, ItemStack stack) {
        return stack.isDamaged();
    }

    /** {@code item.getDurabilityForDisplay(stack)} (Forge 36, 0 = full, 1 = empty): from 1.17's bar width (0 to 13). */
    public static double getDurabilityForDisplay(Item item, ItemStack stack) {
        return 1.0 - item.getBarWidth(stack) / 13.0;
    }

    /** {@code super.getDurabilityForDisplay(stack)}: Forge 36's default, the damage share. */
    public static double getDurabilityForDisplayDefault(Item item, ItemStack stack) {
        return stack.getMaxDamage() <= 0 ? 0.0 : (double) stack.getDamageValue() / stack.getMaxDamage();
    }

    /** A legacy {@code getDurabilityForDisplay} result as 1.17's bar width. */
    public static int barWidth(double durability) {
        return Math.round(13.0F - (float) durability * 13.0F);
    }

    /** {@code item.getRGBDurabilityForDisplay(stack)} (Forge 36): 1.17's {@code getBarColor}. */
    public static int getRGBDurabilityForDisplay(Item item, ItemStack stack) {
        return item.getBarColor(stack);
    }

    /** {@code super.getRGBDurabilityForDisplay(stack)}: Forge 36's default, green to red by the item's own getDurabilityForDisplay (now its bar width). */
    public static int getRGBDurabilityForDisplayDefault(Item item, ItemStack stack) {
        return Mth.hsvToRgb(Mth.clamp((float) (1.0 - getDurabilityForDisplay(item, stack)), 0.0F, 1.0F) / 3.0F, 1.0F, 1.0F);
    }

    /**
     * {@code getBarColor} of an item that overrides getDurabilityForDisplay but no colour: Forge 36 coloured the bar from that value, 1.21.1 colours it from
     * the damage, which an item that shows a charge does not have (its bar was red at any charge).
     */
    public static int barColor(Object item, ItemStack stack) {
        return getRGBDurabilityForDisplayDefault((Item) item, stack);
    }

    /**
     * {@code DeferredWorkQueue.runLater(work)} (Forge 36, from a parallel setup event): the work joined the stage's queue, which ran on the main thread
     * after the parallel handlers (a map mod makes its framebuffers there). Forge 37 made the queue per event ({@code enqueueWork}), so the
     * work goes to the event the handler runs in; called outside one, it runs now. The future reports how it ended.
     */
    public static CompletableFuture<Void> runLater(Runnable work) {
        net.neoforged.fml.event.lifecycle.ParallelDispatchEvent event = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.currentParallelEvent();
        if (event != null) return event.enqueueWork(work);
        try {
            work.run();
            return CompletableFuture.completedFuture(null);
        } catch (Throwable t) {
            return CompletableFuture.failedFuture(t);
        }
    }

    /** {@code menu.slots} was typed as a plain list until 1.17 (a NonNullList since). */
    public static java.util.List<Slot> slots(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return menu.slots;
    }

    /** The damage source 1.19.4 added to {@code causeFallDamage}: an ordinary fall. */
    public static net.minecraft.world.damagesource.DamageSource fallSource(Object entity) {
        return ((Entity) entity).damageSources().fall();
    }

    // ---- loot number providers (1.17: NumberProvider; the 1.16 RandomIntGenerator, RandomValueBounds, ConstantIntValue) -------------------------

    /** A constant number of a 1.16 bound or count. */
    public static net.minecraft.world.level.storage.loot.providers.number.NumberProvider constant(float value) {
        return net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(value);
    }

    /** As {@link #constant(float)}, from an int count. */
    public static net.minecraft.world.level.storage.loot.providers.number.NumberProvider constantI(int value) {
        return net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(value);
    }

    /** {@code ConstantIntValue.exactly(int)}. */
    public static net.minecraft.world.level.storage.loot.providers.number.ConstantValue exactly(int value) {
        return net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(value);
    }

    /** An int argument where 1.17 takes a float. */
    /** {@code new LeaveVineDecorator()} of 1.16: vines on a leaf side when {@code nextInt(4) == 0}; 1.21.1's decorator takes that chance. */
    public static float leaveVineProbability() {
        return 0.25F;
    }

    public static float toFloat(int value) {
        return value;
    }

    /** {@code RandomValueBounds.getMin()}: the lower bound (a 1.16 bound is always constant). */
    public static float uniformMin(net.minecraft.world.level.storage.loot.providers.number.UniformGenerator bounds) {
        return constantOf(bounds.min());
    }

    /** {@code RandomValueBounds.getMax()}. */
    public static float uniformMax(net.minecraft.world.level.storage.loot.providers.number.UniformGenerator bounds) {
        return constantOf(bounds.max());
    }

    private static float constantOf(net.minecraft.world.level.storage.loot.providers.number.NumberProvider n) {
        return n instanceof net.minecraft.world.level.storage.loot.providers.number.ConstantValue c ? c.value() : 0F;
    }

    /** {@code getInt(Random)} of a 1.16 number (1.17 reads it from a loot context): drawn as 1.16 drew it. */
    public static int lootInt(net.minecraft.world.level.storage.loot.providers.number.NumberProvider n, Object random) {
        if (n instanceof net.minecraft.world.level.storage.loot.providers.number.UniformGenerator u) {
            int lo = Mth.floor(constantOf(u.min())), hi = Mth.floor(constantOf(u.max()));
            return lo >= hi ? lo : lo + nextInt(random, hi - lo + 1);
        }
        if (n instanceof net.minecraft.world.level.storage.loot.providers.number.BinomialDistributionGenerator b) {
            int count = 0, tries = Mth.floor(constantOf(b.n()));
            float p = constantOf(b.p());
            for (int i = 0; i < tries; i++) if (nextFloat(random) < p) count++;
            return count;
        }
        return Mth.floor(constantOf(n));
    }

    /** {@code getFloat(Random)} of a 1.16 number. */
    public static float lootFloat(net.minecraft.world.level.storage.loot.providers.number.NumberProvider n, Object random) {
        if (n instanceof net.minecraft.world.level.storage.loot.providers.number.UniformGenerator u) {
            float lo = constantOf(u.min()), hi = constantOf(u.max());
            return lo >= hi ? lo : nextFloat(random) * (hi - lo) + lo;
        }
        return n instanceof net.minecraft.world.level.storage.loot.providers.number.ConstantValue c ? c.value() : lootInt(n, random);
    }

    private static int nextInt(Object random, int bound) {
        return random instanceof net.minecraft.util.RandomSource r ? r.nextInt(bound) : ((java.util.Random) random).nextInt(bound);
    }

    private static float nextFloat(Object random) {
        return random instanceof net.minecraft.util.RandomSource r ? r.nextFloat() : ((java.util.Random) random).nextFloat();
    }

    // ---- 1.17 reshapes ------------------------------------------------------------------------------------------------------------------------

    /** {@code BucketPickup.takeLiquid(level, pos, state)}: 1.17 answers the filled bucket; the fluid is the bucket's. */
    public static net.minecraft.world.level.material.Fluid takeLiquid(net.minecraft.world.level.block.BucketPickup pickup,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
        ItemStack bucket = pickup.pickupBlock(null, level, pos, state);
        return bucket.getItem() instanceof net.minecraft.world.item.BucketItem b ? b.content : net.minecraft.world.level.material.Fluids.EMPTY;
    }

    /** Result of a legacy {@code takeLiquid} override as 1.17's {@code pickupBlock}: the fluid's bucket (empty for none). */
    public static ItemStack bucketOf(net.minecraft.world.level.material.Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return ItemStack.EMPTY;
        Item bucket = fluid.getBucket();
        return bucket == null || bucket == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(bucket);
    }

    /**
     * {@code ModList.isLoaded(id)} for a 1.16.5 mod: an installed library whose 1.20.1 API lacks what the 1.16.5 one had reads as absent, so the mod takes its
     * own path without it ({@link org.kylebeep.legacyconnector.compat.optionalapi.OptionalApiProbe}).
     */
    public static boolean modListIsLoaded(net.neoforged.fml.ModList list, String modId) {
        return EarlyMods1165.modListIsLoaded(list, modId);
    }

    /** {@code ModList.getModFileById(id)}: Forge 36 typed the answer as the implementation class, which NeoForge's is. */
    public static net.neoforged.fml.loading.moddiscovery.ModFileInfo modFileById(net.neoforged.fml.ModList list, String modId) {
        return EarlyMods1165.modFileById(list, modId);
    }

    /**
     * Forge 36's {@code RegistryObject.of(name, () -> EntryClass.class)}: the object of that name in the registry of that entry class. Forge asked the
     * supplier only when the object was resolved, so does the holder ({@link LazyRegistryObject1165}).
     */
    @SuppressWarnings("rawtypes")
    public static net.neoforged.neoforge.registries.DeferredHolder registryObjectOf(net.minecraft.resources.ResourceLocation name, java.util.function.Supplier type) {
        return new LazyRegistryObject1165<>(name, type);
    }

    /** Forge 36's {@code ModFile.findResource(path)}: one slash-separated path; Forge 37 takes the path's segments ({@code findResource(String...)}). */
    public static java.nio.file.Path modFileFindResource(net.neoforged.fml.loading.moddiscovery.ModFile file, String path) {
        return EarlyMods1165.modFileFindResource(file, path);
    }

    /** {@code IForgeItem.getFontRenderer(stack)}: Forge 36's default, no font of the item's own (callers then use the game's). */
    public static Object noFont(Item item, ItemStack stack) {
        return null;
    }

    /** {@code BlockEntity.setPosition(pos)} (fixed at construction since 1.17; the layer's access transformer opens it). */
    public static void setPosition(net.minecraft.world.level.block.entity.BlockEntity be, BlockPos pos) {
        be.worldPosition = pos.immutable();
    }

    /** {@code Level.setBlockEntity(pos, be)}: 1.17 places a block entity at its own position, so the position is set first. */
    public static void setBlockEntity(Level level, BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be == null) {
            level.removeBlockEntity(pos);
            return;
        }
        if (!be.getBlockPos().equals(pos)) setPosition(be, pos);
        level.setBlockEntity(be);
    }

    /**
     * 1.16's {@code LivingEntity.isHolding(Predicate<Item>)}: 1.17 kept the name and erased descriptor but tests the held {@code ItemStack}, so the mod's
     * predicate got a stack where it expected an item (Create's haunted bell: ClassCastException every player tick). It is asked the stacks' items.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean isHolding(net.minecraft.world.entity.LivingEntity entity, java.util.function.Predicate predicate) {
        return entity.isHolding(stack -> predicate.test(stack.getItem()));
    }

    /** {@code new BoundingBox()} (1.16's {@code MutableBoundingBox()}, gone since 1.17): every coordinate 0, as the empty constructor left it. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox emptyBox() {
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(0, 0, 0, 0, 0, 0);
    }

    /** {@code new BoundingBox(...)} (1.16) with six numbers: kept as given. Later ones put them in order, which makes a box of nothing, meant to grow, one of everything. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox boxAsGiven(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        net.minecraft.world.level.levelgen.structure.BoundingBox box = emptyBox();
        box.minX = minX;
        box.minY = minY;
        box.minZ = minZ;
        box.maxX = maxX;
        box.maxY = maxY;
        box.maxZ = maxZ;
        return box;
    }

    /**
     * {@code BoundingBox.getUnknownBox()} (1.16): the box around nothing, which grows with the first box it is expanded by. 1.21.1's constructor puts its
     * corners in order, which would make it the box around everything.
     */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox unknownBox() {
        net.minecraft.world.level.levelgen.structure.BoundingBox box = emptyBox();
        box.minX = box.minY = box.minZ = Integer.MAX_VALUE;
        box.maxX = box.maxY = box.maxZ = Integer.MIN_VALUE;
        return box;
    }

    /** {@code new BoundingBox(a, b)} (1.16): the box spanning both corners. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox box(Vec3i a, Vec3i b) {
        return net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(a, b);
    }

    /** {@code BoundingBox.createProper(x0, y0, z0, x1, y1, z1)}: the corners in either order. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox createProper(int x0, int y0, int z0, int x1, int y1, int z1) {
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1),
                Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1));
    }

    /** {@code box.expand(other)} (1.17: encapsulate, which answers the box). */
    public static void expand(net.minecraft.world.level.levelgen.structure.BoundingBox box, net.minecraft.world.level.levelgen.structure.BoundingBox other) {
        box.encapsulate(other);
    }

    /** {@code pos.distSqr(position, useCenter)}. */
    public static double distSqrPos(Vec3i pos, net.minecraft.core.Position p, boolean useCenter) {
        return useCenter ? pos.distToCenterSqr(p) : pos.distToLowCornerSqr(p.x(), p.y(), p.z());
    }

    /** {@code chunk.setBlockEntity(pos, be)}: as {@link #setBlockEntity}, for a chunk. */
    public static void chunkSetBlockEntity(net.minecraft.world.level.chunk.ChunkAccess chunk, BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be == null) {
            chunk.removeBlockEntity(pos);
            return;
        }
        if (!be.getBlockPos().equals(pos)) setPosition(be, pos);
        chunk.setBlockEntity(be);
    }

    /** {@code chunkSource.generator} (private since 1.17). */
    public static net.minecraft.world.level.chunk.ChunkGenerator generator(net.minecraft.server.level.ServerChunkCache cache) {
        return cache.getGenerator();
    }

    /** {@code new BoundingBox(box)} (1.16): a copy. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox copy(net.minecraft.world.level.levelgen.structure.BoundingBox b) {
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    // ---- batch 6 ------------------------------------------------------------------------------------------------------------------------------

    /** {@code table.getRandomItems(context)}: the drops as a list (1.21.1 hands them to a consumer, split to stack size as before). */
    public static java.util.List<ItemStack> randomItems(net.minecraft.world.level.storage.loot.LootTable table, net.minecraft.world.level.storage.loot.LootContext context) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        table.getRandomItems(context, out::add);
        return out;
    }

    /** Forge 36 {@code block.createTileEntity(state, world)}: the block's own block entity, without a place yet (origin; the world sets the real one). */
    public static net.minecraft.world.level.block.entity.BlockEntity createTileEntity(Block block, BlockState state, BlockGetter world) {
        return block instanceof EntityBlock entity ? BlockEntity1165.in(world, () -> entity.newBlockEntity(BlockPos.ZERO, state)) : null;
    }

    /** The block state at a place, for calls 1.17 gave the state to ({@code stepOn}). */
    public static BlockState stateAt(Level level, BlockPos pos) {
        return level.getBlockState(pos);
    }

    /** 1.16's {@code StructureTemplate.getSize()}: a block position (1.17: a {@code Vec3i}). */
    public static net.minecraft.core.BlockPos templateSize(net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate template) {
        return new net.minecraft.core.BlockPos(template.getSize());
    }

    /** 1.16's {@code StructureTemplate.getSize(rotation)}: a block position (1.17: a {@code Vec3i}). */
    public static net.minecraft.core.BlockPos templateSize(net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate template,
            net.minecraft.world.level.block.Rotation rotation) {
        return new net.minecraft.core.BlockPos(template.getSize(rotation));
    }

    /** 1.16's {@code StructurePoolElement.getSize(manager, rotation)}: a block position (1.17: a {@code Vec3i}). */
    public static net.minecraft.core.BlockPos poolElementSize(net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement element,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager manager, net.minecraft.world.level.block.Rotation rotation) {
        return new net.minecraft.core.BlockPos(element.getSize(manager, rotation));
    }

    /** 1.16's {@code UniformInt.of(base, spread)} (MCP {@code FeatureSpread}): the range {@code [base, base + spread]}. */
    public static net.minecraft.util.valueproviders.UniformInt uniformInt(int base, int spread) {
        return net.minecraft.util.valueproviders.UniformInt.of(base, base + Math.max(0, spread));
    }

    /** {@code UniformInt.fixed(value)}: a range of one value. */
    public static net.minecraft.util.valueproviders.UniformInt fixed(int value) {
        return net.minecraft.util.valueproviders.UniformInt.of(value, value);
    }

    /**
     * 1.16's {@code UniformInt.codec(minBase, maxBase, maxSpread)}: a range whose base and spread are bounded. 1.17's int providers replaced it;
     * the data conversion writes 1.16's {@code {base, spread}} as a uniform provider (or a constant), read here within those bounds.
     */
    public static com.mojang.serialization.Codec<net.minecraft.util.valueproviders.UniformInt> uniformIntCodec(int minBase, int maxBase, int maxSpread) {
        return net.minecraft.util.valueproviders.IntProvider.codec(minBase, maxBase + maxSpread).xmap(
                p -> p instanceof net.minecraft.util.valueproviders.UniformInt u ? u
                        : net.minecraft.util.valueproviders.UniformInt.of(p.getMinValue(), p.getMaxValue()),
                u -> u);
    }

    /** Forge 36 {@code IForgeBlock.getBlock()} / {@code IForgeItemStack.getStack()} and the like: the object itself. */
    public static Object self(Object o) {
        return o;
    }

    /** {@code entity.maxUpStep} (1.20.5: the step height attribute). */
    public static float maxUpStep(Entity entity) {
        return entity.maxUpStep();
    }

    /** {@code entity.maxUpStep = height}: the base step height of a living entity; other entities keep it in the layer. */
    public static void setMaxUpStep(Entity entity, float height) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.EntityCompat.setMaxUpStep(entity, height);
    }

    /** {@code new TargetingConditions()} (1.16 {@code EntityPredicate}): conditions that test as 1.16's did, with its three switches ({@link Targeting1165}). */
    public static net.minecraft.world.entity.ai.targeting.TargetingConditions targeting() {
        return new Targeting1165();
    }

    /** {@code serverLevel.getEntities()} (a stream until 1.17). */
    public static Stream<Entity> entities(net.minecraft.server.level.ServerLevel level) {
        return java.util.stream.StreamSupport.stream(level.getAllEntities().spliterator(), false);
    }

    /**
     * 1.16's {@code serverLevel.getEntities(type, predicate)}: a null type meant every entity of the level (1.16 tested {@code type == null ||
     * entity.getType() == type}); 1.21.1's takes an entity type test, which must not be null.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.List<Entity> entitiesOfType(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.EntityType<?> type,
            java.util.function.Predicate<? super Entity> predicate) {
        net.minecraft.world.level.entity.EntityTypeTest test = type != null ? type
                : net.minecraft.world.level.entity.EntityTypeTest.forClass(Entity.class);
        return new java.util.ArrayList<>((java.util.List<Entity>) level.getEntities(test, (java.util.function.Predicate) predicate));
    }

    /** {@code chunkSource.isEntityTickingChunk(pos)}: a server chunk that ticks; a client one always did. One being saved that stays counts as ticking. */
    public static boolean isEntityTickingChunk(net.minecraft.world.level.chunk.ChunkSource source, ChunkPos pos) {
        return !(source instanceof net.minecraft.server.level.ServerChunkCache cache) || cache.isPositionTicking(pos.toLong())
                || org.kylebeep.legacyconnector.core.UnchangedChunkSaves.savedAndStays(source, pos);
    }

    // ---- batch 7 ------------------------------------------------------------------------------------------------------------------------------

    /** {@code CauldronBlock.LEVEL} ({@link CauldronLevel1165}). */
    public static net.minecraft.world.level.block.state.properties.IntegerProperty cauldronLevel() {
        return CauldronLevel1165.LEVEL;
    }

    /** {@code cauldron.setWaterLevel(level, pos, state, n)}: a mod's own cauldron may have its own way. */
    public static void setWaterLevel(Block cauldron, Level level, BlockPos pos, BlockState state, int n) {
        if (cauldron instanceof Cauldron1165 own) own.setWaterLevel(level, pos, state, n);
        else CauldronLevel1165.set(level, pos, state, n);
    }

    /** {@code super.setWaterLevel(level, pos, state, n)}. */
    public static void setWaterLevelSuper(Block cauldron, Level level, BlockPos pos, BlockState state, int n) {
        CauldronLevel1165.set(level, pos, state, n);
    }

    /** Forge 36 {@code item.getItemStackLimit(stack)}: the stack's size limit (a data component since 1.20.5). */
    public static int stackLimit(Item item, ItemStack stack) {
        return stack.getMaxStackSize();
    }

    /** {@code super.getItemStackLimit(stack)}: Forge 36's default, the item's own limit. */
    public static int defaultStackLimit(Item item, ItemStack stack) {
        return item.getDefaultMaxStackSize();
    }

    /** {@code be.clearCache()}: 1.16 dropped the cached block state; 1.17 keeps it current, nothing to drop. */
    public static void clearCache(Object be) {
    }

    /** {@code type.isValid(block)} (1.17: by state). */
    public static boolean isValid(net.minecraft.world.level.block.entity.BlockEntityType<?> type, Block block) {
        return type.isValid(block.defaultBlockState());
    }

    /** {@code super.isValid(block)} of a mod's own type: the set it was made with, without asking the type again. */
    public static boolean plainValid(Object type, Block block) {
        return ((net.minecraft.world.level.block.entity.BlockEntityType<?>) type).getValidBlocks().contains(block);
    }

    /** The block a mod's {@code isValid(block)} override is asked about when the game asks by state. */
    public static Block blockOf(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock();
    }

    /** {@code Entity.getHorizontalDistanceSqr(vec)}. */
    public static double horizontalDistanceSqr(net.minecraft.world.phys.Vec3 vec) {
        return vec.horizontalDistanceSqr();
    }

    /** {@code Player.createPlayerUUID(profile)}. */
    public static java.util.UUID playerUuid(com.mojang.authlib.GameProfile profile) {
        java.util.UUID id = profile.getId();
        return id != null ? id : net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(profile.getName());
    }

    /** {@code GameProfileCache.get(name)} (an Optional since 1.17). */
    public static com.mojang.authlib.GameProfile profile(net.minecraft.server.players.GameProfileCache cache, String name) {
        return cache.get(name).orElse(null);
    }

    /** {@code GameProfileCache.get(uuid)}. */
    public static com.mojang.authlib.GameProfile profile(net.minecraft.server.players.GameProfileCache cache, java.util.UUID id) {
        return cache.get(id).orElse(null);
    }

    /** {@code MobEffectUtil.formatDuration(effect, factor)}: the text (a component at the normal tick rate since 1.20.3). */
    public static String formatDuration(net.minecraft.world.effect.MobEffectInstance effect, float factor) {
        return net.minecraft.world.effect.MobEffectUtil.formatDuration(effect, factor, 20F).getString();
    }

    /** Forge 36 {@code BreakSpeed.getPos()} (an Optional since Forge 41). */
    public static BlockPos breakSpeedPos(net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed event) {
        return event.getPosition().orElse(null);
    }

    /** {@code SpawnData.getTag()}. */
    public static net.minecraft.nbt.CompoundTag spawnTag(net.minecraft.world.level.SpawnData data) {
        return data.entityToSpawn();
    }

    /**
     * A write of 1.16's {@code WeightedSpawnerEntity.tag} (a spawner editor building its entry): 1.21.1's spawn data is a record whose entity tag is
     * final, so the tag it holds takes the new tag's contents.
     */
    public static void setSpawnTag(net.minecraft.world.level.SpawnData data, net.minecraft.nbt.CompoundTag tag) {
        net.minecraft.nbt.CompoundTag held = data.entityToSpawn();
        if (held == tag) return;
        for (String key : new java.util.ArrayList<>(held.getAllKeys())) held.remove(key);
        if (tag != null) held.merge(tag);
    }

    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class LookCooldown {
        static final java.lang.invoke.VarHandle LOOK_AT_COOLDOWN;
        static {
            try {
                LOOK_AT_COOLDOWN = java.lang.invoke.MethodHandles.privateLookupIn(net.minecraft.world.entity.ai.control.LookControl.class,
                        java.lang.invoke.MethodHandles.lookup()).findVarHandle(net.minecraft.world.entity.ai.control.LookControl.class, "lookAtCooldown", int.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /** 1.16's {@code LookController.hasWanted} (a look target set for the next tick): 1.17 made it a countdown, set to 2 by {@code setLookAt}. */
    public static boolean lookHasWanted(net.minecraft.world.entity.ai.control.LookControl control) {
        return (int) LookCooldown.LOOK_AT_COOLDOWN.get(control) > 0;
    }

    /** A write of {@code hasWanted}: true as {@code setLookAt} sets the countdown, false clears it. */
    public static void setLookHasWanted(net.minecraft.world.entity.ai.control.LookControl control, boolean wanted) {
        LookCooldown.LOOK_AT_COOLDOWN.set(control, wanted ? 2 : 0);
    }

    /** {@code LootPool.Builder.bonusRolls(min, max)}. */
    public static net.minecraft.world.level.storage.loot.LootPool.Builder bonusRolls(net.minecraft.world.level.storage.loot.LootPool.Builder builder, float min, float max) {
        return builder.setBonusRolls(net.minecraft.world.level.storage.loot.providers.number.UniformGenerator.between(min, max));
    }

    /** {@code new WorldgenRandom()}: a legacy random of a fresh seed. */
    public static net.minecraft.world.level.levelgen.WorldgenRandom worldgenRandom() {
        return new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(net.minecraft.world.level.levelgen.RandomSupport.generateUniqueSeed()));
    }

    /** {@code new WorldgenRandom(seed)}: the legacy random 1.16 was. */
    public static net.minecraft.world.level.levelgen.WorldgenRandom worldgenRandom(long seed) {
        return new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(seed));
    }

    /** {@code templates.get(id)}: the template or null (an Optional since 1.17). */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate template(
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager manager, net.minecraft.resources.ResourceLocation id) {
        return manager.get(id).orElse(null);
    }

    /** {@code player.refreshContainer(menu)}: the whole menu to the client. */
    public static void refreshContainer(ServerPlayer player, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        menu.sendAllDataToRemote();
    }

    /** {@code fluid.getTags()}: the ids of its tags. */
    public static java.util.Set<net.minecraft.resources.ResourceLocation> fluidTags(net.minecraft.world.level.material.Fluid fluid) {
        return fluid.builtInRegistryHolder().tags().map(net.minecraft.tags.TagKey::location).collect(java.util.stream.Collectors.toSet());
    }

    // ---- batch 8 ------------------------------------------------------------------------------------------------------------------------------

    /** Forge 36 {@code new EnderTeleportEvent(entity, x, y, z, damage)}: NeoForge's ender teleport event (it has no damage). */
    public static net.neoforged.neoforge.event.entity.EntityTeleportEvent enderTeleport(net.minecraft.world.entity.LivingEntity entity,
            double x, double y, double z, float damage) {
        return new net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity(entity, x, y, z);
    }

    /** Forge 36 {@code EnderTeleportEvent.getEntityLiving()}: the teleporting entity when it is a living one. */
    public static net.minecraft.world.entity.LivingEntity teleportingEntity(net.neoforged.neoforge.event.entity.EntityTeleportEvent event) {
        return event.getEntity() instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }

    // ---- batch 9 ------------------------------------------------------------------------------------------------------------------------------

    /** Forge 36 {@code AddReloadListenerEvent.getDataPackRegistries()}. */
    public static ServerResources1165 serverResources(net.neoforged.neoforge.event.AddReloadListenerEvent event) {
        ReloadOrder1165.posting(event);
        return ServerResources1165.current(event.getServerResources(), null);
    }

    /** Forge 36 {@code MinecraftServer.getDataPackRegistries()}. */
    public static ServerResources1165 serverResourcesOf(net.minecraft.server.MinecraftServer server) {
        return ServerResources1165.current(null, server);
    }

    /** 1.16 {@code WorldgenRandom.setBaseChunkSeed(x, z)}. */
    public static long baseChunkSeed(net.minecraft.world.level.levelgen.WorldgenRandom random, int x, int z) {
        long seed = (long) x * 341873128712L + (long) z * 132897987541L;
        random.setSeed(seed);
        return seed;
    }

    /** 1.16 {@code WorldgenRandom.setFeatureSeed(seed, index, step)}: the seed set (1.17 answers nothing). */
    public static long featureSeed(net.minecraft.world.level.levelgen.WorldgenRandom random, long base, int index, int step) {
        long seed = base + (long) index + (long) (10000 * step);
        random.setSeed(seed);
        return seed;
    }

    /** 1.16 {@code WorldgenRandom.setLargeFeatureSeed(seed, x, z)}: the seed set. */
    public static long largeFeatureSeed(net.minecraft.world.level.levelgen.WorldgenRandom random, long base, int x, int z) {
        random.setSeed(base);
        long a = random.nextLong();
        long b = random.nextLong();
        long seed = (long) x * a ^ (long) z * b ^ base;
        random.setSeed(seed);
        return seed;
    }

    /** 1.16 {@code WorldgenRandom.seedSlimeChunk(x, z, worldSeed, salt)}: the slime chunk random 1.16 made. */
    public static java.util.Random slimeChunkRandom(int x, int z, long worldSeed, long salt) {
        return new java.util.Random(worldSeed + (long) (x * x * 4987142) + (long) (x * 5947611) + (long) (z * z) * 4392871L + (long) (z * 389711) ^ salt);
    }

    /** The octaves 1.16 gave as a stream ({@code new PerlinSimplexNoise(random, IntStream)}). */
    public static java.util.List<Integer> octaves(java.util.stream.IntStream octaves) {
        return octaves.boxed().toList();
    }

    /** 1.16 {@code new SpawnData(weight, entity)}: the entity to spawn (the weight moved to the spawner's list in 1.17). */
    public static net.minecraft.world.level.SpawnData spawnData(int weight, net.minecraft.nbt.CompoundTag entity) {
        return Spawner1165.weighted(new net.minecraft.world.level.SpawnData(entity, java.util.Optional.empty(), java.util.Optional.empty()), weight);
    }

    /** 1.16 {@code new SpawnData(saved)}: from the tag {@link #spawnDataSave} writes. */
    public static net.minecraft.world.level.SpawnData spawnDataFrom(net.minecraft.nbt.CompoundTag saved) {
        return spawnData(saved.getInt("Weight"), saved.getCompound("Entity"));
    }

    /** 1.16 {@code spawnData.save()}: its weight ({@link Spawner1165#weightOf}) and entity. */
    public static net.minecraft.nbt.CompoundTag spawnDataSave(net.minecraft.world.level.SpawnData data) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.put("Entity", data.entityToSpawn());
        tag.putInt("Weight", Spawner1165.weightOf(data));
        return tag;
    }

    /** 1.16 {@code spawnData.weight}: the weight the entry was made with, or the one its spawner's list gives it ({@link Spawner1165#weightOf}). */
    public static int spawnDataWeight(net.minecraft.world.level.SpawnData data) {
        return Spawner1165.weightOf(data);
    }

    // ---- batch 10: found by the first 1.16.5 server run

    /** Forge 36 {@code FMLHandshakeHandler.biConsumerFor(ThreeConsumer)}: the handler's consumer of a login message. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.function.BiConsumer handshake(ThreeConsumer1165 consumer) {
        return legacyconnector.v1_20_1.net.minecraftforge.network.HandshakeHandler.biConsumerFor((h, m, c) -> consumer.accept(h, m, c));
    }

    /** Forge 36 {@code FMLHandshakeHandler.indexFirst(ThreeConsumer)}: the message's login index is acknowledged, then the consumer runs. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.function.BiConsumer handshakeIndexFirst(ThreeConsumer1165 consumer) {
        return legacyconnector.v1_20_1.net.minecraftforge.network.HandshakeHandler.indexFirst((h, m, c) -> consumer.accept(h, m, c));
    }

    /**
     * 1.16 {@code IRecipeType.register("modid:name")}: the id as written ({@code new ResourceLocation(key)}); 1.21.1's {@code RecipeType.register} puts
     * every name under {@code minecraft:}, so {@code "modid:name"} became an invalid {@code minecraft:modid:name}. Registered late like the layer's other
     * vanilla registry writes; the type's {@code toString} is the key, as in 1.16.
     */
    public static <T extends net.minecraft.world.item.crafting.Recipe<?>> net.minecraft.world.item.crafting.RecipeType<T> recipeType(String key) {
        net.minecraft.world.item.crafting.RecipeType<T> type = new net.minecraft.world.item.crafting.RecipeType<>() {
            @Override
            public String toString() {
                return key;
            }
        };
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE,
                net.minecraft.resources.ResourceLocation.parse(key), type);
    }

    /** Forge 36's {@code DyeColor.getTag()} (the item tag of the dye, {@code forge:dyes/<color>}): NeoForge's dye tag of that colour. */
    public static org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171.Named<Item> dyeTag(DyeColor color) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171.of(color.getTag());
    }

    /** 1.16 {@code new ResourceLocation(String[] parts)} (a subclass's super call): an empty namespace is {@code minecraft}. */
    public static String rlNamespace(String[] parts) {
        return parts[0] == null || parts[0].isEmpty() ? "minecraft" : parts[0];
    }

    /** The same for {@code new ResourceLocation(namespace, path)}, which went the same way. */
    public static String namespace(String namespace) {
        return namespace == null || namespace.isEmpty() ? "minecraft" : namespace;
    }

    /** 1.16's {@code Mth.clamp} of whole numbers: with a lower bound above the upper one, a value below the lower one becomes the lower one. */
    public static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }

    public static String rlPath(String[] parts) {
        return parts[1];
    }

    /** 1.16's {@code Block.box} (pixels): the corners came in any order (it went through an {@code AABB}, which sorts them), where 1.17 throws. */
    public static net.minecraft.world.phys.shapes.VoxelShape box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return shape(new net.minecraft.world.phys.AABB(x1 / 16.0, y1 / 16.0, z1 / 16.0, x2 / 16.0, y2 / 16.0, z2 / 16.0));
    }

    /** 1.16's {@code Shapes.box} (block units): the corners came in any order, where 1.17 throws. */
    public static net.minecraft.world.phys.shapes.VoxelShape shapesBox(double x1, double y1, double z1, double x2, double y2, double z2) {
        return shape(new net.minecraft.world.phys.AABB(x1, y1, z1, x2, y2, z2));
    }

    /**
     * 1.16's {@code Shapes.create}: a box without a thickness was a shape one can look at and click, unless all its sides lie on eighths of a block. Today
     * every such box is no shape at all; a millionth of a block is enough for one.
     */
    public static net.minecraft.world.phys.shapes.VoxelShape shape(net.minecraft.world.phys.AABB box) {
        boolean thin = Math.min(box.getXsize(), Math.min(box.getYsize(), box.getZsize())) < 1.0E-7;
        if (thin && !(onEighths(box.minX, box.maxX) && onEighths(box.minY, box.maxY) && onEighths(box.minZ, box.maxZ))) {
            box = new net.minecraft.world.phys.AABB(box.minX, box.minY, box.minZ, thick(box.minX, box.maxX), thick(box.minY, box.maxY), thick(box.minZ, box.maxZ));
        }
        return net.minecraft.world.phys.shapes.Shapes.create(box);
    }

    private static double thick(double min, double max) {
        return Math.max(max, min + 1.0E-6);
    }

    private static boolean onEighths(double min, double max) {
        if (min < -1.0E-7 || max > 1.0000001) return false;
        for (int parts = 1; parts <= 8; parts *= 2) {
            if (min * parts - Math.floor(min * parts) < 1.0E-7 && max * parts - Math.floor(max * parts) < 1.0E-7) return true;
        }
        return false;
    }

    /** 1.16's {@code Item.Properties.durability(n)}: 0 meant not damageable (and a stack of one, until {@code stacksTo}); 1.21 would mark it damageable. */
    public static net.minecraft.world.item.Item.Properties durability(net.minecraft.world.item.Item.Properties properties, int maxDamage) {
        return maxDamage <= 0 ? properties.stacksTo(1) : properties.durability(maxDamage);
    }

    /**
     * 1.16's static {@code Level.isInWorldBounds(pos)} where the calling method has no level in reach (loader {@code LevelHeight1165Pass} passes one
     * when it has): inside the world border's 30 million blocks and the build height of the overworld (1.16 had one height, 0 to 255, for every
     * level; 1.17 made the check an instance method over the level's own height).
     */
    public static boolean isInWorldBounds(net.minecraft.core.BlockPos pos) {
        return isInWorldBounds(pos, null);
    }

    /** 1.16's static {@code Level.isOutsideBuildHeight(pos)} with no level in reach: the overworld's build height. */
    public static boolean isOutsideBuildHeight(net.minecraft.core.BlockPos pos) {
        return isOutsideBuildHeight(pos.getY(), null);
    }

    /** 1.16's static {@code Level.isOutsideBuildHeight(y)} with no level in reach: the overworld's build height. */
    public static boolean isOutsideBuildHeight(int y) {
        return isOutsideBuildHeight(y, null);
    }

    /**
     * 1.16's static {@code Level.isInWorldBounds(pos)}, answered for the level of the calling method ({@code context}: a level, block getter, chunk,
     * use context, block entity or entity the caller holds; see {@link #heightOf}), as 1.21.1's {@code Level.isInWorldBounds} does.
     */
    public static boolean isInWorldBounds(net.minecraft.core.BlockPos pos, Object context) {
        return !isOutsideBuildHeight(pos.getY(), context) && pos.getX() >= -30000000 && pos.getZ() >= -30000000 && pos.getX() < 30000000 && pos.getZ() < 30000000;
    }

    /** 1.16's static {@code Level.isOutsideBuildHeight(pos)} for the caller's level ({@link #isInWorldBounds(net.minecraft.core.BlockPos, Object)}). */
    public static boolean isOutsideBuildHeight(net.minecraft.core.BlockPos pos, Object context) {
        return isOutsideBuildHeight(pos.getY(), context);
    }

    /** 1.16's static {@code Level.isOutsideBuildHeight(y)} for the caller's level: below its minimum or at or above its maximum build height. */
    public static boolean isOutsideBuildHeight(int y, Object context) {
        net.minecraft.world.level.LevelHeightAccessor h = heightOf(context);
        if (h == null) h = overworldHeight();
        if (h != null) {
            try {
                return h.isOutsideBuildHeight(y);
            } catch (AbstractMethodError e) {
                // a mod's own block getter that never declared the 1.17 height methods: the overworld's height below
                net.minecraft.world.level.LevelHeightAccessor o = overworldHeight();
                if (o != null && o != h) return o.isOutsideBuildHeight(y);
            }
        }
        return y < net.minecraft.world.level.dimension.DimensionType.MIN_Y || y > net.minecraft.world.level.dimension.DimensionType.MAX_Y;
    }

    /**
     * The height of the level behind a value the caller holds: a level, block getter or chunk is one (BlockGetter extends LevelHeightAccessor
     * since 1.17), a use or placement context, block entity or entity has one; anything else (or a block entity not yet placed) has none. An
     * array (the caller's this and object parameters, when none has a level-like type) answers its first element that has one.
     */
    static net.minecraft.world.level.LevelHeightAccessor heightOf(Object context) {
        if (context instanceof Object[] candidates) {
            for (Object c : candidates) {
                if (c instanceof Object[]) continue;
                net.minecraft.world.level.LevelHeightAccessor h = heightOf(c);
                if (h != null) return h;
            }
            return null;
        }
        if (context instanceof net.minecraft.world.level.LevelHeightAccessor h) return h;
        if (context instanceof net.minecraft.world.item.context.UseOnContext c) return c.getLevel();
        if (context instanceof net.minecraft.world.level.block.entity.BlockEntity be) return be.getLevel();
        if (context instanceof net.minecraft.world.entity.Entity e) return e.level();
        return null;
    }

    /** The overworld of the running server (dedicated or integrated); null before a server runs (e.g. a client on another server). */
    private static net.minecraft.world.level.LevelHeightAccessor overworldHeight() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.overworld();
    }

    /** 1.16's {@code ArmorItem.slot}: the armor's equipment slot. */
    public static net.minecraft.world.entity.EquipmentSlot armorSlot(net.minecraft.world.item.ArmorItem item) {
        return item.getEquipmentSlot();
    }

    /**
     * Forge 36's {@code BannerPattern.create(enumName, fileName, hashName, hasPatternItem)}: a pattern whose asset is 1.16's texture name (1.16 read
     * {@code textures/entity/banner/<fileName>.png} in the minecraft namespace) and whose translation key is 1.16's
     * {@code block.minecraft.banner.<fileName>}. 1.21 patterns are data: {@link BannerData1165} puts it in the generated pack.
     */
    public static net.minecraft.world.level.block.entity.BannerPattern bannerPattern(String enumName, String fileName, String hashName, boolean hasPatternItem) {
        return BannerData1165.create(enumName, fileName, hashName, hasPatternItem);
    }

    /** {@code IForgePacketBuffer.getBuffer()} (Forge 36): the buffer itself. */
    public static net.minecraft.network.FriendlyByteBuf packetBuffer(net.neoforged.neoforge.common.extensions.IFriendlyByteBufExtension self) {
        return (net.minecraft.network.FriendlyByteBuf) self;
    }

    private static final java.util.Map<Object, Integer> EFFECT_INDEX = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code GameRenderer.effectIndex} (1.16-1.20 cycled post effects by it; 1.21.1 has no such field): the value a mod last stored, else the old "none" slot. */
    public static int effectIndex(net.minecraft.client.renderer.GameRenderer renderer) {
        return EFFECT_INDEX.getOrDefault(renderer, 0);
    }

    public static void setEffectIndex(net.minecraft.client.renderer.GameRenderer renderer, int index) {
        EFFECT_INDEX.put(renderer, index);
    }

    private static final java.util.Map<Object, Boolean> CAMERA_MIRROR = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code Camera.mirror} (1.16's "looking back" flag, only set by the setup call; 1.21.1 has no such field): the value a mod last stored, else false. */
    public static boolean cameraMirror(net.minecraft.client.Camera camera) {
        return CAMERA_MIRROR.getOrDefault(camera, Boolean.FALSE);
    }

    public static void setCameraMirror(net.minecraft.client.Camera camera, boolean mirror) {
        CAMERA_MIRROR.put(camera, mirror);
    }

    // 1.16.5 members of other mods' calls that 1.21.1 dropped or reshaped (top-80 survey, 2026-12-20)

    /** {@code Mth.intFloorDiv}: Java's own floor division. */
    public static int intFloorDiv(int a, int b) {
        return Math.floorDiv(a, b);
    }

    /** {@code FriendlyByteBuf.getVarIntSize(int)} was static; the size helper moved to {@code VarInt}. */
    public static int getVarIntSize(int value) {
        return net.minecraft.network.VarInt.getByteSize(value);
    }

    /** {@code ClientboundRemoveEntitiesPacket.getEntityIds()} gave an {@code int[]}; 1.21 gives an {@code IntList}. */
    public static int[] removedEntityIds(net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket packet) {
        return packet.getEntityIds().toIntArray();
    }

    /** {@code listener.onDisconnect(reason)}: 1.21 passes the reason inside {@code DisconnectionDetails}. */
    public static void onDisconnect(net.minecraft.server.network.ServerGamePacketListenerImpl listener, net.minecraft.network.chat.Component reason) {
        listener.onDisconnect(new net.minecraft.network.DisconnectionDetails(reason));
    }

    /** {@code block.newBlockEntity(world)} (Forge 36's {@code ITileEntityProvider}): the block's own block entity at the origin, as {@link #createTileEntity}. */
    public static net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(EntityBlock block, BlockGetter world) {
        return block instanceof Block b ? BlockEntity1165.in(world, () -> block.newBlockEntity(BlockPos.ZERO, b.defaultBlockState())) : null;
    }

    /** {@code chunk.removeEntity(entity)}: chunks hold no entity lists any more (the level's entity sections do), so there is nothing to remove. */
    public static void chunkRemoveEntity(net.minecraft.world.level.chunk.LevelChunk chunk, Entity entity) {
    }

    // ------------------------------------------------------------------ worldgen tail (1.16 members a few mods still reach)

    /** 1.16's {@code new MutableBoundingBox(x0, z0, x1, z1)}: a column box, y 1 to 512 (as 1.16's constructor set them). */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox columnBox(int minX, int minZ, int maxX, int maxZ) {
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(minX, 1, minZ, maxX, 512, maxZ);
    }

    /**
     * 1.16's {@code StructureBlockTileEntity.loadStructure(level, requireSameSize)}: in LOAD mode with a name, finds the template; with
     * {@code requireSameSize} it places it only when the block's size already matches (else records the new size and answers false), otherwise it
     * places it. 1.21.1 splits this into {@code placeStructureIfSameSize} and {@code placeStructure}; the block update 1.16 sent when the size
     * changed is sent here too.
     */
    public static boolean loadStructure(net.minecraft.world.level.block.entity.StructureBlockEntity be, net.minecraft.server.level.ServerLevel level,
            boolean requireSameSize) {
        Vec3i before = be.getStructureSize();
        boolean placed;
        if (requireSameSize) {
            placed = be.placeStructureIfSameSize(level);
        } else if (be.getMode() != net.minecraft.world.level.block.state.properties.StructureMode.LOAD || !be.hasStructureName()
                || be.getStructureName() == null
                || level.getStructureManager().get(net.minecraft.resources.ResourceLocation.tryParse(be.getStructureName())).isEmpty()) {
            return false;
        } else {
            be.placeStructure(level);
            placed = true;
        }
        if (!before.equals(be.getStructureSize())) {
            BlockState state = level.getBlockState(be.getBlockPos());
            level.sendBlockUpdated(be.getBlockPos(), state, state, 3);
        }
        return placed;
    }

    /** 1.16's {@code WritableRegistry.register(key, value, lifecycle)} answered the value (1.18.2 a holder): registered as 1.19.2's call is. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object registerValue(WritableRegistry registry, ResourceKey key, Object value, com.mojang.serialization.Lifecycle lifecycle) {
        if (replacedStem(registry, key, value)) return value;
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Common1192.register(registry, key, value, lifecycle).value();
    }

    /**
     * A dimension registered under a key that a registry still being put together holds: up to 1.17.1 the new one took its place (a world type
     * registers its own nether over the one of {@code DimensionType.defaultDimensions}). False when there is nothing to replace.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean replacedStem(net.minecraft.core.Registry registry, ResourceKey key, Object value) {
        if (!(registry instanceof net.minecraft.core.MappedRegistry mapped) || mapped.frozen
                || !registry.key().equals(net.minecraft.core.registries.Registries.LEVEL_STEM) || !registry.containsKey(key)) return false;
        org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryOverrides1201.replace(mapped, key, value);
        return true;
    }

    /**
     * 1.16's {@code registerOrOverride(id, key, value, lifecycle)} answered the value. In a dimension registry that is still being put together (a world
     * type's changed settings) the value takes the place of the one held, as it did; elsewhere it is registered (or kept) as 1.19.2's call is.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object registerOrOverrideValue(WritableRegistry registry, java.util.OptionalInt id, ResourceKey key, Object value,
            com.mojang.serialization.Lifecycle lifecycle) {
        if (replacedStem(registry, key, value)) return value;
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Pools1192.registerOrOverride(registry, id, key, value, lifecycle).value();
    }

    /** {@code playerProvider.getPlayers(pos, boundaryOnly)} on the interface (1.16 answered a stream). */
    public static Stream<ServerPlayer> providerPlayers(net.minecraft.server.level.ChunkHolder.PlayerProvider provider, ChunkPos pos, boolean boundaryOnly) {
        return provider.getPlayers(pos, boundaryOnly).stream();
    }

    /**
     * 1.16's {@code ProtocolType.createPacket(direction, id)}: an empty packet of that id, built with its no-argument constructor, or null for an id
     * without one. 1.17 made packets read their contents in the constructor and 1.20.5 builds them only from stream codecs, so no packet can be made
     * empty by id: null, as 1.16 answered past the last id. Callers are packet-id listings (a mod's debug dump stops at the first null).
     */
    public static net.minecraft.network.protocol.Packet<?> createPacket(net.minecraft.network.ConnectionProtocol protocol,
            net.minecraft.network.protocol.PacketFlow flow, int id) {
        return null;
    }

    /**
     * 1.16's {@code Entity.yChunk}: the chunk section (y) the entity was filed in, which followed it as it moved (1.17 files entities in section
     * storage by position): the section of its position now.
     */
    public static int yChunk(net.minecraft.world.entity.Entity entity) {
        return net.minecraft.core.SectionPos.blockToSectionCoord(entity.getBlockY());
    }

    /** Forge 36's {@code entity.getDimensionsForge(pose)} (a hook over vanilla's size; Forge 37 dropped it): the entity's size in that pose. */
    public static net.minecraft.world.entity.EntityDimensions dimensionsForge(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.Pose pose) {
        return entity.getDimensions(pose);
    }

    /** 1.16's {@code FishingBobberEntity.bringInHookedEntity()} (later {@code pullEntity(entity)}): pulls the hooked entity towards the angler. */
    public static void bringInHookedEntity(net.minecraft.world.entity.projectile.FishingHook hook) {
        net.minecraft.world.entity.Entity hooked = hook.getHookedIn();
        if (hooked != null) hook.pullEntity(hooked);
    }

    /** {@code new CommandFunction(id, entries)} up to 1.16.5: each entry of the mod is one action; the queue of further steps is the game's own now. */
    public static net.minecraft.commands.functions.CommandFunction<net.minecraft.commands.CommandSourceStack> commandFunction(
            net.minecraft.resources.ResourceLocation id, FunctionEntry1165[] entries) {
        java.util.List<net.minecraft.commands.execution.UnboundEntryAction<net.minecraft.commands.CommandSourceStack>> actions = new java.util.ArrayList<>();
        for (FunctionEntry1165 entry : entries) {
            actions.add((source, context, frame) -> entry.execute(source.getServer().getFunctions(), source, new java.util.ArrayDeque<>(), context.forkLimit()));
        }
        return new net.minecraft.commands.functions.PlainTextFunction<>(id, actions);
    }

    /** Forge's {@code block.beginLeaveDecay(state, level, pos)}: nothing but for leaves, which 1.13 and later tell by their neighbours. */
    public static void beginLeaveDecay(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos) {}
}
