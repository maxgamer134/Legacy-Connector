package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** The modern item of a 1.12.2 ItemBlock: places its modern block. */
public class Legacy1122BlockItem extends net.minecraft.world.item.BlockItem implements org.kylebeep.legacyconnector.core.MinedOnClient, OwnWear1122, org.kylebeep.legacyconnector.util.HeldStackSwap.Hosted, org.kylebeep.legacyconnector.core.CodeNames.Named, org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    public Object gapSubject() {
        return legacy();
    }

    /** Volatile: a registry override rebinds it ({@link #mcc$rebind}). */
    private volatile Item legacy;
    private final int meta;

    public Legacy1122BlockItem(Item legacy, Block block, Properties properties) {
        this(legacy, 0, block, properties);
    }

    /** One subtype (stack metadata) of a 1.12.2 ItemBlock: an ItemBlock with subtypes is one modern item per metadata, as other items are. */
    public Legacy1122BlockItem(Item legacy, int meta, Block block, Properties properties) {
        super(block, properties);
        this.legacy = legacy;
        this.meta = meta;
    }

    public int meta() {
        return meta;
    }

    public Item legacy() {
        return legacy;
    }

    /** A registry override (1.12's ForgeRegistry) put another legacy item where this one's was: this modern item now runs it. */
    public void mcc$rebind(Item replacement) {
        this.legacy = replacement;
        this.callbacks = null;
        this.placementState = null;
    }

    @Override
    public net.minecraft.network.chat.Component mcc$codeName(ItemStack stack) {
        return ItemNames1122.byCode(legacy, stack, meta);
    }

    /** As {@link Legacy1122Item#getDescriptionId()}: the subtype's own key. */
    @Override
    public String getDescriptionId() {
        return getDescriptionId(new ItemStack(this));
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        // as Legacy1122Item: the stack's own key (an ItemBlock that adds the mod's namespace, a subtype's key); else the block's, as vanilla
        String key = Legacy1122Item.stackKey(legacy, stack);
        if (key != null) return org.kylebeep.legacyconnector.core.CodeNames.itemKey(this, stack, key);
        return super.getDescriptionId();
    }

    @Override
    public net.minecraft.network.chat.Component getName(ItemStack stack) {
        net.minecraft.network.chat.Component name = ItemNames1122.name(legacy, stack, meta);
        return name != null ? name : super.getName(stack);
    }

    /** A mod ItemBlock with its own placement code places through it; otherwise the modern placement with the legacy placement state. */
    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        if (cb().placeOnSide && !cb().placeOnSide(context)) return net.minecraft.world.InteractionResult.FAIL;
        return cb().use ? cb().use(context) : super.useOn(context);
    }

    private Boolean placementState;

    /**
     * The legacy state getStateForPlacement answered for the placement in progress. A modern state keeps only the block's meta, but a block with
     * a state property outside its meta (Colored Redstone's lamp and torch colour) is told the full state through {@link Legacy1122BlockEntity#mcc$placing}
     * when its tile entity is created, as {@code World.setBlockState} does for a mod's own placement code.
     */
    private static final ThreadLocal<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> LEGACY_STATE = new ThreadLocal<>();

    @Override
    protected boolean placeBlock(net.minecraft.world.item.context.BlockPlaceContext context, net.minecraft.world.level.block.state.BlockState state) {
        var legacyState = LEGACY_STATE.get();
        LEGACY_STATE.remove();
        if (legacyState == null) return placed(context, state);
        Legacy1122BlockEntity.mcc$placing(legacyState);
        try {
            return placed(context, state);
        } finally {
            Legacy1122BlockEntity.mcc$placing(null);
        }
    }

    private boolean placed(net.minecraft.world.item.context.BlockPlaceContext context, net.minecraft.world.level.block.state.BlockState state) {
        var level = context.getLevel();
        var pos = context.getClickedPos().immutable();
        var before = level.getBlockState(pos);
        if (!super.placeBlock(context, state)) return false;
        Legacy1122BlockCore.addedWhileRecorded(level, pos, before);
        return true;
    }

    /**
     * 1.12.2's {@code ItemBlock.placeBlockAt}: between setting the block and {@code onBlockPlacedBy} the tile entity takes the stack's
     * {@code BlockEntityTag}, which mods write into the drop of a box, tank or hive to keep what is in it.
     */
    @Override
    protected boolean updateCustomBlockEntityTag(net.minecraft.core.BlockPos pos, net.minecraft.world.level.Level level,
            net.minecraft.world.entity.player.Player player, ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        boolean changed = super.updateCustomBlockEntityTag(pos, level, player, stack, state);
        // the block stands now, on both sides (BlockItem.place asked): 1.12.2's order is the block, its tile entity told, the stack's data
        if (level.getBlockEntity(pos) instanceof Legacy1122BlockEntity host) host.mcc$toldItsBlock(true);
        if (level.isClientSide || !(legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock)) return changed;
        return ItemCallbacks1122.placedData(level, player, pos, stack) || changed;
    }

    /** The block's legacy getStateForPlacement (facing, half, ...) from the clicked side, hit point, stack metadata and placer. */
    @Override
    protected net.minecraft.world.level.block.state.BlockState getPlacementState(net.minecraft.world.item.context.BlockPlaceContext context) {
        LEGACY_STATE.remove();
        // a split block (SubtypeBlocks1122) places the block that holds the subtype's metadata
        var modern = super.getPlacementState(context);
        if (modern != null) modern = org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122.canonical(modern);
        if (modern == null || !(legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock ib) || ib.getBlock() == null) return modern;
        var block = ib.getBlock();
        if (placementState == null) {
            Class<?> W = legacyconnector.v1_12_2.net.minecraft.world.World.class, P = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class,
                    F = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class, L = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class,
                    f = float.class;
            placementState = Legacy1122Block.overrides(block, "getStateForPlacement", W, P, F, f, f, f, int.class, L)
                    || Legacy1122Block.overrides(block, "getStateForPlacement", W, P, F, f, f, f, int.class, L, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.class)
                    || legacy.getHasSubtypes();
        }
        if (!placementState) return modern;
        try {
            var pos = context.getClickedPos();
            var hit = context.getClickLocation();
            var placer = context.getPlayer() == null ? null : ItemCallbacks1122.living(context.getPlayer());
            int meta = ib.mcc$placedMeta(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(context.getItemInHand()));
            var state = block.getStateForPlacement(ItemCallbacks1122.world(context.getLevel()), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos),
                    legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(context.getClickedFace()), (float) (hit.x - pos.getX()), (float) (hit.y - pos.getY()),
                    (float) (hit.z - pos.getZ()), meta, placer, ItemCallbacks1122.hand(context.getHand()));
            var out = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
            // the state of another block as well: ItemBlock sets what it is told, so a torch's item places the wall torch
            if (out != null && !out.isAir() && canPlace(context, out)) {
                LEGACY_STATE.set(state);
                return out;
            }
            return modern;
        } catch (RuntimeException | LinkageError e) {
            return modern;
        }
    }

    /** The block itself is asked, as {@code World.mayPlace} did for every ItemBlock: a sapling refuses stone, a lamp a wall. */
    @Override
    protected boolean canPlace(net.minecraft.world.item.context.BlockPlaceContext context, net.minecraft.world.level.block.state.BlockState state) {
        if (!super.canPlace(context, state)) return false;
        // a 1.10 block's own canReplace is handed the stack being placed (its bridge method asks for it)
        org.kylebeep.legacyconnector.v1_11_2.bridge.Redirects1112.placing(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(context.getItemInHand()));
        try {
            return blockAgrees(context.getLevel(), context.getClickedPos(), context.getClickedFace());
        } finally {
            org.kylebeep.legacyconnector.v1_11_2.bridge.Redirects1112.placing(null);
        }
    }

    /** Whether the mod's block lets itself be placed there (its canPlaceBlockOnSide, which asks canPlaceBlockAt). */
    public boolean blockAgrees(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction side) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBlock ib) || ib.getBlock() == null) return true;
        try {
            return ib.getBlock().canPlaceBlockOnSide(ItemCallbacks1122.world(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos),
                    legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(side));
        } catch (RuntimeException | LinkageError e) {
            cb().failure("canPlaceBlockOnSide", e);
            return true;
        }
    }

    // ------------------------------------------------------------------ hooks the legacy item overrides (see ItemCallbacks1122)

    private volatile ItemCallbacks1122 callbacks;

    private ItemCallbacks1122 cb() {
        var c = callbacks;
        if (c == null) callbacks = c = new ItemCallbacks1122(legacy);
        return c;
    }

    /** Whether the hook is asked about every replaced stack (it may carry client state over), see HeldStackSwap. */
    @Override
    public boolean legacyconnector$ownReequipHook() {
        return cb().reequip;
    }

    /** Forge's Item.shouldCauseReequipAnimation: whether a changed stack in hand lowers and raises the held item. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return cb().reequip ? cb().reequip(oldStack, newStack, slotChanged) : super.shouldCauseReequipAnimation(oldStack, newStack, slotChanged);
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) {
        return cb().rightClick ? cb().rightClick(level, player, hand) : super.use(level, player, hand);
    }

    @Override
    public net.minecraft.world.InteractionResult onItemUseFirst(ItemStack stack, net.minecraft.world.item.context.UseOnContext context) {
        return cb().useFirst ? cb().useFirst(context) : super.onItemUseFirst(stack, context);
    }

    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (cb().update) cb().update(stack, level, entity, slot, selected);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity) {
        if (cb().useFinish) return cb().useFinish(stack, level, entity);
        ItemStack eaten = cb().foodEaten ? stack.copy() : null;
        ItemStack out = super.finishUsingItem(stack, level, entity);
        if (eaten != null) cb().foodEaten(eaten, level, entity);
        return out;
    }

    @Override
    public void releaseUsing(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity, int timeLeft) {
        if (cb().stoppedUsing) cb().stoppedUsing(stack, level, entity, timeLeft);
        else super.releaseUsing(stack, level, entity, timeLeft);
    }

    @Override
    public void onUseTick(net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity, ItemStack stack, int remaining) {
        if (cb().usingTick) cb().usingTick(stack, entity, remaining);
        else super.onUseTick(level, entity, stack, remaining);
    }

    @Override
    public int getUseDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity entity) {
        int modern = super.getUseDuration(stack, entity);
        return cb().useDuration ? cb().useDuration(stack, modern) : modern;
    }

    @Override
    public net.minecraft.world.item.UseAnim getUseAnimation(ItemStack stack) {
        var modern = super.getUseAnimation(stack);
        return cb().useAction ? cb().useAction(stack, modern) : modern;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, net.minecraft.world.entity.LivingEntity target, net.minecraft.world.entity.LivingEntity attacker) {
        return cb().hit ? cb().hit(stack, target, attacker) : super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public When mcc$minedOnClient() {
        return cb().destroyed ? When.BEFORE_REMOVAL : When.NEVER;
    }

    /** The legacy item has a doesSneakBypassUse of its own. */
    public boolean mcc$ownSneakBypass() {
        return cb().sneakBypass;
    }

    @Override
    public boolean mineBlock(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.LivingEntity entity) {
        return cb().destroyed ? cb().destroyed(stack, level, state, pos, entity) : super.mineBlock(stack, level, state, pos, entity);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        float modern = super.getDestroySpeed(stack, state);
        return cb().destroySpeed ? cb().destroySpeed(stack, state, modern) : modern;
    }

    @Override
    public net.minecraft.world.InteractionResult interactLivingEntity(ItemStack stack, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.entity.LivingEntity target, net.minecraft.world.InteractionHand hand) {
        return cb().interact ? cb().interact(stack, player, target, hand) : super.interactLivingEntity(stack, player, target, hand);
    }

    @Override
    public net.minecraft.network.chat.Component getHighlightTip(ItemStack stack, net.minecraft.network.chat.Component displayName) {
        return cb().highlightTip ? cb().highlightTip(stack, displayName) : super.getHighlightTip(stack, displayName);
    }

    /** The legacy item's own font for this stack (Forge's getFontRenderer), or null for the game's. */
    public legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer mcc$fontRenderer(ItemStack stack) {
        return cb().fontRenderer ? cb().fontRenderer(stack) : null;
    }

    @Override
    public String getCreatorModId(ItemStack stack) {
        String id = cb().creatorModId ? cb().creatorModId(stack) : null;
        return id != null ? id : super.getCreatorModId(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        boolean modern = super.isFoil(stack);
        return cb().effect ? cb().effect(stack, modern) : modern;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        Boolean legacyBar = cb().durabilityBar ? cb().durabilityBar(stack) : null;
        return legacyBar != null ? legacyBar : stack.getMaxDamage() != org.kylebeep.legacyconnector.core.LegacyDurability.UNBREAKING && super.isBarVisible(stack);
    }

    /** As {@link Legacy1122Item#getMaxDamage(ItemStack)}. */
    @Override
    public int getMaxDamage(ItemStack stack) {
        return Legacy1122Item.maximumOf(legacy, stack, super.getMaxDamage(stack));
    }

    @Override
    public <T extends net.minecraft.world.entity.LivingEntity> int damageItem(ItemStack stack, int amount, @org.jetbrains.annotations.Nullable T entity,
            java.util.function.Consumer<net.minecraft.world.item.Item> onBroken) {
        return org.kylebeep.legacyconnector.core.LegacyDurability.wear(stack.getMaxDamage(), super.damageItem(stack, amount, entity, onBroken));
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        Integer w = cb().durability ? cb().barWidth(stack) : null;
        return w != null ? Math.max(0, Math.min(13, w)) : super.getBarWidth(stack);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        Integer c = cb().durabilityColor ? cb().barColor(stack) : null;
        return c != null ? c : super.getBarColor(stack);
    }

    /** 1.12 container items (Forge, stack-aware): the tool that loses durability, the item that is never used up, the bucket left over. */
    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return cb().hasRemainder(stack);
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return cb().remainder(stack);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        Boolean own = cb().enchantable ? cb().enchantable(stack) : null;
        return own != null ? own : super.isEnchantable(stack);
    }

    @Override
    public void onCraftedBy(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player) {
        super.onCraftedBy(stack, level, player);
        if (cb().created) cb().created(stack, level, player);
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context, java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        if (cb().tooltip) cb().appendHoverText(stack, context, lines, flag);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, net.minecraft.world.entity.item.ItemEntity entity) {
        return cb().entityItemUpdate ? cb().entityItemUpdate(entity) : super.onEntityItemUpdate(stack, entity);
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player) {
        return cb().sneakBypass ? cb().sneakBypass(stack, level, pos, player) : super.doesSneakBypassUse(stack, level, pos, player);
    }

    @Override
    public boolean canAttackBlock(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player) {
        if (cb().creativeDestroy && player.isCreative() && !cb().creativeDestroy(player.getMainHandItem(), level, pos, player)) return false;
        return super.canAttackBlock(state, level, pos, player);
    }

    /** Furnace fuel: the item's own getItemBurnTime when it gives one (0 = not fuel), else the usual rules (fuel data maps, fuel handlers). */
    @Override
    public int getBurnTime(ItemStack stack, net.minecraft.world.item.crafting.RecipeType<?> recipeType) {
        if (cb().burn) {
            int t = cb().burnTime(stack);
            if (t >= 0) return t;
        }
        int t = super.getBurnTime(stack, recipeType);
        return t > 0 ? t : cb().classBurnTime();
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return cb().bookEnchant ? cb().bookEnchantable(stack, book) : super.isBookEnchantable(stack, book);
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && cb().combinable();
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return cb().repair ? cb().repairable(stack, repairCandidate) : super.isValidRepairItem(stack, repairCandidate);
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity) {
        return cb().leftClick ? cb().leftClickEntity(stack, player, entity) : super.onLeftClickEntity(stack, player, entity);
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack stack, net.minecraft.world.entity.player.Player player) {
        return cb().dropped ? cb().droppedByPlayer(stack, player) : super.onDroppedByPlayer(stack, player);
    }

    /** The enchanting table offers an enchantment as the item's canApplyAtEnchantingTable says, when the mod answers it itself. */
    @Override
    public boolean isPrimaryItemFor(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        if (cb().enchantTable) {
            Boolean r = cb().enchantingTable(stack, enchantment);
            if (r != null) return r;
        }
        return super.isPrimaryItemFor(stack, enchantment);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        int modern = super.getMaxStackSize(stack);
        return cb().stackLimit ? cb().stackLimit(stack, modern) : modern;
    }

    @Override
    public int getEntityLifespan(ItemStack stack, net.minecraft.world.level.Level level) {
        int modern = super.getEntityLifespan(stack, level);
        return cb().lifespan ? cb().lifespan(stack, level, modern) : modern;
    }

    @Override
    public void verifyComponentsAfterLoad(ItemStack stack) {
        super.verifyComponentsAfterLoad(stack);
        Legacy1122Item.movedWear(legacy, stack);
    }

    @Override
    public boolean mcc$damageable(ItemStack stack) {
        return Legacy1122Item.damageable(legacy, stack);
    }

    @Override
    public boolean mcc$oneMore() {
        return !org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy);
    }

    @Override
    public Boolean mcc$wornOut(ItemStack stack) {
        return Legacy1122Item.wornOut(legacy, cb(), stack);
    }

    @Override
    public int getDamage(ItemStack stack) {
        // while the maximum is read the damage is not cut at it
        if (Legacy1122Item.readingMaximum()) return Legacy1122Item.storedDamage(stack);
        Integer own = cb().readDamage && Legacy1122Item.wears(legacy, stack) ? cb().damage(stack) : null;
        return own != null ? own : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy) ? Legacy1122Item.storedDamage(stack) : super.getDamage(stack);
    }

    @Override
    public void setDamage(ItemStack stack, int damage) {
        if (cb().writeDamage && Legacy1122Item.wears(legacy, stack) && cb().setDamage(stack, damage)) return;
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.stackDurability(legacy)) Legacy1122Item.storeDamage(stack, damage);
        else super.setDamage(stack, damage);
    }
}
