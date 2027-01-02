package org.kylebeep.legacyconnector.v1_7_10.adapter;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Modern item for one metadata variant of a 1.7.10 item; all behaviour is forwarded through {@link ItemCallbacks}. */
public class LegacyItemAdapter extends net.minecraft.world.item.Item implements LegacyItemHolder, org.kylebeep.legacyconnector.core.CodeNames.Named, org.kylebeep.legacyconnector.core.MobGear.Weighed {
    @Override
    public org.kylebeep.legacyconnector.core.MobGear mcc$gear() {
        return switch (legacyItem()) {
            case legacyconnector.v1_7_10.net.minecraft.item.ItemSword sword -> org.kylebeep.legacyconnector.core.MobGear.sword(sword.func_150931_i());
            case legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor -> org.kylebeep.legacyconnector.core.MobGear.armor(armor.damageReduceAmount);
            case legacyconnector.v1_7_10.net.minecraft.item.ItemBow bow -> org.kylebeep.legacyconnector.core.MobGear.BOW;
            case null, default -> org.kylebeep.legacyconnector.core.MobGear.OTHER;
        };
    }

    /** The legacy item and its overrides, replaced whole by {@link #rebind}. */
    private volatile LegacyItemBinding binding;
    private final int meta;

    public LegacyItemAdapter(Item legacy, int meta, Properties properties) {
        super(properties);
        this.binding = LegacyItemBinding.of(legacy);
        this.meta = meta;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return ItemCallbacks.useOn(binding.legacy(), context, false);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemCallbacks.use(binding.legacy(), level, player, hand);
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, net.minecraft.world.level.LevelReader level, BlockPos pos, Player player) {
        return ItemCallbacks.sneakBypass(binding.legacy(), level, pos, player) || super.doesSneakBypassUse(stack, level, pos, player);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        InteractionResult first = ItemCallbacks.useOn(binding.legacy(), context, true);
        if (first != InteractionResult.PASS || !binding.customRecordUse()
                || !context.getLevel().getBlockState(context.getClickedPos()).is(net.minecraft.world.level.block.Blocks.JUKEBOX)
                || context.getLevel().getBlockState(context.getClickedPos()).getValue(net.minecraft.world.level.block.JukeboxBlock.HAS_RECORD)) {
            return first;
        }
        // The modern jukebox consumes playable items before useOn; legacy record overrides must get the click first.
        return ItemCallbacks.useOn(binding.legacy(), context, false);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        return ItemCallbacks.finishUsing(binding.legacy(), stack, level, entity);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return ItemCallbacks.useDuration(binding.legacy(), stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return ItemCallbacks.useAnimation(binding.legacy(), stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        ItemCallbacks.useTick(binding.legacy(), stack, level, entity, remainingUseDuration);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        ItemCallbacks.releaseUsing(binding.legacy(), stack, level, entity, timeLeft);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        ItemCallbacks.inventoryTick(binding.legacy(), stack, level, entity, slot, selected);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return ItemCallbacks.hurtEnemy(binding.legacy(), stack, target, attacker);
    }

    @Override
    public float getAttackDamageBonus(Entity target, float damage, net.minecraft.world.damagesource.DamageSource source) {
        return Math.max(-damage, ItemCallbacks.attackDamageBonus(binding.legacy(), target, source)) + super.getAttackDamageBonus(target, damage, source);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        Boolean own = ItemCallbacks.enchantable(binding, stack);
        return own != null ? own : super.isEnchantable(stack);
    }

    @Override
    public void onCraftedBy(ItemStack stack, Level level, Player player) {
        super.onCraftedBy(stack, level, player);
        ItemCallbacks.created(binding.legacy(), stack, level, player);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        return ItemCallbacks.mineBlock(binding.legacy(), stack, level, state, pos, miner);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        return ItemCallbacks.interactLiving(binding.legacy(), stack, player, target, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ItemCallbacks.tooltip(binding.legacy(), stack, tooltip, flag);
    }

    /** 1.7.10 re-equipped the held item only for another item or damage value; a stack whose NBT changes while held (a charged sword) stays up. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return ItemCallbacks.reequip(oldStack, newStack, slotChanged);
    }

    @Override
    public Component getName(ItemStack stack) {
        return ItemCallbacks.rarityName(binding.legacy(), stack, ItemCallbacks.name(binding.legacy(), stack, binding.customName()), binding.customRarity());
    }

    @Override
    public Component mcc$codeName(ItemStack stack) {
        return binding.customName() ? ItemCallbacks.name(binding.legacy(), stack, true) : null;
    }

    /** The item's own key; a subtype has an item of its own here, so it is the subtype's (modern lists ask the item, without a stack). */
    @Override
    public String getDescriptionId() {
        return getDescriptionId(new ItemStack(this));
    }

    /** The stack's key as 1.7.10's getItemStackDisplayName looked it up (getUnlocalizedNameInefficiently: a subtype's own key), so native code translating the stack finds the mod's text. */
    @Override
    public String getDescriptionId(ItemStack stack) {
        try {
            var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
            String name = view == null ? null : binding.legacy().getUnlocalizedNameInefficiently(view);
            if (name != null && !name.isEmpty()) {
                return org.kylebeep.legacyconnector.core.CodeNames.itemKey(this, stack, name + ".name");
            }
        } catch (RuntimeException | LinkageError e) {
            // the stack-free key below, as before
        }
        return org.kylebeep.legacyconnector.core.CodeNames.itemKey(this, stack, binding.legacy().getUnlocalizedName() + ".name");
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return ItemCallbacks.foil(binding.legacy(), stack);
    }

    @Override
    public <T extends net.minecraft.world.entity.LivingEntity> int damageItem(ItemStack stack, int amount, @org.jetbrains.annotations.Nullable T entity,
            java.util.function.Consumer<net.minecraft.world.item.Item> onBroken) {
        return ItemCallbacks.wear(stack, super.damageItem(stack, amount, entity, onBroken));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return ItemCallbacks.barVisible(binding.legacy(), stack);
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return ItemCallbacks.barWidth(binding.legacy(), stack);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return ItemCallbacks.barColor(binding.legacy(), stack);
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        return !ItemCallbacks.sparesBlocks(binding.legacy(), player.isCreative()) && super.canAttackBlock(state, level, pos, player);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return ItemCallbacks.destroySpeed(binding.legacy(), stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return ItemCallbacks.correctTool(binding.legacy(), stack, state) || super.isCorrectToolForDrops(stack, state);
    }

    /**
     * Legacy tools as modern tools: an item that is (or extends) the shim's pickaxe, axe, spade, hoe, sword or shears, or declares the
     * Forge tool class ({@code getToolClasses}), answers the matching ItemAbilities, so modern code (Create, farming and mining mods)
     * treats it like any other tool.
     */
    @Override
    public boolean canPerformAction(ItemStack stack, net.neoforged.neoforge.common.ItemAbility ability) {
        String toolClass = toolClassOf(ability);
        if (toolClass != null && hasToolClass(toolClass, stack)) return true;
        return super.canPerformAction(stack, ability);
    }

    private static String toolClassOf(net.neoforged.neoforge.common.ItemAbility a) {
        if (a == net.neoforged.neoforge.common.ItemAbilities.PICKAXE_DIG) return "pickaxe";
        if (a == net.neoforged.neoforge.common.ItemAbilities.AXE_DIG || a == net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP
                || a == net.neoforged.neoforge.common.ItemAbilities.AXE_SCRAPE || a == net.neoforged.neoforge.common.ItemAbilities.AXE_WAX_OFF) return "axe";
        if (a == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_DIG || a == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN) return "shovel";
        if (a == net.neoforged.neoforge.common.ItemAbilities.HOE_DIG || a == net.neoforged.neoforge.common.ItemAbilities.HOE_TILL) return "hoe";
        if (a == net.neoforged.neoforge.common.ItemAbilities.SWORD_DIG) return "sword";
        // 1.21's sweep attack: a legacy sword sweeps like a vanilla one (items.modernCombat)
        if (a == net.neoforged.neoforge.common.ItemAbilities.SWORD_SWEEP && org.kylebeep.legacyconnector.core.LegacyConfig.modernWeaponCombat()) return "sword";
        if (a == net.neoforged.neoforge.common.ItemAbilities.SHEARS_DIG || a == net.neoforged.neoforge.common.ItemAbilities.SHEARS_HARVEST) return "shears";
        return null;
    }

    private boolean hasToolClass(String toolClass, ItemStack stack) {
        switch (toolClass) {
            case "pickaxe": if (binding.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe) return true; break;
            case "axe": if (binding.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemAxe) return true; break;
            case "shovel": if (binding.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemSpade) return true; break;
            case "hoe": if (binding.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemHoe) return true; break;
            case "sword": if (binding.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemSword) return true; break;
            case "shears": if (binding.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemShears) return true; break;
            default: break;
        }
        try {
            var classes = binding.legacy().getToolClasses(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack));
            return classes != null && classes.contains(toolClass);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return ItemCallbacks.remainder(binding.legacy(), stack);
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return ItemCallbacks.hasRemainder(binding.legacy(), stack);
    }

    @Override
    public int getBurnTime(ItemStack stack, RecipeType<?> recipeType) {
        // wood and wooden tools first, then the mods' fuel handlers, as 1.7.10; a data pack's word stands for either
        int wood = ItemCallbacks.woodBurnTime(binding.legacy());
        int t = wood > 0 ? 0 : ItemCallbacks.burnTime(stack);
        if (t <= 0) t = super.getBurnTime(stack, recipeType);
        return t > 0 ? t : wood;
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        return ItemCallbacks.entityItemUpdate(binding.legacy(), entity);
    }

    /** Forge: the item's own despawn age for its item entities (1.7.10 EntityItem took it in the constructor); the modern item entity asks this on every setItem. */
    @Override
    public int getEntityLifespan(ItemStack stack, net.minecraft.world.level.Level level) {
        try {
            return binding.legacy().getEntityLifespan(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack),
                    level == null ? null : legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level));
        } catch (RuntimeException | LinkageError e) {
            return super.getEntityLifespan(stack, level);
        }
    }

    /** 1.7.10 coremods' answer to "does this enchantment fit the item" ({@code CoremodSitesWorld.ENCHANT_VALID}), else the game's. */
    @Override
    public boolean supportsEnchantment(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        Boolean hooked = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.ENCHANT_VALID.listed()
                ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.enchantValid(stack, enchantment) : null;
        return hooked != null ? hooked : super.supportsEnchantment(stack, enchantment);
    }

    /** Forge's {@code Item.isBookEnchantable(stack, book)}: the anvil asks the item whether the book may be applied. */
    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        if (!binding.customBookEnchant()) return super.isBookEnchantable(stack, book);
        try {
            return binding.legacy().isBookEnchantable(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack),
                    legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(book));
        } catch (RuntimeException | LinkageError e) {
            return super.isBookEnchantable(stack, book);
        }
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return ItemCallbacks.enchantability(binding.legacy(), stack);
    }

