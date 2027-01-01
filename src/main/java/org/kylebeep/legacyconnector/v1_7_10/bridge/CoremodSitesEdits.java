package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.kylebeep.legacyconnector.core.HurtCooldown;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.gui.ModernContainers1710;

/**
 * Coremod places at the start or the end of whole 1.7.10 methods: a stack and a tile entity read from saved data, a player's own data, the damage of a player,
 * explosions, the anvil, the enchanting table, the crafting lookup, leaves, trapdoors, slabs, fluids that harden, the temperature of a biome, the entity
 * tracker, spawners. Each is asked where the modern game does that job (a mixin that only applies when a coremod hooks the method) and in the layer's own
 * version of the method, which mods call and extend; the two never both run for one call.
 */
public final class CoremodSitesEdits {
    private CoremodSitesEdits() {}

    private static final Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;
    private static final Class<?> ACCESS = legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class;
    private static final Class<?> BLOCK = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
    private static final Class<?> PLAYER = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> STACK = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;
    private static final Class<?> TAG = legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound.class;
    private static final Class<?> BIOME = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.class;
    private static final Class<?> SPAWNER = legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.class;

    private static String[] heads(String method, String... loads) {
        return CoremodHookIndex.heads(method, loads);
    }

    public static void touch() {
        // loads the places (the start reports)
    }

    // ---- saved data

    private static final String[] STACK_LOAD = heads("net/minecraft/item/ItemStack.func_77949_a(Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/item/ItemStack;");
    /** ItemStack.loadItemStackFromNBT, first thing: told (it may change the tag). Value: the tag. */
    public static final Site STACK_LOADING = CoremodSites.site("stack about to be read", new Class<?>[] {TAG}, STACK_LOAD).returns(void.class);
    /** The same place, for a hook that answers the tag to read. */
    public static final Site STACK_LOADING_TAG = CoremodSites.site("tag a stack is read from", new Class<?>[] {TAG}, STACK_LOAD).returns(TAG);

    private static final String[] TILE_LOAD = heads("net/minecraft/tileentity/TileEntity.func_145827_c(Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/tileentity/TileEntity;");
    /** TileEntity.createAndLoadEntity, first thing: told (it may change the tag). Value: the tag. */
    public static final Site TILE_LOADING = CoremodSites.site("tile entity about to be read", new Class<?>[] {TAG}, TILE_LOAD).returns(void.class);
    public static final Site TILE_LOADING_TAG = CoremodSites.site("tag a tile entity is read from", new Class<?>[] {TAG}, TILE_LOAD).returns(TAG);

    /** The tag {@code ItemStack.loadItemStackFromNBT} reads. */
    public static legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound stackLoading(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        return loading(STACK_LOADING, STACK_LOADING_TAG, tag);
    }

    /** The tag {@code TileEntity.createAndLoadEntity} reads. */
    public static legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tileLoading(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        return loading(TILE_LOADING, TILE_LOADING_TAG, tag);
    }

    private static legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound loading(Site told, Site answers, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (tag == null) return null;
        if (told.listed() && told.active()) told.fire(tag);
        if (answers.listed() && answers.active()) return (legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound) answers.modify(0, tag);
        return tag;
    }

    /** EntityPlayer.writeEntityToNBT and readEntityFromNBT, first thing: a mod's own fields of the player. Values: player, tag. */
    public static final Site PLAYER_WRITE = CoremodSites.site("player data about to be written", new Class<?>[] {PLAYER, TAG},
            heads("net/minecraft/entity/player/EntityPlayer.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V", "aload 0", "aload 1"));
    public static final Site PLAYER_READ = CoremodSites.site("player data about to be read", new Class<?>[] {PLAYER, TAG},
            heads("net/minecraft/entity/player/EntityPlayer.func_70037_a(Lnet/minecraft/nbt/NBTTagCompound;)V", "aload 0", "aload 1"));

