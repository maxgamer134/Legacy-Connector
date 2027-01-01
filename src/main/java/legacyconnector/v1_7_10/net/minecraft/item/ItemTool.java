package legacyconnector.v1_7_10.net.minecraft.item;

import java.util.Collections;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;

/**
 * Vanilla/Forge 1.7.10 tool base. Effectiveness and harvest levels use the modern block tags
 * ({@code mineable/pickaxe}, {@code needs_iron_tool}, ...) plus legacy Forge harvest tools, so a legacy pickaxe works
 * on vanilla and legacy blocks alike.
 */
public class ItemTool extends Item {
    protected float efficiencyOnProperMaterial = 4.0F;
    /** Not final and not private: mods (RotaryCraft's bedrock tools) assign it from their own constructors. */
    public float damageVsEntity;
    protected Item.ToolMaterial toolMaterial;
    /** The blocks this tool mines at full speed (MCP name: mods read and fill it, CoFH's hammers and sickles). */
    public Set<Block> effectiveBlocksTool;
    /** Forge: the tool class ("pickaxe", "axe", "shovel") this tool mines with, if any. */
    private String toolClass;

    @SuppressWarnings({"rawtypes", "unchecked"})
    /** Vanilla tool wrapper: the material follows from the vanilla name (wooden_/stone_/iron_/golden_/diamond_). */
    protected ItemTool(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info, float damage) {
        super(info);
        this.toolMaterial = mcc$materialOf(info);
        this.efficiencyOnProperMaterial = toolMaterial.getEfficiencyOnProperMaterial();
        this.damageVsEntity = damage + toolMaterial.getDamageVsEntity();
        this.effectiveBlocksTool = java.util.Collections.emptySet();
        this.toolClass = mcc$classOf(this);
    }

    private static String mcc$classOf(ItemTool tool) {
        return tool instanceof ItemPickaxe ? "pickaxe" : tool instanceof ItemAxe ? "axe" : tool instanceof ItemSpade ? "shovel" : null;
    }

    public static Item.ToolMaterial mcc$materialOf(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        // a modern tool 1.7.10 did not have (netherite, other mods' tiers): the legacy material closest to its tier
        if (info.modern() instanceof net.minecraft.world.item.TieredItem tiered) return mcc$closestMaterial(tiered.getTier());
        String n = info.legacyName();
        if (n.contains("diamond")) return Item.ToolMaterial.EMERALD;
        if (n.contains("golden")) return Item.ToolMaterial.GOLD;
        if (n.contains("iron")) return Item.ToolMaterial.IRON;
        if (n.contains("stone")) return Item.ToolMaterial.STONE;
        return Item.ToolMaterial.WOOD;
    }

    /** The 1.7.10 material for a modern tier: the vanilla tiers by name (netherite counts as diamond), others by durability and speed. */
    public static Item.ToolMaterial mcc$closestMaterial(net.minecraft.world.item.Tier tier) {
        if (tier instanceof net.minecraft.world.item.Tiers t) {
            return switch (t) {
                case WOOD -> Item.ToolMaterial.WOOD;
                case STONE -> Item.ToolMaterial.STONE;
                case IRON -> Item.ToolMaterial.IRON;
                case GOLD -> Item.ToolMaterial.GOLD;
                case DIAMOND, NETHERITE -> Item.ToolMaterial.EMERALD;
            };
        }
        int uses = tier.getUses();
        if (uses >= 1561) return Item.ToolMaterial.EMERALD;
        if (uses >= 250) return Item.ToolMaterial.IRON;
        if (tier.getSpeed() >= 12.0F) return Item.ToolMaterial.GOLD;
        if (uses >= 131) return Item.ToolMaterial.STONE;
        return Item.ToolMaterial.WOOD;
    }