    /** The anvil repairs a legacy tool or armor piece with what its {@code getIsRepairable} accepts (its material's ingot, Thaumium for Thaumcraft's tools). */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && ItemCallbacks.combinable(binding.legacy());
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return ItemCallbacks.repairable(binding.legacy(), stack, repairCandidate);
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity target) {
        return ItemCallbacks.leftClickEntity(binding.legacy(), stack, player, target);
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.InteractionHand hand) {
        return ItemCallbacks.entitySwing(binding.legacy(), stack, entity);
    }

    /** Stack size and durability as the item holds them now (a stack made before a late registry swap keeps older defaults in its own map). */
    @Override
    public int getMaxStackSize(ItemStack stack) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.currentDefault(stack, net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return ItemCallbacks.maxDamage(binding.legacy(), stack,
                org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.currentDefault(stack, net.minecraft.core.component.DataComponents.MAX_DAMAGE, 0));
    }

    /** Runs {@code replacement} from now on (a registry or id-table swap of the legacy item); the modern item and its stacks stay. */
    public void rebind(Item replacement) {
        binding = LegacyItemBinding.of(replacement);
    }

    @Override
    public Object legacyItem() {
        return binding.legacy();
    }

    @Override
    public int legacyMeta() {
        return meta;
    }

    /** Legacy armor is worn in the slot its armorType names. */
    @Override
    public net.minecraft.world.entity.EquipmentSlot getEquipmentSlot(ItemStack stack) {
        if (binding.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armor && armor.armorType >= 0 && armor.armorType < 4) {
            return ARMOR_SLOTS[armor.armorType];
        }
        return null;
    }

    /**
     * 1.7.10's armor slots asked {@code Item.isValidArmor(stack, armorType, entity)} (0 helmet .. 3 boots): a mod item that is no
     * {@code ItemArmor} may be worn (a mask, a backpack on the chest), an armor piece may refuse a slot. NeoForge's armor slots ask
     * {@code canEquip}; other slots keep the default.
     */
    @Override
    public boolean canEquip(ItemStack stack, net.minecraft.world.entity.EquipmentSlot armorType, net.minecraft.world.entity.LivingEntity entity) {
        int type = switch (armorType) {
            case HEAD -> 0;
            case CHEST -> 1;
            case LEGS -> 2;
            case FEET -> 3;
            default -> -1;
        };
        if (type < 0) return super.canEquip(stack, armorType, entity);
        try {
            return binding.legacy().isValidArmor(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack), type,
                    entity == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Items").warn("isValidArmor of {} failed: {}", binding.legacy().getClass().getName(), e.toString());
            return super.canEquip(stack, armorType, entity);
        }
    }

    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {
            net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};

    /** Forge: the item may refuse to be thrown with the drop key, or do something of its own then (a gem that turns into a portal). */
    @Override
    public boolean onDroppedByPlayer(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player) {
        // the old client only sent the drop request; the item was asked on the server
        if (player.level().isClientSide()) return true;
        try {
            return binding.legacy().onDroppedByPlayer(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack),
                    (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player));
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Items").warn("onDroppedByPlayer of {} failed: {}", binding.legacy().getClass().getName(), e.toString());
            return true;
        }
    }
}
