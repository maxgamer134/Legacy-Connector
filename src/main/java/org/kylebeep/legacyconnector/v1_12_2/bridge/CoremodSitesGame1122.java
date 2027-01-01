package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of Minecraft 1.12.2's common game code where coremods put hooks (round 7 of {@link CoremodSites1122}): pistons (the moving block's tick and landing,
 * the push planner), the anvil's enchantment rules, the enchanting table's candidates, enchantment values and names, food eaten, the profiler, chest and
 * container minecart sizes and stack limits, player model parts, the sweep attack, entity sizes, the tick of legacy tile entities, village church and doors,
 * the bed explosion. Each site is keyed to the vanilla place; the 1.12.2 shim methods and the hook mixins named {@code *Game1122Mixin} in
 * {@code org.kylebeep.legacyconnector.mixin} call the methods here. Nothing here knows a mod.
 */
public final class CoremodSitesGame1122 {
    private CoremodSitesGame1122() {}

    /** Initialises the sites (so the start report sees their keys). */
    static void touch() {
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods");

    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
    private static final Class<?> WORLD_SERVER = legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> FACING = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> ITEM_FOOD = legacyconnector.v1_12_2.net.minecraft.item.ItemFood.class;
    private static final Class<?> FOOD_STATS = legacyconnector.v1_12_2.net.minecraft.util.FoodStats.class;
    private static final Class<?> DAMAGE = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class;
    private static final Class<?> ENCHANTMENT = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.class;
    private static final Class<?> ENCHANTMENT_DATA = legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData.class;
    private static final Class<?> CREATURE = legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.class;
    private static final Class<?> MODEL_PART = legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts.class;
    private static final Class<?> NBT_COMPOUND = legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound.class;
    private static final Class<?> NBT_LIST =legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList.class;
    private static final Class<?> TILE_PISTON = legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston.class;
    private static final Class<?> PUSH_HELPER = legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper.class;
    private static final Class<?> TICKABLE = legacyconnector.v1_12_2.net.minecraft.util.ITickable.class;
    private static final Class<?> BOX = legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox.class;
    private static final Class<?> CHURCH = legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Church.class;
    private static final Class<?> VILLAGE_START = legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Start.class;
    private static final Class<?> DOOR = legacyconnector.v1_12_2.net.minecraft.block.BlockDoor.class;

    private static final String MC = "net/minecraft/";
    private static final String SET_BLOCK = "func_180501_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;I)Z";
    private static final String PISTON = MC + "tileentity/TileEntityPiston.";
    private static final String PISTON_BASE = MC + "block/BlockPistonBase.";
    private static final String REPAIR = MC + "inventory/ContainerRepair.func_82848_d()V#";
    private static final String FOOD = MC + "util/FoodStats.";
    private static final String HELPER = MC + "enchantment/EnchantmentHelper.";
    private static final String PROFILER = MC + "profiler/Profiler.";
    private static final String CHEST = MC + "tileentity/TileEntityChest.";
    private static final String CART = MC + "entity/item/EntityMinecartContainer.";
    private static final String VILLAGE = MC + "world/gen/structure/StructureVillagePieces$";

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos(BlockPos pos) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable());
    }

    // ---- pistons: the moving block (TileEntityPiston.update / clearPistonTileEntity; 1.21 PistonMovingBlockEntity.tick / finalTick)

    /** TileEntityPiston.update, first thing. Value: the moving block. */
    public static final Site PISTON_TICK = CoremodSites.site("moving piston block tick", new Class<?>[] {TILE_PISTON},
            PISTON + "func_73660_a()V#after:aload 0").returns(void.class);
    /**
     * TileEntityPiston.update, when the move is done, before the moving block is replaced (the same key as {@link #PISTON_TICK}, for the hooks that take the
     * world and position instead of the moving block). Values: world, position.
     */
    public static final Site PISTON_FINISHING = CoremodSites.site("moving piston block finishing", new Class<?>[] {WORLD, BLOCK_POS},
            PISTON + "func_73660_a()V#after:aload 0").returns(void.class);
    /** TileEntityPiston.update / clearPistonTileEntity, in place of {@code world.setBlockState(pos, movedState, flags)}. Values: world, position, state, flags. */
    public static final Site PISTON_SET_BLOCK = CoremodSites.site("moved block put in place", new Class<?>[] {WORLD, BLOCK_POS, STATE, int.class},
            PISTON + "func_73660_a()V#replace:" + SET_BLOCK, PISTON + "func_145866_f()V#replace:" + SET_BLOCK).returns(boolean.class);
    /** The same methods, after the moved block was put in place. Value: the moving block. */
    public static final Site PISTON_PLACED = CoremodSites.site("moved block put in place (after)", new Class<?>[] {TILE_PISTON},
            PISTON + "func_73660_a()V#after:invokevirtual net/minecraft/world/World." + SET_BLOCK,
            PISTON + "func_145866_f()V#after:invokevirtual net/minecraft/world/World." + SET_BLOCK).returns(void.class);

    private static final boolean MOVING_LISTED = PISTON_TICK.listed() || PISTON_FINISHING.listed() || PISTON_SET_BLOCK.listed() || PISTON_PLACED.listed();

    /** Whether a hook of the moving block is listed (known from the start). */
    public static boolean movingListed() {
        return MOVING_LISTED;
    }

    private static legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston pistonView(Level level,
            net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving) {
        try {
            return TileViews1122.view(WorldBridge1122.wrap(level), moving) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston p ? p : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** {@link #PISTON_TICK} for a moving block of the game. */
    public static void pistonTick(Level level, net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving) {
        if (!PISTON_TICK.listed() || level == null || !PISTON_TICK.active()) return;
        var view = pistonView(level, moving);
        if (view != null) PISTON_TICK.fire(view);
    }

    /** {@link #PISTON_FINISHING}: only while the position still holds the moving block (the hooks read its facing). */
    public static void pistonFinishing(Level level, BlockPos pos) {
        if (!PISTON_FINISHING.listed() || level == null || !PISTON_FINISHING.active()) return;
        if (!level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.MOVING_PISTON)) return;
        PISTON_FINISHING.fire(WorldBridge1122.wrap(level), pos(pos));
    }

    /** {@link #PISTON_SET_BLOCK}: true when a hook put the block in place itself (the game's own setBlock is then left out). */
    public static boolean pistonSetBlock(Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int flags) {
        if (!PISTON_SET_BLOCK.listed() || level == null || !PISTON_SET_BLOCK.active()) return false;
        var legacyState = StatesBridge1122.toLegacy(state);
        if (legacyState == null) return false;
        return PISTON_SET_BLOCK.stands(WorldBridge1122.wrap(level), pos(pos), legacyState, flags);
    }

    /** {@link #PISTON_PLACED} for a moving block of the game. */
    public static void pistonPlaced(Level level, net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving) {
        if (!PISTON_PLACED.listed() || level == null || !PISTON_PLACED.active()) return;
        var view = pistonView(level, moving);
        if (view != null) PISTON_PLACED.fire(view);
    }

    /** The shim's own moving blocks (legacy pistons): {@link #PISTON_TICK} / {@link #PISTON_PLACED}. */
    public static void legacyPiston(Site site, Object piston) {
        if (site.listed() && piston != null && site.active()) site.fire(piston);
    }

    /** The shim's own moving blocks: {@link #PISTON_FINISHING}. */
    public static void legacyPistonFinishing(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (!PISTON_FINISHING.listed() || world == null || pos == null) return;
        Level level = world.mcc$level();
        if (level != null) pistonFinishing(level, pos.mcc$modern());
    }

    /** The shim's own moving blocks: {@link #PISTON_SET_BLOCK}, true when a hook put the block in place itself. */
    public static boolean legacyPistonSetBlock(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, int flags) {
        return PISTON_SET_BLOCK.listed() && world != null && PISTON_SET_BLOCK.active() && PISTON_SET_BLOCK.stands(world, pos, state, flags);
    }

    /** The shim's own pistons (BlockPistonBase.doMove / checkForMove): the planner the hooks answer, or {@code helper}. */
    public static legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper legacyPushPlanner(
            legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper helper, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, boolean extending) {
        if (!PUSH_PLANNER.listed() || !PUSH_PLANNER.active()) return helper;
        Object r = PUSH_PLANNER.modify(0, helper, world, pos, facing, extending);
        return r instanceof legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper h ? h : helper;
    }

    /** The shim's own pistons: {@link #PUSH_PLANNED}. */
    public static void legacyPushPlanned(legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper helper,
            legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, boolean extending) {
        if (PUSH_PLANNED.listed() && PUSH_PLANNED.active()) PUSH_PLANNED.fire(helper, world, facing, extending);
    }

    // ---- pistons: the push planner (BlockPistonBase.doMove / checkForMove; 1.21 PistonBaseBlock.moveBlocks / checkIfExtend)

    private static final String DO_MOVE = PISTON_BASE + "func_176319_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;Z)Z#";

    /**
     * BlockPistonBase.doMove and checkForMove, right after the push planner was made: the hook answers the planner to use (a coremod's own planner, which may
     * fall back to the one it was given). Values: the planner, world, piston position, piston facing, extending.
     */
    public static final Site PUSH_PLANNER = CoremodSites.site("piston push planner", new Class<?>[] {PUSH_HELPER, WORLD, BLOCK_POS, FACING, boolean.class},
            DO_MOVE + "after:invokespecial net/minecraft/block/state/BlockPistonStructureHelper.<init>(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/util/EnumFacing;Z)V",
            PISTON_BASE + "func_176316_e(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)V#const:1")
            .returns(legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper.class);
    /** BlockPistonBase.doMove, after the planner found the move possible, before the blocks are read. Values: the planner, world, piston facing, extending. */
    public static final Site PUSH_PLANNED = CoremodSites.site("piston push planned", new Class<?>[] {PUSH_HELPER, WORLD, FACING, boolean.class},
            DO_MOVE + "after:aload 5").returns(void.class);

    /** The planner the hooks answer for a game piston: the game's own one unless a hook gave its own (then a resolver that runs that one). */
    public static net.minecraft.world.level.block.piston.PistonStructureResolver pushPlanner(Level level, BlockPos pistonPos, Direction facing, boolean extending,
            net.minecraft.world.level.block.piston.PistonStructureResolver modern) {
        if (!PUSH_PLANNER.listed() || level == null || !PUSH_PLANNER.active()) return modern;
        try {
            var world = WorldBridge1122.wrap(level);
            var legacyPos = pos(pistonPos);
            var legacyFacing = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(facing);
            var view = new legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper(world, legacyPos, legacyFacing, extending, modern);
            Object r = PUSH_PLANNER.modify(0, view, world, legacyPos, legacyFacing, extending);
            if (r instanceof legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper helper && helper != view) {
                return new LegacyResolver(level, pistonPos, facing, extending, helper);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Piston push planner hook failed: {}", e.toString());
        }
        return modern;
    }

    /** {@link #PUSH_PLANNED}, for a game piston whose planner just found the move possible. */
    public static void pushPlanned(Level level, BlockPos pistonPos, Direction facing, boolean extending,
            net.minecraft.world.level.block.piston.PistonStructureResolver resolver) {
        if (!PUSH_PLANNED.listed() || level == null || !PUSH_PLANNED.active()) return;
        var world = WorldBridge1122.wrap(level);
        var legacyFacing = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(facing);
        var helper = resolver instanceof LegacyResolver legacy ? legacy.legacy
                : new legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper(world, pos(pistonPos), legacyFacing, extending, resolver);
        PUSH_PLANNED.fire(helper, world, legacyFacing, extending);
    }

    /** A game piston's planner that runs a coremod's legacy planner (its block lists turned into the game's positions); the game's own on a failure. */
    public static final class LegacyResolver extends net.minecraft.world.level.block.piston.PistonStructureResolver {
        final legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper legacy;
        private final List<BlockPos> push = new ArrayList<>();
        private final List<BlockPos> destroy = new ArrayList<>();
        private boolean fallback;

        LegacyResolver(Level level, BlockPos pistonPos, Direction facing, boolean extending,
                legacyconnector.v1_12_2.net.minecraft.block.state.BlockPistonStructureHelper legacy) {
            super(level, pistonPos, facing, extending);
            this.legacy = legacy;
        }

        @Override
        public boolean resolve() {
            push.clear();
            destroy.clear();
            fallback = false;
            try {
                boolean ok = legacy.canMove();
                for (var p : legacy.getBlocksToMove()) push.add(p.mcc$modern());
                for (var p : legacy.getBlocksToDestroy()) destroy.add(p.mcc$modern());
                return ok;
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("A coremod's piston planner failed, the game's own plans the move: {}", e.toString());
                fallback = true;
                return super.resolve();
            }
        }

        @Override
        public List<BlockPos> getToPush() {
            return fallback ? super.getToPush() : push;
        }

        @Override
        public List<BlockPos> getToDestroy() {
            return fallback ? super.getToDestroy() : destroy;
        }
    }

    // ---- anvil (ContainerRepair.updateRepairOutput; 1.21 AnvilMenu.createResult)

    /** Whether an enchantment of the right input fits the left item: the hook answers it. Values: enchantment, the item. */
    public static final Site ANVIL_FITS = CoremodSites.site("enchantment fits the item in the anvil", new Class<?>[] {ENCHANTMENT, ITEM_STACK},
            REPAIR + "after:istore 16").returns(boolean.class);
    /** Whether two enchantments may be combined: the hook answers it. Values: the left item's enchantment, the right input's enchantment. */
    public static final Site ANVIL_COMPATIBLE = CoremodSites.site("enchantments combine in the anvil", new Class<?>[] {ENCHANTMENT, ENCHANTMENT},
            REPAIR + "before:ifne").returns(boolean.class);
    /** The level an enchantment gets on the anvil's result: the hook caps it. Values: enchantment, level. */
    public static final Site ANVIL_LEVEL = CoremodSites.site("enchantment level on the anvil's result", new Class<?>[] {ENCHANTMENT, int.class},
            REPAIR + "after:iconst_1").returns(int.class).plain();

    /** The legacy enchantment of a game enchantment (by registry name), or null. */
    public static legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment legacyEnchantment(Holder<net.minecraft.world.item.enchantment.Enchantment> holder) {
        if (holder == null) return null;
        var key = holder.unwrapKey().orElse(null);
        return key == null ? null : legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByLocation(key.location().toString());
    }

    /** {@link #ANVIL_FITS}: enchanted books keep the game's answer (1.12 let any enchantment onto a book after this check). */
    public static boolean anvilFits(Holder<net.minecraft.world.item.enchantment.Enchantment> holder, net.minecraft.world.item.ItemStack stack, boolean value) {
        if (!ANVIL_FITS.listed() || stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) || !ANVIL_FITS.active()) return value;
        var legacy = legacyEnchantment(holder);
        if (legacy == null) return value;
        Object[] a = ANVIL_FITS.answer(legacy, Stacks1122.view(stack));
        return a != null && a[0] instanceof Boolean b ? b : value;
    }

    /** {@link #ANVIL_COMPATIBLE}. */
    public static boolean anvilCompatible(Holder<net.minecraft.world.item.enchantment.Enchantment> onItem, Holder<net.minecraft.world.item.enchantment.Enchantment> added,
            boolean value) {
        if (!ANVIL_COMPATIBLE.listed() || !ANVIL_COMPATIBLE.active()) return value;
        var a = legacyEnchantment(onItem);
        var b = legacyEnchantment(added);
        if (a == null || b == null) return value;
        Object[] r = ANVIL_COMPATIBLE.answer(a, b);
        return r != null && r[0] instanceof Boolean c ? c : value;
    }

    /**
     * The anvil's cap of a level at the enchantment's maximum: lifted while an {@link #ANVIL_LEVEL} hook is there, which then caps the level itself in
     * {@link #anvilLevel} (1.12's hook stood in for that cap, so it may also allow more than the maximum).
     */
    public static int anvilCap(int max) {
        return ANVIL_LEVEL.listed() && ANVIL_LEVEL.active() ? Integer.MAX_VALUE : max;
    }

    /** {@link #ANVIL_LEVEL}: the level the result gets; without an answer the game's cap (the enchantment's maximum level). */
    public static int anvilLevel(Holder<net.minecraft.world.item.enchantment.Enchantment> holder, int level) {
        if (!ANVIL_LEVEL.listed() || !ANVIL_LEVEL.active()) return level;
        int capped = Math.min(level, holder.value().getMaxLevel());
        var legacy = legacyEnchantment(holder);
        if (legacy == null) return capped;
        Object[] a = ANVIL_LEVEL.answer(legacy, level);
        return a != null && a[0] instanceof Number n && n.intValue() > 0 ? n.intValue() : capped;
    }

    // ---- enchantments

    /** EnchantmentHelper.getEnchantmentDatas: the hook answers the whole list. Values: the level, the item, whether treasure is allowed. */
    public static final Site TABLE_CANDIDATES = CoremodSites.site("enchantments the table may roll", new Class<?>[] {int.class, ITEM_STACK, boolean.class},
            HELPER + "func_185291_a(ILnet/minecraft/item/ItemStack;Z)Ljava/util/List;#replace:func_77557_a(Lnet/minecraft/item/Item;)Z").returns(List.class);
    /** EnchantmentHelper.removeIncompatible: the hook removes the entries that cannot go with the chosen one. Values: the list, the chosen entry. */
    public static final Site REMOVE_INCOMPATIBLE = CoremodSites.site("incompatible enchantments removed", new Class<?>[] {List.class, ENCHANTMENT_DATA},
            HELPER + "func_185282_a(Ljava/util/List;Lnet/minecraft/enchantment/EnchantmentData;)V#replace:next()Ljava/lang/Object;").returns(void.class);
    /** EnchantmentHelper.getEnchantments, the stack's enchantment list as read: the hook answers the list. Values: the list, the stack. */
    public static final Site ENCHANTMENT_LIST = CoremodSites.site("enchantment list of a stack", new Class<?>[] {NBT_LIST, ITEM_STACK},
            HELPER + "func_82781_a(Lnet/minecraft/item/ItemStack;)Ljava/util/Map;#after:invokevirtual net/minecraft/item/ItemStack.func_77986_q()"
                    + "Lnet/minecraft/nbt/NBTTagList;").returns(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList.class);
    /** EnchantmentHelper.getModifierForCreature, the total: the hooks add to it. Values: the total, the stack, the creature kind. */
    public static final Site CREATURE_DAMAGE = CoremodSites.site("extra damage against a kind of creature", new Class<?>[] {float.class, ITEM_STACK, CREATURE},
            HELPER + "func_152377_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/EnumCreatureAttribute;)F#after:getfield "
                    + "net/minecraft/enchantment/EnchantmentHelper$ModifierLiving.field_77495_a F").returns(float.class);
    /** EnchantmentHelper.getEnchantmentModifierDamage, the total: the hooks add to it. Values: the total, the armour stacks, the damage source. */
    public static final Site PROTECTION = CoremodSites.site("protection against a damage source", new Class<?>[] {int.class, Iterable.class, DAMAGE},
            HELPER + "func_77508_a(Ljava/lang/Iterable;Lnet/minecraft/util/DamageSource;)I#after:getfield net/minecraft/enchantment/EnchantmentHelper$ModifierDamage"
                    + ".field_77497_a I").returns(int.class);
    /** Enchantment.getEntityEquipment, with the list built: the hook adds stacks to it. Values: the enchantment, the entity, the list. */
    public static final Site ENCHANTED_EQUIPMENT = CoremodSites.site("equipment an enchantment acts from", new Class<?>[] {ENCHANTMENT, LIVING, List.class},
            MC + "enchantment/Enchantment.func_185260_a(Lnet/minecraft/entity/EntityLivingBase;)Ljava/util/List;#after:aload 2").returns(void.class);
    /** Enchantment.getTranslatedName: the hook answers the whole name. Values: the enchantment, the level. */
    public static final Site ENCHANTMENT_NAME = CoremodSites.site("enchantment name", new Class<?>[] {ENCHANTMENT, int.class},
            MC + "enchantment/Enchantment.func_77316_c(I)Ljava/lang/String;#replace:func_77325_b()I").returns(String.class);

    private static net.minecraft.core.Registry<net.minecraft.world.item.enchantment.Enchantment> enchantments() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
    }

    /** The game enchantment of a legacy one (by registry name): from {@code known} first, then the server's registry. */
    private static Holder<net.minecraft.world.item.enchantment.Enchantment> modernEnchantment(legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment legacy,
            java.util.Map<String, Holder<net.minecraft.world.item.enchantment.Enchantment>> known) {
        if (legacy == null || legacy.getRegistryName() == null) return null;
        String name = legacy.getRegistryName().toString();
        var holder = known == null ? null : known.get(name);
        if (holder != null) return holder;
        var registry = enchantments();
        var id = net.minecraft.resources.ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(name));
        if (registry == null || id == null) return null;
        return registry.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id)).orElse(null);
    }

    /**
     * {@link #TABLE_CANDIDATES} for EnchantmentHelper.getAvailableEnchantmentResults: the hook's list (game enchantments of its entries), or null for the game's
     * own. Treasure is allowed when the candidates offered include a treasure enchantment.
     */
    public static List<net.minecraft.world.item.enchantment.EnchantmentInstance> tableCandidates(int level, net.minecraft.world.item.ItemStack stack,
            List<Holder<net.minecraft.world.item.enchantment.Enchantment>> possible) {
        if (!TABLE_CANDIDATES.listed() || !TABLE_CANDIDATES.active()) return null;
        boolean treasure = false;
        java.util.Map<String, Holder<net.minecraft.world.item.enchantment.Enchantment>> known = new java.util.HashMap<>();
        for (var h : possible) {
            if (h.is(net.minecraft.tags.EnchantmentTags.TREASURE)) treasure = true;
            h.unwrapKey().ifPresent(k -> known.put(k.location().toString(), h));
        }
        Object[] a = TABLE_CANDIDATES.answer(level, Stacks1122.view(stack), treasure);
        if (a == null || !(a[0] instanceof List<?> list)) return null;
        List<net.minecraft.world.item.enchantment.EnchantmentInstance> out = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData data)) continue;
            var holder = modernEnchantment(data.enchantment, known);
            if (holder != null && data.enchantmentLevel > 0) out.add(new net.minecraft.world.item.enchantment.EnchantmentInstance(holder, data.enchantmentLevel));
        }
        return out;
    }

    /**
     * {@link #REMOVE_INCOMPATIBLE} for EnchantmentHelper.filterCompatibleEnchantments: true when a hook filtered the list (the entries whose legacy twin it
     * removed are removed). The game filters when an entry has no legacy enchantment.
     */
    public static boolean removeIncompatible(List<net.minecraft.world.item.enchantment.EnchantmentInstance> list,
            net.minecraft.world.item.enchantment.EnchantmentInstance chosen) {
        if (!REMOVE_INCOMPATIBLE.listed() || !REMOVE_INCOMPATIBLE.active()) return false;
        var chosenLegacy = legacyEnchantment(chosen.enchantment);
        if (chosenLegacy == null) return false;
        List<legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData> legacy = new ArrayList<>(list.size());
        for (var e : list) {
            var l = legacyEnchantment(e.enchantment);
            if (l == null) return false;
            legacy.add(new legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData(l, e.level));
        }
        List<legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData> kept = new ArrayList<>(legacy);
        if (!REMOVE_INCOMPATIBLE.stands(kept, new legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData(chosenLegacy, chosen.level))) return false;
        java.util.Set<Object> left = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        left.addAll(kept);
        List<net.minecraft.world.item.enchantment.EnchantmentInstance> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) if (left.contains(legacy.get(i))) out.add(list.get(i));
        list.clear();
        list.addAll(out);
        return true;
    }

    /** {@link #CREATURE_DAMAGE} for EnchantmentHelper.modifyDamage: the hooks' extra damage of the weapon against the target's kind. */
    public static float creatureDamage(net.minecraft.world.item.ItemStack tool, net.minecraft.world.entity.Entity target,
            net.minecraft.world.damagesource.DamageSource source, float damage) {
        // 1.12 asked for the bonus only when a player or mob struck with the held weapon (not for projectiles)
        if (!CREATURE_DAMAGE.listed() || source == null || !source.isDirect() || target == null || !CREATURE_DAMAGE.active()) return damage;
        var kind = EntityBridge1122.wrap(target) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living ? living.getCreatureAttribute()
                : legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.UNDEFINED;
        return CREATURE_DAMAGE.modify(0, damage, Stacks1122.view(tool), kind) instanceof Number n ? n.floatValue() : damage;
    }

    /** {@link #PROTECTION} for EnchantmentHelper.getDamageProtection: the hooks' extra protection of the entity's armour. */
    public static float protection(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource source, float value) {
        if (!PROTECTION.listed() || !PROTECTION.active()) return value;
        List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> armour = new ArrayList<>();
        for (var s : entity.getArmorSlots()) armour.add(Stacks1122.view(s));
        int base = Math.round(value);
        Object r = PROTECTION.modify(0, base, armour, legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source));
        return r instanceof Number n ? value + (n.intValue() - base) : value;
    }

    /** {@link #ENCHANTMENT_NAME} for Enchantment.getFullname: the hook's name as text, or null for the game's. */
    public static net.minecraft.network.chat.Component enchantmentName(Holder<net.minecraft.world.item.enchantment.Enchantment> holder, int level) {
        if (!ENCHANTMENT_NAME.listed() || !ENCHANTMENT_NAME.active()) return null;
        var legacy = legacyEnchantment(holder);
        if (legacy == null) return null;
        Object[] a = ENCHANTMENT_NAME.answer(legacy, level);
        return a != null && a[0] instanceof String s ? org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710.tooltipName(s) : null;
    }

    /** The shim's EnchantmentHelper.getEnchantmentDatas: the hook's list, or null. */
    @SuppressWarnings("unchecked")
    public static List<legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData> legacyTableCandidates(int level,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, boolean treasure) {
        if (!TABLE_CANDIDATES.listed() || !TABLE_CANDIDATES.active()) return null;
        Object[] a = TABLE_CANDIDATES.answer(level, stack, treasure);
        return a != null && a[0] instanceof List<?> list ? (List<legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData>) list : null;
    }

    /** The shim's EnchantmentHelper.removeIncompatible: true when a hook filtered the list. */
    public static boolean legacyRemoveIncompatible(List<?> list, legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData chosen) {
        return REMOVE_INCOMPATIBLE.listed() && REMOVE_INCOMPATIBLE.active() && REMOVE_INCOMPATIBLE.stands(list, chosen);
    }

    /** The shim's EnchantmentHelper.getEnchantments: the list the hooks answer for the stack's enchantment list. */
    public static legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList legacyEnchantmentList(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList list,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!ENCHANTMENT_LIST.listed() || !ENCHANTMENT_LIST.active()) return list;
        return ENCHANTMENT_LIST.modify(0, list, stack) instanceof legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList l ? l : list;
    }

    /** The shim's EnchantmentHelper.getModifierForCreature: the total with the hooks' extra damage. */
    public static float legacyCreatureDamage(float total, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute kind) {
        if (!CREATURE_DAMAGE.listed() || !CREATURE_DAMAGE.active()) return total;
        return CREATURE_DAMAGE.modify(0, total, stack, kind) instanceof Number n ? n.floatValue() : total;
    }

    /** The shim's EnchantmentHelper.getEnchantmentModifierDamage: the total with the hooks' extra protection. */
    public static int legacyProtection(int total, Iterable<?> stacks, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        if (!PROTECTION.listed() || !PROTECTION.active()) return total;
        return PROTECTION.modify(0, total, stacks, source) instanceof Number n ? n.intValue() : total;
    }

    /** The shim's Enchantment.getEntityEquipment: the hooks add stacks to the list. */
    public static void legacyEnchantedEquipment(Object enchantment, Object entity, List<?> list) {
        if (ENCHANTED_EQUIPMENT.listed() && entity != null && ENCHANTED_EQUIPMENT.active()) ENCHANTED_EQUIPMENT.fire(enchantment, entity, list);
    }

    /** The shim's Enchantment.getTranslatedName: the hook's name, or null. */
    public static String legacyEnchantmentName(Object enchantment, int level) {
        if (!ENCHANTMENT_NAME.listed() || !ENCHANTMENT_NAME.active()) return null;
        Object[] a = ENCHANTMENT_NAME.answer(enchantment, level);
        return a != null && a[0] instanceof String name ? name : null;
    }

    // ---- food (FoodStats.addStats; 1.21 Player.eat and FoodData.eat)

    /** FoodStats.addStats(ItemFood, ItemStack), in place of {@code getHealAmount}: the hook answers the food's values. Values: food stats, food, stack, player. */
    public static final Site FOOD_VALUES = CoremodSites.site("values of a food eaten", new Class<?>[] {FOOD_STATS, ITEM_FOOD, ITEM_STACK, PLAYER},
            FOOD + "func_151686_a(Lnet/minecraft/item/ItemFood;Lnet/minecraft/item/ItemStack;)V#replace:func_150905_g(Lnet/minecraft/item/ItemStack;)I");
    /**
     * The same method, in place of {@code getSaturationModifier} and the addition: the hook hears what was added. Values: food stats, food, stack, the values
     * {@link #FOOD_VALUES} answered, hunger added, saturation added, player.
     */
    public static final Site FOOD_EATEN = CoremodSites.site("food eaten", new Class<?>[] {FOOD_STATS, ITEM_FOOD, ITEM_STACK, Object.class, int.class, float.class, PLAYER},
            FOOD + "func_151686_a(Lnet/minecraft/item/ItemFood;Lnet/minecraft/item/ItemStack;)V#replace:func_150906_h(Lnet/minecraft/item/ItemStack;)F").returns(void.class);
    /** FoodStats.addStats(int, float), first thing: true leaves the addition out. Values: player, the values (the hooks' own value object). */
    public static final Site FOOD_ADDITION = CoremodSites.site("food points added", new Class<?>[] {PLAYER, Object.class},
            FOOD + "func_75122_a(IF)V#after:iload 1").returns(boolean.class);

    private static final boolean FOOD_LISTED = FOOD_VALUES.listed() || FOOD_EATEN.listed() || FOOD_ADDITION.listed();

    public static boolean foodListed() {
        return FOOD_LISTED;
    }

    /** The player and the value object of the food being eaten on this thread (the addition hook gets that object, as 1.12 built it from the same numbers). */
    private static final ThreadLocal<Object[]> EATING = new ThreadLocal<>();
    /** The class of the value objects the food hooks answer (learned from an answer) and its (int, float) constructor, for additions without a food. */
    private static volatile java.lang.reflect.Constructor<?> valueConstructor;
    private static final java.util.Map<Class<?>, java.lang.reflect.Field[]> VALUE_FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The (int, float) pair a value object carries: its first public int field (food points) and first public float field (saturation modifier), or null. */
    private static float[] pair(Object values) {
        java.lang.reflect.Field[] f = VALUE_FIELDS.computeIfAbsent(values.getClass(), c -> {
            java.lang.reflect.Field hunger = null, saturation = null;
            for (var field : Declared.publicFields(c)) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                if (hunger == null && field.getType() == int.class) hunger = field;
                else if (saturation == null && field.getType() == float.class) saturation = field;
            }
            return hunger == null || saturation == null ? new java.lang.reflect.Field[0] : new java.lang.reflect.Field[] {hunger, saturation};
        });
        if (f.length != 2) return null;
        try {
            return new float[] {f[0].getInt(values), f[1].getFloat(values)};
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static void learn(Object values) {
        if (valueConstructor != null || values == null) return;
        try {
            valueConstructor = Declared.publicConstructor(values.getClass(), int.class, float.class);
        } catch (ReflectiveOperationException | RuntimeException | NoClassDefFoundError e) {
            // no such constructor: additions without a food stay without values
        }
    }

    private static Object makeValues(int hunger, float modifier) {
        var c = valueConstructor;
        if (c == null) return null;
        try {
            return c.newInstance(hunger, modifier);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The legacy player whose food data this is (players on the server), or null. */
    private static Object ownerOf(net.minecraft.world.food.FoodData data) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        for (var p : server.getPlayerList().getPlayers()) if (p.getFoodData() == data) return EntityBridge1122.wrap(p);
        return null;
    }

    /** Player.eat, in place of {@code foodData.eat(food)}: runs the food hooks around the addition ({@code original} is the game's addition). */
    public static void playerAte(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack, net.minecraft.world.food.FoodData data,
            net.minecraft.world.food.FoodProperties food, Runnable original) {
        if (!(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer legacyPlayer)) {
            original.run();
            return;
        }
        var legacyStack = Stacks1122.view(stack);
        var item = legacyStack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemFood f ? f : null;
        int hunger = food.nutrition();
        float modifier = food.nutrition() > 0 ? food.saturation() / (2.0F * food.nutrition()) : 0.0F;
        eat(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.foodStats1122(data), data, item, legacyStack, legacyPlayer, hunger, modifier, original, data::eat);
    }

    /** FoodStats.addStats(ItemFood, ItemStack) of the shim: true when the hooks ran the eating (else the shim adds the food's values itself). */
    public static boolean foodStatsAdded(legacyconnector.v1_12_2.net.minecraft.util.FoodStats stats, legacyconnector.v1_12_2.net.minecraft.item.ItemFood food,
            legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!FOOD_LISTED || food == null) return false;
        var data = stats.mcc$modern();
        if (!(ownerOf(data) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return false;
        int hunger = food.getHealAmount(stack);
        float modifier = food.getSaturationModifier(stack);
        eat(stats, data, food, stack, player, hunger, modifier, () -> stats.addStats(hunger, modifier), stats::addStats);
        return true;
    }

    private static void eat(legacyconnector.v1_12_2.net.minecraft.util.FoodStats stats, net.minecraft.world.food.FoodData data,
            legacyconnector.v1_12_2.net.minecraft.item.ItemFood food, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, int hunger, float modifier, Runnable original,
            java.util.function.BiConsumer<Integer, Float> add) {
        Object values = food != null && FOOD_VALUES.active() ? FOOD_VALUES.replace(null, stats, food, stack, player) : null;
        boolean changed = false;
        if (values instanceof Number n) {
            // a hook in place of getHealAmount answering the points themselves
            hunger = n.intValue();
            values = null;
            changed = true;
        } else if (values != null) {
            learn(values);
            float[] p = pair(values);
            if (p != null) {
                hunger = (int) p[0];
                modifier = p[1];
                changed = true;
            }
        }
        int foodBefore = data.getFoodLevel();
        float saturationBefore = data.getSaturationLevel();
        Object[] previous = EATING.get();
        EATING.set(new Object[] {player, values});
        try {
            if (changed) add.accept(hunger, modifier);
            else original.run();
        } finally {
            if (previous == null) EATING.remove();
            else EATING.set(previous);
        }
        if (values != null && food != null && FOOD_EATEN.active()) {
            FOOD_EATEN.fire(stats, food, stack, values, data.getFoodLevel() - foodBefore, data.getSaturationLevel() - saturationBefore, player);
        }
    }

    /** {@link #FOOD_ADDITION} for FoodData.eat: true when a hook cancelled the addition. */
    public static boolean foodAdditionCancelled(net.minecraft.world.food.FoodData data, int hunger, float modifier) {
        if (!FOOD_ADDITION.listed() || !FOOD_ADDITION.active()) return false;
        Object[] eating = EATING.get();
        Object player = eating != null ? eating[0] : ownerOf(data);
        if (player == null) return false;
        Object values = eating != null && eating[1] != null ? eating[1] : makeValues(hunger, modifier);
        if (values == null) return false;
        return FOOD_ADDITION.cancels(player, values);
    }

    // ---- profiler (Profiler.startSection / endSection / endStartSection; 1.21 ActiveProfiler and InactiveProfiler)

    public static final Site PROFILER_START = CoremodSites.site("profiler section started", new Class<?>[] {String.class},
            PROFILER + "func_76320_a(Ljava/lang/String;)V#head").returns(void.class);
    public static final Site PROFILER_END = CoremodSites.site("profiler section ended", new Class<?>[0], PROFILER + "func_76319_b()V#head").returns(void.class);
    public static final Site PROFILER_END_START = CoremodSites.site("profiler section switched", new Class<?>[] {String.class},
            PROFILER + "func_76318_c(Ljava/lang/String;)V#head").returns(void.class);

    /** Profiler.endStartSection, at its end. Values: the profiler, the section. The shim's own profilers run such a hook themselves. */
    public static final Site PROFILER_SWITCHED = CoremodSites.site("profiler section switched (end)", new Class<?>[] {
            legacyconnector.v1_12_2.net.minecraft.profiler.Profiler.class, String.class}, PROFILER + "func_76318_c(Ljava/lang/String;)V#tail").returns(void.class).besideShim();

    private static final boolean PROFILER_LISTED = PROFILER_START.listed() || PROFILER_END.listed() || PROFILER_END_START.listed() || PROFILER_SWITCHED.listed();

    public static boolean profilerListed() {
        return PROFILER_LISTED;
    }

    /** 1.12 profiled the server and client threads only; the game's profiler is also reached from worker threads, which do not count. */
    private static final ThreadLocal<Boolean> PROFILED_THREAD = ThreadLocal.withInitial(() -> {
        String name = Thread.currentThread().getName();
        return "Server thread".equals(name) || "Render thread".equals(name);
    });

    public static void profilerStart(String name) {
        if (PROFILER_START.listed() && PROFILED_THREAD.get() && PROFILER_START.active()) PROFILER_START.fire(name);
    }

    public static void profilerEnd() {
        if (PROFILER_END.listed() && PROFILED_THREAD.get() && PROFILER_END.active()) PROFILER_END.fire();
    }

    public static void profilerEndStart(String name) {
        if (PROFILER_END_START.listed() && PROFILED_THREAD.get() && PROFILER_END_START.active()) PROFILER_END_START.fire(name);
    }

    public static void profilerSwitched(String name) {
        if (!PROFILER_SWITCHED.listed() || !PROFILED_THREAD.get() || !PROFILER_SWITCHED.active()) return;
        // 1.12.2 had one profiler for the client and one for the server
        PROFILER_SWITCHED.fire("Render thread".equals(Thread.currentThread().getName()) ? ClientProfiler.get()
                : legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance().profiler, name);
    }

    /** Names a client class: initialised on the render thread only. */
    private static final class ClientProfiler {
        static legacyconnector.v1_12_2.net.minecraft.profiler.Profiler get() {
            return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().profiler;
        }
    }

    /** For the profiler methods that take a name supplier: whether a name is needed at all. */
    public static boolean profilerWantsName(boolean switching) {
        return PROFILED_THREAD.get() && (switching ? PROFILER_END_START.listed() || PROFILER_SWITCHED.listed() || PROFILER_START.listed() : PROFILER_START.listed());
    }

    /** The shim's own profilers (legacy code's): the hooks run whatever the thread. */
    public static void legacyProfiler(Site site, String name) {
        if (!site.listed() || !site.active()) return;
        if (name == null) site.fire();
        else site.fire(name);
    }

    // ---- chests and container minecarts: sizes and stack limits

    /** TileEntityChest: the number of slots (the constructors' list and getSizeInventory). */
    public static final Site CHEST_SIZE = CoremodSites.site("chest size", new Class<?>[0], CHEST + "<init>()V#const:27",
            CHEST + "<init>(Lnet/minecraft/block/BlockChest$Type;)V#const:27", CHEST + "func_70302_i_()I#const:27",
            CoremodSites.SWAPPED + CHEST + "func_70302_i_()I#const:27").returns(int.class).plain();
    /** TileEntityChest.getInventoryStackLimit. */
    public static final Site CHEST_STACK_LIMIT = CoremodSites.site("chest stack limit", new Class<?>[0],
            CoremodSites.withSwapped(CHEST + "func_70297_j_()I#const:64")).returns(int.class).plain();
    /** EntityMinecartContainer.getInventoryStackLimit. */
    public static final Site CART_STACK_LIMIT = CoremodSites.site("container minecart stack limit", new Class<?>[0],
            CoremodSites.withSwapped(CART + "func_70297_j_()I#const:64"))
            .returns(int.class).plain();
    /** EntityMinecartContainer's constructors: the size of the slot list (36 in 1.12, of which a cart uses getSizeInventory). */
    public static final Site CART_SLOTS = CoremodSites.site("container minecart slot list", new Class<?>[0], CART + "<init>(Lnet/minecraft/world/World;)V#const:36",
            CART + "<init>(Lnet/minecraft/world/World;DDD)V#const:36").returns(int.class).plain();

    /** The answer of a size or limit site, or {@code value} (at least 1). */
    public static int size(Site site, int value) {
        if (!site.listed() || !site.active()) return value;
        return site.replace(null) instanceof Number n && n.intValue() > 0 ? n.intValue() : value;
    }

    /** Container.getMaxStackSize of the game's chests and container minecarts (1.21's default limit is 99, 1.12's constant 64). */
    public static int containerStackLimit(Object container) {
        return containerStackLimit(container, 99);
    }

    /** As above; {@code inherited} is what the container answers without a hook (Container's default, which other mods may have changed). */
    public static int containerStackLimit(Object container, int inherited) {
        if (container instanceof net.minecraft.world.level.block.entity.ChestBlockEntity) return size(CHEST_STACK_LIMIT, inherited);
        if (container instanceof net.minecraft.world.entity.vehicle.AbstractMinecartContainer) return size(CART_STACK_LIMIT, inherited);
        return inherited;
    }

    // ---- entities and players

    /** Entity.setSize, first thing. Values: the entity, width, height. */
    public static final Site ENTITY_SIZE = CoremodSites.site("entity size set", new Class<?>[] {ENTITY, float.class, float.class},
            MC + "entity/Entity.func_70105_a(FF)V#after:fload 1").returns(void.class);

    /** {@link #ENTITY_SIZE} for a legacy view (the shim) or a game entity whose dimensions were refreshed. */
    public static void entitySize(Object legacy, float width, float height) {
        if (legacy != null && ENTITY_SIZE.listed() && ENTITY_SIZE.active()) ENTITY_SIZE.fire(legacy, width, height);
    }

    private static final ThreadLocal<Boolean> IN_SIZE = new ThreadLocal<>();

    /** {@link #ENTITY_SIZE} after a game entity's dimensions were refreshed: its own size for its pose (without a living entity's scale, as 1.12 set it). */
    public static void entitySize(net.minecraft.world.entity.Entity entity) {
        if (!ENTITY_SIZE.listed() || IN_SIZE.get() != null || !ENTITY_SIZE.active()) return;
        var legacy = EntityBridge1122.wrap(entity);
        if (legacy == null || legacy.mcc$hosted()) return; // a legacy mod's entity sets its size through Entity.setSize itself (the shim's site)
        IN_SIZE.set(Boolean.TRUE);
        try {
            var d = entity.getDimensions(entity.getPose());
            if (entity instanceof net.minecraft.world.entity.LivingEntity living && living.getScale() > 0.0F && living.getScale() != 1.0F) d = d.scale(1.0F / living.getScale());
            entitySize(legacy, d.width(), d.height());
        } finally {
            IN_SIZE.remove();
        }
    }

    /** Entity.writeToNBT, first thing: the hook writes its own tags. Values: the entity, the compound. */
    public static final Site ENTITY_WRITE = CoremodSites.site("entity saved", new Class<?>[] {ENTITY, NBT_COMPOUND},
            MC + "entity/Entity.func_189511_e(Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/nbt/NBTTagCompound;#after:aload 1").returns(void.class);
    /** Entity.readFromNBT, right after the position was set: the hook reads its own tags. Values: the entity, the compound. */
    public static final Site ENTITY_READ = CoremodSites.site("entity loaded", new Class<?>[] {ENTITY, NBT_COMPOUND},
            MC + "entity/Entity.func_70020_e(Lnet/minecraft/nbt/NBTTagCompound;)V#after:invokevirtual net/minecraft/entity/Entity.func_70107_b(DDD)V")
            .returns(void.class);

    /** {@link #ENTITY_WRITE} / {@link #ENTITY_READ} for the shim's entities. */
    public static void entityNbt(Site site, Object entity, Object compound) {
        if (site.listed() && entity != null && compound != null && site.active()) site.fire(entity, compound);
    }

    /** EntityPlayer.isWearing, first thing: a hook may answer (null: the game decides). Values: the answer so far (no hook takes it), player, model part. */
    public static final Site MODEL_PART_SHOWN = CoremodSites.site("player model part shown", new Class<?>[] {Boolean.class, PLAYER, MODEL_PART},
            MC + "entity/player/EntityPlayer.func_175148_a(Lnet/minecraft/entity/player/EnumPlayerModelParts;)Z#after:aload 0").returns(Boolean.class);

    /** {@link #MODEL_PART_SHOWN}: the hooks' answer, or null. */
    public static Boolean modelPartShown(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.player.PlayerModelPart part) {
        if (!MODEL_PART_SHOWN.listed() || part == null || !MODEL_PART_SHOWN.active()) return null;
        legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts legacyPart = null;
        for (var p : legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts.values()) if (p.mcc$modern() == part) legacyPart = p;
        Object legacy = EntityBridge1122.wrap(player);
        if (legacyPart == null || legacy == null) return null;
        // every hook may decline (null): the first one with an answer counts
        return MODEL_PART_SHOWN.modify(0, null, legacy, legacyPart) instanceof Boolean b ? b : null;
    }

    /** EntityPlayer.attackTargetEntityWithCurrentItem, the sweep check: true makes the attack sweep. Values: player, the held stack. */
    public static final Site SWEEPS = CoremodSites.site("attack sweeps", new Class<?>[] {PLAYER, ITEM_STACK},
            MC + "entity/player/EntityPlayer.func_71059_n(Lnet/minecraft/entity/Entity;)V#after:astore 12",
            // Forge's class: the held stack is local 13 and the edit starts after its load (the same sword check)
            MC + "entity/player/EntityPlayer.func_71059_n(Lnet/minecraft/entity/Entity;)V#after:aload 13").returns(boolean.class);

    public static boolean sweeps(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack) {
        if (!SWEEPS.listed() || !SWEEPS.active()) return false;
        Object legacy = EntityBridge1122.wrap(player);
        Object[] a = legacy == null ? null : SWEEPS.answer(legacy, Stacks1122.view(stack));
        return a != null && Boolean.TRUE.equals(a[0]);
    }

    // ---- flight and turning

    private static final String PLAYER_CLASS = MC + "entity/player/EntityPlayer.";

    /**
     * EntityPlayer.updateSize and getEyeHeight, the elytra test: the hooks answer whether the player flies (lying flat, low box and eyes). 1.21 takes both
     * from the pose, which Player.updatePlayerPose chooses with the same test. Values: player, whether vanilla says fall flying.
     */
    public static final Site FLIGHT_CHECK = CoremodSites.site("player flying pose", new Class<?>[] {PLAYER, boolean.class},
            PLAYER_CLASS + "func_184808_cD()V#after:invokevirtual net/minecraft/entity/player/EntityPlayer.func_184613_cA()Z",
            PLAYER_CLASS + "func_70047_e()F#after:invokevirtual net/minecraft/entity/player/EntityPlayer.func_184613_cA()Z").returns(boolean.class);

    /** {@link #FLIGHT_CHECK}: the hooks' answer, or vanilla's. */
    public static boolean flying(net.minecraft.world.entity.player.Player player, boolean fallFlying) {
        if (!FLIGHT_CHECK.active()) return fallFlying;
        Object legacy = EntityBridge1122.wrap(player);
        return legacy != null && FLIGHT_CHECK.modify(1, legacy, fallFlying) instanceof Boolean b ? b : fallFlying;
    }

    /**
     * EntityPlayer.addMovementStat, the branch of a player in the air (not elytra flying, not in water or on a ladder), before the distance test: the
     * hooks see the move. 1.21: ServerPlayer.checkMovementStatistics, the same branch (its 25 cm test). Values: player, the move.
     */
    public static final Site FLOWN = CoremodSites.site("distance flown", new Class<?>[] {PLAYER, double.class, double.class, double.class},
            PLAYER_CLASS + "func_71000_j(DDD)V#after:istore 7").plain();

    /** {@link #FLOWN}. */
    public static void flown(net.minecraft.world.entity.player.Player player, double dx, double dy, double dz) {
        if (!FLOWN.active()) return;
        Object legacy = EntityBridge1122.wrap(player);
        if (legacy != null) FLOWN.fire(legacy, dx, dy, dz);
    }

    /** Entity.turn (the mouse turning the view), last thing: the hooks see the turn. Values: the entity, the yaw change. */
    public static final Site TURN = CoremodSites.site("entity turned by the mouse", new Class<?>[] {ENTITY, float.class}, MC + "entity/Entity.func_70082_c(FF)V#tail");

    /** {@link #TURN}. */
    public static void turned(net.minecraft.world.entity.Entity entity, double yaw) {
        if (!TURN.active()) return;
        Object legacy = EntityBridge1122.wrap(entity);
        if (legacy != null) TURN.fire(legacy, (float) yaw);
    }

    /**
     * EntityLivingBase.updateDistance, the body turning toward the head (wrapDegrees and the 75 degree limit): a hook turns the body itself. 1.21:
     * LivingEntity.tickHeadTurn, whose return keeps 1.12's rule (the walk animation runs backwards while the head faces back). Values: the entity, the
     * yaw the body turns toward.
     */
    public static final Site BODY_TURN = CoremodSites.site("body turned toward the head", new Class<?>[] {LIVING, float.class},
            MC + "entity/EntityLivingBase.func_110146_f(FF)F#replace:func_76142_g(F)F").returns(void.class);

    /** {@link #BODY_TURN}: the walk animation step after a hook turned the body, or null when none did (vanilla's turn runs). */
    public static Float bodyTurned(net.minecraft.world.entity.LivingEntity entity, float yaw, float animStep) {
        if (!BODY_TURN.active()) return null;
        Object legacy = EntityBridge1122.wrap(entity);
        if (legacy == null) return null;
        float head = net.minecraft.util.Mth.wrapDegrees(entity.getYRot()
                - (entity.yBodyRot + net.minecraft.util.Mth.wrapDegrees(yaw - entity.yBodyRot) * 0.3F));
        if (!BODY_TURN.stands(legacy, yaw)) return null;
        return head < -90.0F || head >= 90.0F ? -animStep : animStep;
    }

    // ---- world

    /** World.updateEntities, in place of a tile entity's update: a hook that ticks it (or not) itself. Value: the tile entity. */
    public static final Site TILE_TICK = CoremodSites.site("tile entity tick", new Class<?>[] {TICKABLE},
            MC + "world/World.func_72939_s()V#replace:func_73660_a()V").returns(void.class);

    /** {@link #TILE_TICK}: true when a hook stood in for the tick of this legacy tile entity (the host then leaves its own update call out). */
    public static boolean tileTicked(legacyconnector.v1_12_2.net.minecraft.util.ITickable tile) {
        return TILE_TICK.listed() && TILE_TICK.active() && TILE_TICK.stands(tile);
    }

    /** BlockBed.onBlockActivated, in place of the explosion of a bed used where it cannot be slept in. Values: world, the bed's position. */
    public static final Site BED_EXPLOSION = CoremodSites.site("bed explosion", new Class<?>[] {WORLD_SERVER, BLOCK_POS},
            MC + "block/BlockBed.func_180639_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;"
                    + "Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;Lnet/minecraft/util/EnumFacing;FFF)Z#replace:func_177958_n()I").returns(void.class);

    /** {@link #BED_EXPLOSION} for a game bed: true when a hook stood in for the explosion. */
    public static boolean bedExploded(Level level, net.minecraft.world.phys.Vec3 center) {
        if (!BED_EXPLOSION.listed() || !(level instanceof net.minecraft.server.level.ServerLevel) || !BED_EXPLOSION.active()) return false;
        return BED_EXPLOSION.stands(WorldBridge1122.wrap(level), pos(BlockPos.containing(center)));
    }

    /** The legacy bed (the shim): true when a hook stood in for the explosion. */
    public static boolean bedExploded(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        return BED_EXPLOSION.listed() && BED_EXPLOSION.active() && BED_EXPLOSION.stands(world, pos);
    }

    // ---- village pieces (the shim's legacy pieces)

    /**
     * StructureVillagePieces.Church.addComponentParts, when the church is built (the shim's church, and 1.21's village temples through a church view, see
     * {@link #templeBuilt}). Values: world, random, box, the church.
     */
    public static final Site CHURCH_BUILT = CoremodSites.site("village church built", new Class<?>[] {WORLD, java.util.Random.class, BOX, CHURCH},
            VILLAGE + "Church.func_74875_a(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/world/gen/structure/StructureBoundingBox;)Z#after:ifge",
            VILLAGE + "Church.func_74875_a(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/world/gen/structure/StructureBoundingBox;)Z#after:invokevirtual "
                    + "net/minecraft/world/gen/structure/StructureVillagePieces$Church.func_74893_a(Lnet/minecraft/world/World;"
                    + "Lnet/minecraft/world/gen/structure/StructureBoundingBox;IIII)V").returns(void.class);
    /**
     * StructureVillagePieces.Village.biomeDoor, last thing: the hook answers the door (the shim's pieces, and the doors of 1.21's village templates through a
     * start piece holding the biome at the door, see {@link #villageDoors}). Value: the village's start piece.
     */
    public static final Site VILLAGE_DOOR = CoremodSites.site("village door", new Class<?>[] {VILLAGE_START},
            VILLAGE + "Village.func_189925_i()Lnet/minecraft/block/BlockDoor;#tail").returns(DOOR);

    /** {@link #CHURCH_BUILT}. */
    public static void churchBuilt(Object world, java.util.Random random, Object box, Object church) {
        if (CHURCH_BUILT.listed() && CHURCH_BUILT.active()) CHURCH_BUILT.fire(world, random, box, church);
    }

    /** {@link #VILLAGE_DOOR}: the hook's door, or {@code door}. */
    public static legacyconnector.v1_12_2.net.minecraft.block.BlockDoor villageDoor(Object start, legacyconnector.v1_12_2.net.minecraft.block.BlockDoor door) {
        if (!VILLAGE_DOOR.listed() || start == null || !VILLAGE_DOOR.active()) return door;
        Object[] a = VILLAGE_DOOR.answer(start);
        return a != null && a[0] instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockDoor d ? d : door;
    }

    // ---- the same village hooks at 1.21's jigsaw villages (SinglePoolElementGame1122Mixin)

    /** Village temples: the 1.21 counterpart of 1.12's church ({@code village/<type>/houses/<type>_temple_N}, zombie villages too). */
    private static final java.util.regex.Pattern TEMPLE = java.util.regex.Pattern.compile("village/[^/]+/(?:zombie/)?houses/[^/]+_temple_\\d+");

    /** Whether a template is a village temple. */
    public static boolean isVillageTemple(net.minecraft.resources.ResourceLocation id) {
        return id != null && TEMPLE.matcher(id.getPath()).matches();
    }

    /**
     * {@link #CHURCH_BUILT} for a village temple placed in a chunk. 1.12's church is a fixed 5x12x9 room and its hooks place things at church coordinates
     * (the altar end is around x 2, z 7, one block above the floor at y 1). The 1.21 temple templates differ in size and layout, so the church given to the
     * hooks is a view placed for the temple: facing north (no mirror or rotation), its box set so that church (2, 2, 7) is the floor spot beside the temple's
     * cleric work site (its brewing stand, else a lectern; else the temple's middle on its floor). The hooks get the chunk's box as the box being built (they
     * check their spot against it) and a random seeded from the world seed and that spot. Fired from the chunk that holds the spot, so once per temple.
     */
    public static void templeBuilt(net.minecraft.world.level.WorldGenLevel level, net.minecraft.world.level.levelgen.structure.BoundingBox piece,
            net.minecraft.world.level.levelgen.structure.BoundingBox chunk) {
        if (!CHURCH_BUILT.listed() || level == null || piece == null || chunk == null || !CHURCH_BUILT.active()) return;
        try {
            int minX = Math.max(piece.minX(), chunk.minX()), maxX = Math.min(piece.maxX(), chunk.maxX());
            int minY = Math.max(piece.minY(), chunk.minY()), maxY = Math.min(piece.maxY(), chunk.maxY());
            int minZ = Math.max(piece.minZ(), chunk.minZ()), maxZ = Math.min(piece.maxZ(), chunk.maxZ());
            if (minX > maxX || minY > maxY || minZ > maxZ) return;
            BlockPos workSite = null, lectern = null;
            for (BlockPos p : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
                var state = level.getBlockState(p);
                if (state.is(net.minecraft.world.level.block.Blocks.BREWING_STAND)) {
                    workSite = p.immutable();
                    break;
                }
                if (lectern == null && state.is(net.minecraft.world.level.block.Blocks.LECTERN)) lectern = p.immutable();
            }
            if (workSite == null) workSite = lectern;
            BlockPos spot;
            if (workSite != null) {
                spot = besideOnFloor(level, workSite, chunk);
            } else {
                // no work site in this chunk's part: the temple's middle, from the chunk that holds it
                BlockPos middle = new BlockPos((piece.minX() + piece.maxX()) / 2, piece.minY(), (piece.minZ() + piece.maxZ()) / 2);
                if (!chunk.isInside(middle.getX(), chunk.minY(), middle.getZ())) return;
                spot = null;
                for (int y = piece.minY() + 1; y <= piece.maxY() && spot == null; y++) {
                    BlockPos p = new BlockPos(middle.getX(), y, middle.getZ());
                    if (level.getBlockState(p).isAir() && floor(level, p.below())) spot = p;
                }
            }
            if (spot == null || !chunk.isInside(spot)) return;
            var viewBox = new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox(spot.getX() - 2, spot.getY() - 2, spot.getZ() - 1,
                    spot.getX() + 2, spot.getY() + 9, spot.getZ() + 7);
            java.util.Random random = new java.util.Random(level.getSeed() ^ spot.asLong());
            var church = new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Church(null, 0, random, viewBox,
                    legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.NORTH);
            var built = new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox(chunk.minX(), chunk.minY(), chunk.minZ(), chunk.maxX(),
                    chunk.maxY(), chunk.maxZ());
            CHURCH_BUILT.fire(WorldBridge1122.wrap(level), random, built, church);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Village temple hook failed: {}", e.toString());
        }
    }

    private static boolean floor(net.minecraft.world.level.LevelReader level, BlockPos below) {
        var state = level.getBlockState(below);
        return !state.isAir() && state.isFaceSturdy(level, below, Direction.UP);
    }

    /** An empty floor spot beside the work site inside the chunk's box (the side 1.12's altar end would be), else the spot on top of it. */
    private static BlockPos besideOnFloor(net.minecraft.world.level.WorldGenLevel level, BlockPos site,
            net.minecraft.world.level.levelgen.structure.BoundingBox chunk) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = site.relative(d);
            if (chunk.isInside(n) && level.getBlockState(n).isAir() && floor(level, n.below())) return n;
        }
        BlockPos up = site.above();
        return chunk.isInside(up) && level.getBlockState(up).isAir() ? up : null;
    }

    /**
     * {@link #VILLAGE_DOOR} for the templates of 1.21's villages ({@code village/...}): the placement settings get a processor that asks the hooks for the
     * door of the biome at each door. 1.12's own choice for a village of that style (acacia in savanna, spruce in taiga, oak elsewhere) keeps the
     * template's door, so only a door a hook really chose differently is swapped.
     */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings villageDoors(net.minecraft.resources.ResourceLocation id,
            net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings settings) {
        if (settings == null || id == null || !id.getPath().startsWith("village/") || !VILLAGE_DOOR.listed()) return settings;
        String[] parts = id.getPath().split("/");
        String style = parts.length > 1 ? parts[1] : "";
        settings.addProcessor(new VillageDoorProcessor(style));
        return settings;
    }

    /** Swaps a village template's doors for the door the hooks answer for the biome there (facing, half, hinge, open and power kept). */
    static final class VillageDoorProcessor extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor {
        private final String style;

        VillageDoorProcessor(String style) {
            this.style = style;
        }

        /** The door 1.12 itself gave a village of this style (Village.biomeDoor). */
        private legacyconnector.v1_12_2.net.minecraft.block.BlockDoor styleDoor() {
            return switch (style) {
                case "savanna" -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.ACACIA_DOOR;
                case "taiga" -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.SPRUCE_DOOR;
                default -> legacyconnector.v1_12_2.net.minecraft.init.Blocks.OAK_DOOR;
            };
        }

        @Override
        public net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo processBlock(
                net.minecraft.world.level.LevelReader level, BlockPos offset, BlockPos pos,
                net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo original,
                net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo info,
                net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings settings) {
            if (info == null || !(info.state().getBlock() instanceof net.minecraft.world.level.block.DoorBlock) || !VILLAGE_DOOR.active()) return info;
            try {
                var start = new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Start();
                start.biome = BiomeBridge1122.legacy(level.getBiome(info.pos()));
                Object[] a = VILLAGE_DOOR.answer(start);
                if (a == null || !(a[0] instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockDoor door) || door == styleDoor()) return info;
                var doorState = StatesBridge1122.toModern(door.getDefaultState());
                if (doorState == null || !(doorState.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) || doorState.getBlock() == info.state().getBlock()) {
                    return info;
                }
                return new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(info.pos(),
                        doorState.getBlock().withPropertiesOf(info.state()), info.nbt());
            } catch (RuntimeException | LinkageError e) {
                return info;
            }
        }

        /** Only for encoding, which placement settings never are. */
        @Override
        protected net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType<?> getType() {
            return net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType.NOP;
        }
    }
}