    protected ItemTool(float damage, Item.ToolMaterial material, Set effectiveBlocksTool) {
        this.toolMaterial = material == null ? Item.ToolMaterial.WOOD : material;
        this.effectiveBlocksTool = effectiveBlocksTool == null ? Collections.emptySet() : effectiveBlocksTool;
        this.maxStackSize = 1;
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabTools);
        this.setMaxDamage(toolMaterial.getMaxUses());
        this.efficiencyOnProperMaterial = toolMaterial.getEfficiencyOnProperMaterial();
        this.damageVsEntity = damage + toolMaterial.getDamageVsEntity();
        this.toolClass = mcc$classOf(this);
    }

    /** 1.6.4: the blocks it mines at full speed as an array (the id is claimed by the version's facade). */
    protected ItemTool(float damage, Item.ToolMaterial material, Block[] effectiveBlocks) {
        this(damage, material, effectiveBlocks == null ? null : new java.util.HashSet<>(java.util.Arrays.asList(effectiveBlocks)));
    }

    /** Up to 1.5.2: as above, with the damage as a whole number. */
    protected ItemTool(int damage, Item.ToolMaterial material, Block[] effectiveBlocks) {
        this((float) damage, material, effectiveBlocks);
    }

    static TagKey<net.minecraft.world.level.block.Block> mineable(String toolClass) {
        return switch (toolClass == null ? "" : toolClass) {
            case "pickaxe" -> BlockTags.MINEABLE_WITH_PICKAXE;
            case "axe" -> BlockTags.MINEABLE_WITH_AXE;
            case "shovel" -> BlockTags.MINEABLE_WITH_SHOVEL;
            case "hoe" -> BlockTags.MINEABLE_WITH_HOE;
            default -> null;
        };
    }

    /** Harvest level a block needs from its modern tier tags (0 = any tool of the right kind). */
    static int requiredLevel(Block block) {
        var modern = modernOf(block);
        if (modern == null) return 0;
        var state = modern.defaultBlockState();
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) return 3;
        if (state.is(BlockTags.NEEDS_IRON_TOOL)) return 2;
        if (state.is(BlockTags.NEEDS_STONE_TOOL)) return 1;
        return 0;
    }

    /** True if blocks of this kind are mined by this tool class (Forge harvest tool, or the modern mineable tag). */
    static boolean effectiveFor(String toolClass, Block block, int meta) {
        if (block == null || toolClass == null) return false;
        if (block.isToolEffective(toolClass, meta)) return true;
        if (block.mcc$isDull(toolClass, meta)) return false;
        TagKey<net.minecraft.world.level.block.Block> tag = mineable(toolClass);
        var modern = modernOf(block);
        return tag != null && modern != null && modern.defaultBlockState().is(tag);
    }

    /** Which of the stack's tool classes mines the block (ForgeHooks.isToolEffective asks them all), or null. */
    private String effectiveClass(ItemStack stack, Block block, int meta) {
        for (String type : getToolClasses(stack)) {
            if (effectiveFor(type, block, meta)) return type;
        }
        return null;
    }

    /** The modern block, vanilla blocks included (their legacy wrappers have no mcc$modern: stone was mineable by no pickaxe). */
    private static net.minecraft.world.level.block.Block modernOf(Block block) {
        if (block == null) return null;
        if (block.mcc$modern != null) return block.mcc$modern;
        try {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(block);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public float getStrVsBlock(ItemStack stack, Block block) {
        if (mcc$vanillaShell() && block != null) {
            Set<Block> own = this instanceof ItemPickaxe ? ItemPickaxe.effectiveBlocks : this instanceof ItemAxe ? ItemAxe.field_150917_c : this instanceof ItemSpade ? ItemSpade.field_150916_c : Set.of();
            if (own.contains(block)) return efficiencyOnProperMaterial;
            // a vanilla pickaxe, axe or shovel: the modern tool's speed (1.7.10's pickaxe and axe also counted their materials: iron, rock, wood)
            try {
                return org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.toModern(this, 1, 0).getDestroySpeed(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block, 0));
            } catch (RuntimeException e) {
                // the legacy answer
            }
        }
        return effectiveBlocksTool.contains(block) || effectiveClass(stack, block, 0) != null ? efficiencyOnProperMaterial : 1.0F;
    }

    @Override
    public float getDigSpeed(ItemStack stack, Block block, int meta) {
        if (mcc$vanillaShell() && block != null) {
            try {
                return org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.toModern(this, 1, 0).getDestroySpeed(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block, meta));
            } catch (RuntimeException e) {
                // the legacy answer
            }
        }
        for (String type : getToolClasses(stack)) {
            if (effectiveFor(type, block, meta)) return efficiencyOnProperMaterial;
        }
        return effectiveBlocksTool.contains(block) ? efficiencyOnProperMaterial : super.getDigSpeed(stack, block, meta);
    }

    /** The tool classes of mods with a func_150897_b ({@code canHarvestBlock(Block)}) of their own. */
    private static final ClassValue<Boolean> OWN_HARVEST = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "canItemHarvestBlock", Block.class)) return true;
            }
            return false;
        }
    };

    @Override
    public boolean canHarvestBlock(Block block, ItemStack stack) {
        if (mcc$vanillaShell()) return super.canHarvestBlock(block, stack);
        // Forge asked the tool for its level of the block's own class, also one the mod set beside the tool's own (ForgeHooks.canHarvestBlock)
        String named = block.getHarvestTool(0);
        int own = named == null ? -1 : getHarvestLevel(stack, named);
        if (own >= 0) return own >= block.getHarvestLevel(0);
        // from here on Forge asked the player, who asks the tool's func_150897_b: a mod's own answer. For a block 1.7.10 did not have, its no is none yet
        if (OWN_HARVEST.get(getClass()) && (canItemHarvestBlock(block) || !block.mcc$modernOnly())) return super.canHarvestBlock(block, stack);
        for (String type : getToolClasses(stack)) {
            if (!effectiveFor(type, block, 0)) continue;
            return getHarvestLevel(stack, type) >= (block.getHarvestTool(0) != null ? block.getHarvestLevel(0) : requiredLevel(block));
        }
        return super.canHarvestBlock(block, stack);
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        stack.damageItem(2, attacker);
        return true;
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z, EntityLivingBase entity) {
        if (block.getBlockHardness(world, x, y, z) != 0.0D) stack.damageItem(1, entity);
        return true;
    }

    @Override
    public boolean isFull3D() {
        return true;
    }

    public Item.ToolMaterial func_150913_i() {
        return toolMaterial;
    }

    @Override
    public int getItemEnchantability() {
        return toolMaterial.getEnchantability();
    }

    public String getToolMaterialName() {
        return toolMaterial.toString();
    }

    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack material) {
        ItemStack repair = toolMaterial.getRepairItemStack();
        return repair != null && legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.itemMatches(repair, material, false) || super.getIsRepairable(toRepair, material);
    }

    /** Also in place of the class the kind of tool gives it. */
    @Override
    public void mcc$setToolClass(String toolClass, int level) {
        super.mcc$setToolClass(toolClass, level);
        this.toolClass = toolClass;
    }

    @Override
    public int getHarvestLevel(ItemStack stack, String toolClass) {
        int set = super.getHarvestLevel(stack, toolClass); // what the mod set counts before the material's
        return set == -1 && toolClass != null && toolClass.equals(this.toolClass) ? toolMaterial.getHarvestLevel() : set;
    }

    @Override
    public Set<String> getToolClasses(ItemStack stack) {
        return toolClass != null ? Set.of(toolClass) : super.getToolClasses(stack);
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public com.google.common.collect.Multimap getItemAttributeModifiers() {
        com.google.common.collect.Multimap map = super.getItemAttributeModifiers();
        map.put(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
                new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier(itemModifierUUID, "Tool modifier", mcc$toolDamage(), 0));
        return map;
    }

    @Override
    public float mcc$attackDamage() {
        return mcc$overridesApply() ? getDamageVsEntity(null, null) : mcc$toolDamage();
    }

    /** Forge 1.6.4 {@code getDamageVsEntity(target, stack)}: the damage as a float; mods override it, so the attack damage honours an override. */
    public float getDamageVsEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity target, ItemStack stack) {
        return mcc$toolDamage();
    }

    /** 1.5.2 {@code getDamageVsEntity(target)}: the tool damage as an int; mods override it, so the attack damage honours an override. */
    public int getDamageVsEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity target) {
        return (int) damageVsEntity;
    }

    private float mcc$toolDamage() {
        if (!mcc$overridesApply()) return damageVsEntity;
        int legacy = getDamageVsEntity(null);
        return legacy == (int) damageVsEntity ? damageVsEntity : legacy;
    }

    public Item.ToolMaterial getToolMaterial() {
        return toolMaterial;
    }

    /**
     * Only mods of 1.6.4 and older have {@code getDamageVsEntity} overrides that mean something; 1.7.10 never called them, so a 1.7.10 mod's
     * method of that name (a leftover) must not replace the material's damage.
     */
    private boolean mcc$overridesApply() {
        return legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass());
    }
}
