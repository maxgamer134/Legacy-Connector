package legacyconnector.v1_12_2.net.minecraft.item;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;

/**
 * Base of pickaxes, axes and shovels: a tool material and the blocks it is effective on. As in Forge 1.12 a pickaxe, axe or shovel
 * declares its tool class with the material's harvest level; whether a block is mined by a tool class comes from the block's Forge
 * harvest tool (legacy blocks) or the modern {@code mineable} tags (vanilla and modern blocks), the level a block needs from its
 * harvest level or the modern {@code needs_*_tool} tags. Tags are only read while mining, never while mods load.
 */
public class ItemTool extends Item {
    protected final Set<Block> effectiveBlocks;
    protected float efficiency;
    protected float attackDamage;
    protected float attackSpeed;
    protected final ToolMaterial toolMaterial;
    /** Forge: the one class a pickaxe, axe or shovel names, whatever else is set beside it; null for other tools. */
    private String toolClass;

    protected ItemTool(ToolMaterial material, Set<Block> effectiveBlocks) {
        this(0.0F, 0.0F, material, effectiveBlocks);
    }

    protected ItemTool(float attackDamage, float attackSpeed, ToolMaterial material, Set<Block> effectiveBlocks) {
        this.toolMaterial = material;
        this.effectiveBlocks = effectiveBlocks;
        this.maxStackSize = 1;
        setMaxDamage(material.getMaxUses());
        this.efficiency = material.getEfficiency();
        this.attackDamage = attackDamage + material.getAttackDamage();
        this.attackSpeed = attackSpeed;
        this.toolClass = this instanceof ItemPickaxe ? "pickaxe" : this instanceof ItemAxe ? "axe" : this instanceof ItemSpade ? "shovel" : null;
        // 1.12 put it in this tab unless the mod chose another
        setCreativeTab(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.TOOLS);
    }

    @Override
    public Set<String> getToolClasses(ItemStack stack) {
        return toolClass != null ? com.google.common.collect.ImmutableSet.of(toolClass) : super.getToolClasses(stack);
    }

    /** Forge: the level the mod set, else the material's for the tool's own class. */
    @Override
    public int getHarvestLevel(ItemStack stack, String toolClass, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, IBlockState blockState) {
        int set = super.getHarvestLevel(stack, toolClass, player, blockState);
        return set == -1 && toolClass != null && toolClass.equals(this.toolClass) ? toolMaterial.getHarvestLevel() : set;
    }

    /** Forge: full efficiency on blocks one of the tool's classes is effective on, or on the tool's own effective blocks. */
    @Override
    public float getDestroySpeed(ItemStack stack, IBlockState state) {
        try {
            for (String type : getToolClasses(stack)) {
                if (state != null && state.getBlock().isToolEffective(type, state) || mcc$effective(type, state)) return efficiency; // the block is asked first, whether it names a tool or not
            }
            return effectiveBlocks != null && state != null && effectiveBlocks.contains(state.getBlock()) ? efficiency : 1.0F;
        } catch (RuntimeException | LinkageError e) {
            return 1.0F;
        }
    }

    /** The modern block tag of the blocks a Forge tool class mines, or null for other classes. */
    public static TagKey<net.minecraft.world.level.block.Block> mcc$mineable(String toolClass) {
        return switch (toolClass == null ? "" : toolClass) {
            case "pickaxe" -> BlockTags.MINEABLE_WITH_PICKAXE;
            case "axe" -> BlockTags.MINEABLE_WITH_AXE;
            case "shovel" -> BlockTags.MINEABLE_WITH_SHOVEL;
            case "hoe" -> BlockTags.MINEABLE_WITH_HOE;
            default -> null;
        };
    }