    public static void playerData(Player player, net.minecraft.nbt.CompoundTag tag, boolean write) {
        Site site = write ? PLAYER_WRITE : PLAYER_READ;
        if (site.active()) site.fire(EntityBridge.wrap(player), new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag));
    }

    /** The shim's own method, where no modern player writes or reads the tag. */
    public static void playerData(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag,
            boolean write) {
        Site site = write ? PLAYER_WRITE : PLAYER_READ;
        if (site.active()) site.fire(player, tag);
    }

    // ---- damage of a player

    private static final String[] PLAYER_HURT = heads("net/minecraft/entity/player/EntityPlayer.func_70665_d(Lnet/minecraft/util/DamageSource;F)V", "aload 0");
    private static final Class<?>[] PLAYER_HURT_VALUES = {PLAYER, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class};
    /** EntityPlayer.damageEntity, first thing, before Forge's LivingHurtEvent: the amount. Values: player, source, amount. */
    public static final Site PLAYER_HURT_AMOUNT = CoremodSites.site("damage a player takes", PLAYER_HURT_VALUES, PLAYER_HURT).returns(float.class).plain();
    /** The same place, for a hook that answers true when nothing is taken. */
    public static final Site PLAYER_HURT_REFUSED = CoremodSites.site("damage of a player refused", PLAYER_HURT_VALUES, PLAYER_HURT).returns(boolean.class).plain();
    /** The same place, for a hook that is only told. */
    public static final Site PLAYER_HURT_TOLD = CoremodSites.site("before a player is damaged", PLAYER_HURT_VALUES, PLAYER_HURT).returns(void.class).plain();

    /** The hits being asked about on this thread: a hook that hits the same player again is turned away unless it hits harder, as the hurt cooldown did. */
    private static final ThreadLocal<Map<Player, Float>> HURTING = ThreadLocal.withInitial(IdentityHashMap::new);

    static void register(net.neoforged.bus.api.IEventBus gameBus) {
        if (PLAYER_HURT_AMOUNT.listed()) {
            // before the bridge posts LivingHurtEvent (normal priority), which 1.7.10 did further down in the same method
            gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGH, (LivingIncomingDamageEvent e) -> {
                if (!(e.getEntity() instanceof Player player) || !PLAYER_HURT_AMOUNT.active() && !PLAYER_HURT_REFUSED.active() && !PLAYER_HURT_TOLD.active()) return;
                Map<Player, Float> hurting = HURTING.get();
                Float outer = hurting.get(player);
                if (outer != null && e.getAmount() <= outer) {
                    e.setCanceled(true);
                    return;
                }
                hurting.put(player, e.getAmount());
                try {
                    damaged(e, player, CoremodSitesEdits::playerHurt);
                } finally {
                    if (outer == null) hurting.remove(player);
                    else hurting.put(player, outer);
                }
            });
        }
    }

    interface Damage {
        float left(Player player, net.minecraft.world.damagesource.DamageSource source, float amount);
    }

    /**
     * Passes the damage of an incoming hit through {@code hook} as {@code damageEntity} had it: inside the hurt cooldown only what a stronger hit adds, and nothing
     * is asked for a hit the cooldown swallows.
     */
    static void damaged(LivingIncomingDamageEvent e, Player player, Damage hook) {
        boolean cooling = HurtCooldown.cooling(player.invulnerableTime, e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN));
        float last = cooling ? ((org.kylebeep.legacyconnector.mixin.LivingEntityHurtAccess) player).legacyconnector$lastHurt() : 0.0F;
        float amount = HurtCooldown.posted(e.getAmount(), cooling, last);
        if (!(amount > 0.0F)) return;
        float left = hook.left(player, e.getSource(), amount);
        if (left != amount) e.setAmount(HurtCooldown.back(left, cooling, last));
    }

    static float playerHurt(Player player, net.minecraft.world.damagesource.DamageSource source, float amount) {
        Object victim = EntityBridge.wrap(player);
        Object from = EventBridge1710.legacySource(source);
        if (PLAYER_HURT_TOLD.active()) PLAYER_HURT_TOLD.fire(victim, from, amount);
        if (PLAYER_HURT_REFUSED.active() && PLAYER_HURT_REFUSED.cancels(victim, from, amount)) return 0.0F;
        return PLAYER_HURT_AMOUNT.active() ? (Float) PLAYER_HURT_AMOUNT.modify(2, victim, from, amount) : amount;
    }

    // ---- explosions

    /** Explosion.doExplosionA, first thing: a hook changes the explosion, or answers true when nothing happens. Value: the explosion. */
    public static final Site EXPLOSION = CoremodSites.site("explosion about to happen", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.Explosion.class},
            heads("net/minecraft/world/Explosion.func_77278_a()V", "aload 0"));

    /** What a hook left of an explosion. */
    public record Blast(boolean cancelled, float size, double x, double y, double z, boolean fire, boolean breaks) {}

    /** A mod's own explosion object and the modern one that carries it out, while {@code doExplosionA} runs. */
    private record OwnBlast(legacyconnector.v1_7_10.net.minecraft.world.Explosion legacy, net.minecraft.world.level.Explosion modern) {}

    private static final ThreadLocal<OwnBlast> OWN_BLAST = new ThreadLocal<>();

    /** {@code doExplosionA} of a mod's own explosion: the hook gets that object. */
    public static void explode(legacyconnector.v1_7_10.net.minecraft.world.Explosion legacy, net.minecraft.world.level.Explosion modern) {
        if (!EXPLOSION.listed()) {
            modern.explode();
            return;
        }
        OwnBlast outer = OWN_BLAST.get();
        OWN_BLAST.set(new OwnBlast(legacy, modern));
        try {
            modern.explode();
        } finally {
            if (outer == null) OWN_BLAST.remove();
            else OWN_BLAST.set(outer);
        }
    }

    /** {@link #EXPLOSION} for the modern explosion about to look for its blocks; null when no hook runs. */
    public static Blast explosion(net.minecraft.world.level.Explosion modern, Level level, boolean fire, boolean breaks) {
        if (!EXPLOSION.active()) return null;
        OwnBlast own = OWN_BLAST.get();
        boolean mine = own != null && own.modern == modern;
        var e = mine ? own.legacy : EventBridge1710.legacyExplosion(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), modern);
        if (!mine) {
            e.isFlaming = fire;
            e.isSmoking = breaks;
        }
        boolean cancelled = EXPLOSION.cancels(e);
        if (!mine) {
            for (Object o : e.affectedBlockPositions) {
                if (o instanceof legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition p) modern.getToBlow().add(new BlockPos(p.chunkPosX, p.chunkPosY, p.chunkPosZ));
            }
        }
        return new Blast(cancelled, e.explosionSize, e.explosionX, e.explosionY, e.explosionZ, e.isFlaming, e.isSmoking);
    }

    // ---- anvil, enchanting table, crafting

    /** ContainerRepair.updateRepairOutput, last thing (each of its returns): result, cost and material cost may be set anew. Value: the container. */
    public static final Site ANVIL = CoremodSites.site("anvil result worked out", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.inventory.ContainerRepair.class},
            "net/minecraft/inventory/ContainerRepair.func_82848_d()V#tail");

    /** The cost and the material cost after the hooks, or null when none ran. */
    public static int[] anvil(AnvilMenu menu) {
        if (!ANVIL.active() || !(ModernContainers1710.of(menu) instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerRepair view)) return null;
        ANVIL.fire(view);
        return new int[] {view.maximumCost, view.mcc$materialCost()};
    }

    /** ContainerEnchantment.onCraftMatrixChanged, last thing. Values: the container, the changed inventory. */
    public static final Site ENCHANTING = CoremodSites.site("enchanting levels worked out",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.inventory.ContainerEnchantment.class, legacyconnector.v1_7_10.net.minecraft.inventory.IInventory.class},
            "net/minecraft/inventory/ContainerEnchantment.func_75130_a(Lnet/minecraft/inventory/IInventory;)V#tail");

    /** The view's levels are the menu's own array; the hint of a slot whose level changed follows it. */
    public static void enchanting(EnchantmentMenu menu, net.minecraft.world.Container changed) {
        if (!ENCHANTING.active() || !(ModernContainers1710.of(menu) instanceof legacyconnector.v1_7_10.net.minecraft.inventory.ContainerEnchantment view)) return;
        int[] before = menu.costs.clone();
        ENCHANTING.fire(view, changed == menu.slots.get(0).container ? view.tableInventory
                : ENCHANTING.wants(1) ? org.kylebeep.legacyconnector.v1_7_10.gui.ModernInventory1710.of(changed) : null);
        // a hook may put an array of its own in the field
        if (view.enchantLevels != menu.costs) {
            for (int i = 0; i < 3 && i < view.enchantLevels.length; i++) menu.costs[i] = view.enchantLevels[i];
            view.enchantLevels = menu.costs;
        }
        if (!(view.mcc$world() instanceof legacyconnector.v1_7_10.net.minecraft.world.World world) || !(world.mcc$levelObject() instanceof ServerLevel level)) return;
        var stack = menu.slots.get(0).getItem();
        for (int i = 0; i < 3; i++) {
            if (menu.costs[i] == before[i]) continue;
            menu.enchantClue[i] = menu.levelClue[i] = -1;
            if (menu.costs[i] <= 0 || stack.isEmpty()) continue;
            var choice = menu.getEnchantmentList(level.registryAccess(), stack, i, menu.costs[i]);
            if (choice == null || choice.isEmpty()) continue;
            var shown = choice.get(level.random.nextInt(choice.size()));
            menu.enchantClue[i] = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).asHolderIdMap().getId(shown.enchantment);
            menu.levelClue[i] = shown.level;
        }
    }

    private static final String LOOKUP = "net/minecraft/item/crafting/CraftingManager.func_82787_a(Lnet/minecraft/inventory/InventoryCrafting;Lnet/minecraft/world/World;)"
            + "Lnet/minecraft/item/ItemStack;#head";
    private static final Class<?>[] LOOKUP_VALUES = {legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.class,
            legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting.class, WORLD};
    /** CraftingManager.findMatchingRecipe, first thing: a stack is the result. Values: manager, grid, world. */
    public static final Site CRAFTING = CoremodSites.site("crafting result", LOOKUP_VALUES, "=" + LOOKUP).returns(STACK);
    /** The same place asked in two steps: whether the mod answers for the grid, and then what. */
    public static final Site CRAFTING_ASKED = CoremodSites.site("crafting result is the mod's", LOOKUP_VALUES, "=" + LOOKUP).returns(boolean.class);
    public static final Site CRAFTING_ANSWER = CoremodSites.site("crafting result of the mod", LOOKUP_VALUES, "=" + LOOKUP + "@2").returns(STACK);

    /** The stack a hook answers for a grid, as the only element of an array (null inside: nothing comes of it), or null when the recipes are to be asked. */
    public static Object[] crafting(legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting grid, legacyconnector.v1_7_10.net.minecraft.world.World world) {
        if (!CRAFTING.listed() || grid == null) return null;
        var manager = legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance();
        Object[] result = CRAFTING.active() ? CRAFTING.first(manager, grid, world) : null;
        if (result != null) return result;
        if (CRAFTING_ASKED.active() && CRAFTING_ANSWER.active() && CRAFTING_ASKED.cancels(manager, grid, world)) return CRAFTING_ANSWER.answer(manager, grid, world);
        return null;
    }

    /** {@link #crafting} for a modern crafting window: the result, or null when the recipes are to be asked. */
    public static net.minecraft.world.item.ItemStack crafting(CraftingContainer grid, Level level) {
        if (level.isClientSide || !CRAFTING.active() && !CRAFTING_ASKED.active()) return null;
        Object[] answer = crafting(new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting(grid), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level));
        if (answer == null) return null;
        return answer[0] instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack ? legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(stack) : net.minecraft.world.item.ItemStack.EMPTY;
    }

    // ---- blocks

    /** BlockLeaves.updateTick, first thing: true ends it. Values: block, world, x, y, z, random. */
    public static final Site LEAVES = CoremodSites.site("leaves tick", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class, java.util.Random.class},
            heads("net/minecraft/block/BlockLeaves.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V", "aload 1"));

    /** BlockTrapDoor.onNeighborBlockChange, first thing: true ends it. Values: block, world, x, y, z, the neighbour. */
    public static final Site TRAPDOOR = CoremodSites.site("trapdoor hears of a neighbour", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class, BLOCK},
            heads("net/minecraft/block/BlockTrapDoor.func_149695_a(Lnet/minecraft/world/World;IIILnet/minecraft/block/Block;)V", "aload 1"));

    /** BlockLiquid.func_149805_n, first thing (lava beside water hardens): true leaves it as it is. Values: block, world, x, y, z. */
    public static final Site LIQUID_MIX = CoremodSites.site("fluid meets another", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class},
            heads("net/minecraft/block/BlockLiquid.func_149805_n(Lnet/minecraft/world/World;III)V", "aload 1", "iload 2", "iload 3", "iload 4"));

    /** BlockSlab.setBlockBoundsBasedOnState, last thing: a hook sets other bounds on the block. Values: block, world, x, y, z. */
    public static final Site SLAB_BOUNDS = CoremodSites.site("slab bounds", new Class<?>[] {BLOCK, ACCESS, int.class, int.class, int.class},
            "net/minecraft/block/BlockSlab.func_149719_a(Lnet/minecraft/world/IBlockAccess;III)V#tail");

    /** Whether a hook ends the random tick of a leaf block. */
    public static boolean leavesTicked(BlockState state, ServerLevel level, BlockPos pos) {
        if (!LEAVES.active()) return false;
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        return LEAVES.cancels(BlockBridge.legacyBlock(state), world, pos.getX(), pos.getY(), pos.getZ(), world.rand);
    }

    public static boolean leavesTicked(legacyconnector.v1_7_10.net.minecraft.block.Block block, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            java.util.Random random) {
        return LEAVES.active() && LEAVES.cancels(block, world, x, y, z, random);
    }

    /** Whether a hook keeps a trapdoor from hearing of its neighbour. */
    public static boolean trapdoorTold(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block neighbour) {
        return TRAPDOOR.active() && trapdoorTold(BlockBridge.legacyBlock(state), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(),
                BlockBridge.legacyBlock(neighbour.defaultBlockState()));
    }

    public static boolean trapdoorTold(legacyconnector.v1_7_10.net.minecraft.block.Block block, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.block.Block neighbour) {
        return TRAPDOOR.active() && TRAPDOOR.cancels(block, world, x, y, z, neighbour);
    }

    /** Whether a hook keeps a fluid from hardening here (1.7.10's own two fluids; a modern mod's fluid never went through that method). */
    public static boolean liquidKept(Level level, BlockPos pos) {
        if (!LIQUID_MIX.active()) return false;
        var block = BlockBridge.legacyBlock(level.getBlockState(pos));
        return block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid
                && liquidKept(block, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
    }

    public static boolean liquidKept(legacyconnector.v1_7_10.net.minecraft.block.Block block, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return LIQUID_MIX.active() && LIQUID_MIX.cancels(block, world, x, y, z);
    }

    /** Set while a hook is asked for bounds: the shapes it reads itself are the game's. */
    private static final ThreadLocal<Boolean> IN_SLAB = new ThreadLocal<>();

    /** The shape of a modern slab after the hooks. */
    public static VoxelShape slab(BlockState state, BlockGetter level, BlockPos pos, VoxelShape shape) {
        // the game asks each state once without a world while it starts
        if (level == EmptyBlockGetter.INSTANCE || shape.isEmpty() || !SLAB_BOUNDS.active() || IN_SLAB.get() != null) return shape;
        var block = BlockBridge.legacyBlock(state);
        if (block == null) return shape;
        var own = shape.bounds();
        IN_SLAB.set(Boolean.TRUE);
        try {
            synchronized (block) { // the bounds are fields of the one block; chunks are built on several threads
                float[] before = bounds(block);
                block.setBlockBounds((float) own.minX, (float) own.minY, (float) own.minZ, (float) own.maxX, (float) own.maxY, (float) own.maxZ);
                float[] given = bounds(block);
                SLAB_BOUNDS.fire(block, BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ());
                float[] left = bounds(block);
                block.setBlockBounds(before[0], before[1], before[2], before[3], before[4], before[5]);
                if (java.util.Arrays.equals(given, left) || left[0] >= left[3] || left[1] >= left[4] || left[2] >= left[5]) return shape;
                return Shapes.box(left[0], left[1], left[2], left[3], left[4], left[5]);
            }
        } finally {
            IN_SLAB.remove();
        }
    }

    private static float[] bounds(legacyconnector.v1_7_10.net.minecraft.block.Block b) {
        return new float[] {(float) b.getBlockBoundsMinX(), (float) b.getBlockBoundsMinY(), (float) b.getBlockBoundsMinZ(), (float) b.getBlockBoundsMaxX(),
                (float) b.getBlockBoundsMaxY(), (float) b.getBlockBoundsMaxZ()};
    }

    /** The end of the shim's own method, for a mod's slab. */
    public static void slabBounds(legacyconnector.v1_7_10.net.minecraft.block.Block block, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (SLAB_BOUNDS.active()) SLAB_BOUNDS.fire(block, world, x, y, z);
    }

    // ---- biome temperature

    private static final String TEMPERATURE_AT = "net/minecraft/world/biome/BiomeGenBase.func_150564_a(III)F";
    /** BiomeGenBase.getFloatTemperature(x, y, z), first thing: the temperature a hook answers with. Values: biome, x, y, z. */
    public static final Site TEMPERATURE = CoremodSites.site("biome temperature at a place", new Class<?>[] {BIOME, int.class, int.class, int.class},
            heads(TEMPERATURE_AT, "iload 2"));
    /** The same method, on the number it returns (below and above the height from which it gets colder). Values: biome, x, y, z, temperature. */
    public static final Site TEMPERATURE_RESULT = CoremodSites.site("biome temperature worked out", new Class<?>[] {BIOME, int.class, int.class, int.class, float.class},
            TEMPERATURE_AT + "#after:fsub", TEMPERATURE_AT + "#after:getfield net/minecraft/world/biome/BiomeGenBase.field_76750_F F").returns(float.class).plain();
    private static final Map<Biome, ResourceLocation> BIOME_KEYS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** What the hooks make of a temperature; {@code own} is the game's. */
    public static float temperature(legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase biome, int x, int y, int z, java.util.function.Supplier<Float> own) {
        if (TEMPERATURE.active()) {
            Number at = TEMPERATURE.constant(biome, x, y, z);
            if (at != null) return at.floatValue();
        }
        float t = own.get();
        return TEMPERATURE_RESULT.active() && TEMPERATURE_RESULT.modify(4, biome, x, y, z, t) instanceof Float f && Float.isFinite(f) ? f : t;
    }

    public static float temperature(Biome biome, BlockPos pos, float own) {
        if (!TEMPERATURE.active() && !TEMPERATURE_RESULT.active()) return own;
        var legacy = TEMPERATURE.wants(0) || TEMPERATURE_RESULT.wants(0) ? legacy(biome) : null;
        return temperature(legacy, pos.getX(), pos.getY(), pos.getZ(), () -> own);
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase legacy(Biome biome) {
        ResourceLocation key = BIOME_KEYS.get(biome);
        if (key == null) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            key = server == null ? null : server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getKey(biome);
            if (key == null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) key = Client.biomeKey(biome);
            if (key == null) return null;
            BIOME_KEYS.put(biome, key);
        }
        return LegacyEntitySpawns.legacyBiome(key);
    }

    // ---- entity tracker

    /** EntityTracker.addEntityToTracker(entity), first thing. Values: the tracker, the entity. */
    public static final Site TRACKED = CoremodSites.site("entity tracked",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker.class, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class},
            heads("net/minecraft/entity/EntityTracker.func_72786_a(Lnet/minecraft/entity/Entity;)V"));

    /** An entity the server starts to track. Lightning never was: 1.7.10 kept it apart and sent it once. */
    public static void tracked(net.minecraft.world.entity.Entity entity) {
        if (entity instanceof net.neoforged.neoforge.entity.PartEntity || entity instanceof net.minecraft.world.entity.LightningBolt) return;
        if (!TRACKED.active()) return;
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(entity.level());
        tracked(TRACKED.wants(0) && world instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldServer server ? server.getEntityTracker() : null, EntityBridge.wrap(entity));
    }

    /** The shim's own method, which a mod calls itself. */
    public static void tracked(legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker tracker, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (TRACKED.active()) TRACKED.fire(tracker, entity);
    }

    // ---- spawner

    /** MobSpawnerBaseLogic.isActivated, first thing: a hook answers for it. Value: the spawner. */
    public static final Site SPAWNER_ACTIVE = CoremodSites.site("spawner is active", new Class<?>[] {SPAWNER},
            heads("net/minecraft/tileentity/MobSpawnerBaseLogic.func_98279_f()Z", "aload 0"));

    // ---- the client

    /** Places of the client's classes (loaded there only). */
    public static final class Client {
        private Client() {}

        private static final Class<?> TESS = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.class;

        /** Tessellator.draw, first thing: a hook may answer for it. Value: the tessellator. */
        public static final Site TESSELLATOR = CoremodSites.site("tessellator draws", new Class<?>[] {TESS},
                heads("net/minecraft/client/renderer/Tessellator.func_78381_a()I", "aload 0"));

        /** RenderGlobal.renderEntities, first thing, for each of a frame's two passes: true ends it. Values: the renderer, viewer, camera, partial tick. */
        public static final Site WORLD_ENTITIES = CoremodSites.site("entities about to be drawn",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal.class, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class,
                        legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.ICamera.class, float.class},
                heads("net/minecraft/client/renderer/RenderGlobal.func_147589_a(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/renderer/culling/ICamera;F)V"));

        /** EntityPlayerSP.onLivingUpdate, first thing: true ends it. Value: the client's player. */
        public static final Site PLAYER_STEP = CoremodSites.site("client player step",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP.class},
                heads("net/minecraft/client/entity/EntityPlayerSP.func_70636_d()V", "aload 0"));

        /** cpw.mods.fml.client.FMLClientHandler.getGuiFactoryFor, first thing: the factory of a mod's config screen. Values: the handler, the mod. */
        public static final Site GUI_FACTORY = CoremodSites.site("config screen factory of a mod",
                new Class<?>[] {legacyconnector.v1_7_10.cpw.mods.fml.client.FMLClientHandler.class, legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer.class},
                heads("cpw/mods/fml/client/FMLClientHandler.getGuiFactoryFor(Lcpw/mods/fml/common/ModContainer;)Lcpw/mods/fml/client/IModGuiFactory;", "aload 0"))
                .returns(legacyconnector.v1_7_10.cpw.mods.fml.client.IModGuiFactory.class);

        /** cpw.mods.fml.client.GuiModList.initGui, last thing: a hook adds buttons to FML's list of mods. Value: the screen. */
        public static final Site MOD_LIST = CoremodSites.site("list of mods laid out", new Class<?>[] {legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList.class},
                "cpw/mods/fml/client/GuiModList.func_73866_w_()V#tail");

        static void touch() {}

        static ResourceLocation biomeKey(Biome biome) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? null : level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getKey(biome);
        }

        /** What {@code Tessellator.draw} returned because of a hook, or null when it draws. */
        public static Integer tessellatorDraws(legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator tessellator) {
            Number answer = TESSELLATOR.active() ? TESSELLATOR.constant(tessellator) : null;
            return answer == null ? null : answer.intValue();
        }

        public static boolean worldEntities(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal renderer,
                legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase viewer, legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.ICamera camera, float partial) {
            return WORLD_ENTITIES.active() && WORLD_ENTITIES.cancels(renderer, viewer, camera, partial);
        }

        /** Whether a hook ends the step of the client's player. */
        public static boolean playerSteps(net.minecraft.client.player.LocalPlayer player) {
            return PLAYER_STEP.active() && PLAYER_STEP.cancels(EntityBridge.wrap(player));
        }

        /** The factory a hook answers for a mod's config screen, or null. */
        public static legacyconnector.v1_7_10.cpw.mods.fml.client.IModGuiFactory guiFactory(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer mod) {
            if (mod == null || !GUI_FACTORY.active()) return null;
            Object[] answer = GUI_FACTORY.first(legacyconnector.v1_7_10.cpw.mods.fml.client.FMLClientHandler.instance(), mod);
            return answer == null ? null : (legacyconnector.v1_7_10.cpw.mods.fml.client.IModGuiFactory) answer[0];
        }

        public static void modList(legacyconnector.v1_7_10.cpw.mods.fml.client.GuiModList screen) {
            if (MOD_LIST.active()) MOD_LIST.fire(screen);
        }
    }
}
