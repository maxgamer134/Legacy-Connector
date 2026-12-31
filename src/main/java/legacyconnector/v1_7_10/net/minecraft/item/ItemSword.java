package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Vanilla 1.7.10 sword: 4 + material damage, fast on cobwebs and plants, blocks on right click. */
public class ItemSword extends Item {
    /** Not final: mods assign the damage from their own constructors (RotaryCraft's bedrock sword). */
    public float field_150934_a;
    public Item.ToolMaterial repairMaterial;

    public ItemSword(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        this.repairMaterial = ItemTool.mcc$materialOf(info);
        this.field_150934_a = 4.0F + repairMaterial.getDamageVsEntity();
    }

    public ItemSword(Item.ToolMaterial material) {
        this.repairMaterial = material == null ? Item.ToolMaterial.WOOD : material;
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabCombat);
        this.maxStackSize = 1;
        this.setMaxDamage(repairMaterial.getMaxUses());
        this.field_150934_a = 4.0F + repairMaterial.getDamageVsEntity();
    }

    public float func_150931_i() {
        return repairMaterial.getDamageVsEntity();
    }

    @Override
    public float getStrVsBlock(ItemStack stack, Block block) {
        if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.web) return 15.0F;
        Material m = block.getMaterial();
        return m != Material.plants && m != Material.vine && m != Material.coral && m != Material.leaves && m != Material.gourd ? 1.0F : 1.5F;
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        stack.damageItem(1, attacker);
        return true;
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z, EntityLivingBase entity) {
        if (block.getBlockHardness(world, x, y, z) != 0.0D) stack.damageItem(2, entity);
        return true;
    }

    @Override
    public boolean isFull3D() {
        return true;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.block;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        return stack;
    }

    @Override
    public boolean canItemHarvestBlock(Block block) {
        return block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.web;
    }

    @Override
    public int getItemEnchantability() {
        return repairMaterial.getEnchantability();
    }

    public String getToolMaterialName() {
        return repairMaterial.toString();
    }

    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack material) {
        ItemStack repair = repairMaterial.getRepairItemStack();
        return repair != null && legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.itemMatches(repair, material, false) || super.getIsRepairable(toRepair, material);
    }

    /** Vanilla 1.7.10 adds the weapon damage here; mods call super and add to it, or replace it (ProjectE). */
    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public com.google.common.collect.Multimap getItemAttributeModifiers() {
        com.google.common.collect.Multimap map = super.getItemAttributeModifiers();
        map.put(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
                new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier(itemModifierUUID, "Weapon modifier", mcc$weaponDamage(), 0));
        return map;
    }

    @Override
    public float mcc$attackDamage() {
        return mcc$overridesApply() ? getDamageVsEntity(null, null) : mcc$weaponDamage();
    }

    /** Forge 1.6.4 {@code getDamageVsEntity(target, stack)}: the damage as a float; mods override it, so the attack damage honours an override. */
    public float getDamageVsEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity target, ItemStack stack) {
        return mcc$weaponDamage();
    }

    /** 1.5.2 {@code getDamageVsEntity(target)}: the weapon damage as an int; mods override it, so the attack damage honours an override. */
    public int getDamageVsEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity target) {
        return (int) field_150934_a;
    }

    private float mcc$weaponDamage() {
        if (!mcc$overridesApply()) return field_150934_a;
        int legacy = getDamageVsEntity(null);
        return legacy == (int) field_150934_a ? field_150934_a : legacy;
    }

    /**
     * Only mods of 1.6.4 and older have {@code getDamageVsEntity} overrides that mean something; 1.7.10 never called them, so a 1.7.10 mod's
     * method of that name (a leftover) must not replace the material's damage.
     */
    private boolean mcc$overridesApply() {
        return legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass());
    }
}