    /** The 1.12 harvest level (wood 0, stone 1, iron 2, diamond 3) a modern block needs from its tier tags. */
    public static int mcc$requiredLevel(net.minecraft.world.level.block.state.BlockState state) {
        if (state == null) return 0;
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) return 3;
        if (state.is(BlockTags.NEEDS_IRON_TOOL)) return 2;
        if (state.is(BlockTags.NEEDS_STONE_TOOL)) return 1;
        return 0;
    }

    /** True if a tool of this class mines the block: the block's Forge harvest tool, else the modern mineable tag. */
    public static boolean mcc$effective(String toolClass, IBlockState state) {
        if (toolClass == null || state == null || state.getBlock() == null) return false;
        Block block = state.getBlock();
        if (block.getHarvestTool(state) != null) return block.isToolEffective(toolClass, state);
        TagKey<net.minecraft.world.level.block.Block> tag = mcc$mineable(toolClass);
        return tag != null && org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state).is(tag);
    }

    /** The harvest level the block needs: its Forge harvest level when it names a harvest tool, else the modern tier tags. */
    public static int mcc$requiredLevel(IBlockState state) {
        Block block = state.getBlock();
        if (block.getHarvestTool(state) != null) return Math.max(0, block.getHarvestLevel(state));
        return mcc$requiredLevel(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state));
    }

    /** Forge 1.12's rule (ForgeHooks.canHarvestBlock): a tool class that mines the block, at a harvest level at least the block's. */
    public static boolean mcc$canHarvest(Item item, ItemStack stack, IBlockState state) {
        if (item == null || state == null || state.getBlock() == null) return false;
        int needed = mcc$requiredLevel(state);
        // Forge asked the item for its level of the block's own class, also one the mod set beside those the item names
        String named = state.getBlock().getHarvestTool(state);
        if (named != null) return item.getHarvestLevel(stack, named, null, state) >= needed;
        java.util.Set<String> classes = item.getToolClasses(stack);
        if (classes == null || classes.isEmpty()) return false;
        for (String type : classes) {
            if (mcc$effective(type, state) && item.getHarvestLevel(stack, type, null, state) >= needed) return true;
        }
        return false;
    }

    /** The item classes of mods with a {@code canHarvestBlock} of their own. */
    private static final ClassValue<Boolean> OWN_HARVEST = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "canHarvestBlock", IBlockState.class)
                        || org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "canHarvestBlock", IBlockState.class, ItemStack.class)) return true;
            }
            return false;
        }
    };

    /**
     * ForgeHooks.canHarvestBlock for an item whose mod answers {@code canHarvestBlock} itself: the item's level of the block's own tool class decides where
     * it has one, everywhere else the mod's answer, also when it is no. Null where that is not known: another item, or a block 1.12.2 did not have.
     */
    public static Boolean mcc$ownHarvest(Item item, ItemStack stack, IBlockState state) {
        if (item == null || state == null || state.getBlock() == null || !OWN_HARVEST.get(item.getClass()) || ItemPickaxe.mcc$modernOnly(state.getBlock())) return null;
        String named = state.getBlock().getHarvestTool(state);
        int level = named == null ? -1 : item.getHarvestLevel(stack, named, null, state);
        return level < 0 ? item.canHarvestBlock(state, stack) : level >= state.getBlock().getHarvestLevel(state);
    }

    public ToolMaterial mcc$toolMaterial() {
        return toolMaterial;
    }

    /** 1.11.2 (1.12 kept only the name). */
    public ToolMaterial getToolMaterial() {
        return toolMaterial;
    }

    public String getToolMaterialName() {
        return toolMaterial.toString();
    }

    public int getItemEnchantability() {
        return toolMaterial.getEnchantability();
    }

    /** 1.12's weapon/tool modifiers: attack damage and attack speed in the main hand. */
    @Override
    public com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> getItemAttributeModifiers(
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot equipmentSlot) {
        com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> multimap = super.getItemAttributeModifiers(equipmentSlot);
        if (equipmentSlot == legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND) {
            multimap.put("generic.attackDamage", new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(ATTACK_DAMAGE_MODIFIER, "Tool modifier", (double) attackDamage, 0));
            multimap.put("generic.attackSpeed", new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(ATTACK_SPEED_MODIFIER, "Tool modifier", (double) attackSpeed, 0));
        }
        return multimap;
    }

    /** Hitting wears the item (2 points), as 1.12's did. */
    @Override
    public boolean hitEntity(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase attacker) {
        stack.damageItem(2, attacker);
        return true;
    }

    /** Breaking a block that takes time wears the item (1 points). */
    @Override
    public boolean onBlockDestroyed(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        if (!world.isRemote && (double) state.getBlockHardness(world, pos) != 0.0D) stack.damageItem(1, entity);
        return true;
    }

    /** Repaired in an anvil by the material's repair item (ore dictionary match), as in Forge. */
    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
        ItemStack mat = toolMaterial.getRepairItemStack();
        if (mcc$repairs(mat, repair)) return true;
        return super.getIsRepairable(toRepair, repair);
    }

    /** 1.8: no attack speed; a tool of 1.12's middle speed (its pickaxe's). */
    protected ItemTool(float attackDamage, ToolMaterial material, Set<Block> effectiveBlocks) {
        this(attackDamage, -2.8F, material, effectiveBlocks);
    }

    @Override
    public boolean isFull3D() {
        return true;
    }
}
