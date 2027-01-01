package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.init.SoundEvents;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;

/** Armour: the material gives its protection per slot. */
public class ItemArmor extends Item {
    /** The hits armour of durability factor 1 takes, by the slot's index (boots to helmet); mods read and change it. */
    private static final int[] MAX_DAMAGE_ARRAY = {13, 15, 16, 11};

    public final EntityEquipmentSlot armorType;
    public final int damageReduceAmount;
    public final float toughness;
    public final int renderIndex;
    private final ArmorMaterial material;

    public ItemArmor(ArmorMaterial material, int renderIndex, EntityEquipmentSlot equipmentSlot) {
        this.material = material;
        this.armorType = equipmentSlot;
        this.renderIndex = renderIndex;
        this.damageReduceAmount = material.getDamageReductionAmount(equipmentSlot);
        this.toughness = material.getToughness();
        setMaxDamage(material.getDurability(equipmentSlot));
        this.maxStackSize = 1;
        legacyconnector.v1_12_2.net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.putObject(this, DISPENSER_BEHAVIOR);
        // 1.12 put it in this tab unless the mod chose another
        setCreativeTab(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.COMBAT);
    }

    /** Dispensers put armour on the entity in front of them (or drop it when there is none). */
    public static final legacyconnector.v1_12_2.net.minecraft.dispenser.IBehaviorDispenseItem DISPENSER_BEHAVIOR =
            new legacyconnector.v1_12_2.net.minecraft.dispenser.BehaviorDefaultDispenseItem() {
                @Override
                protected ItemStack dispenseStack(legacyconnector.v1_12_2.net.minecraft.dispenser.IBlockSource source, ItemStack stack) {
                    ItemStack rest = dispenseArmor(source, stack);
                    return rest.isEmpty() ? super.dispenseStack(source, stack) : rest;
                }
            };

    /** Equips one of the stack on the living entity in front of the dispenser that can wear it; EMPTY when there is none. */
    public static ItemStack dispenseArmor(legacyconnector.v1_12_2.net.minecraft.dispenser.IBlockSource blockSource, ItemStack stack) {
        var source = org.kylebeep.legacyconnector.v1_12_2.bridge.Dispensers1122.modernSource(blockSource);
        if (source == null || stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        if (!net.minecraft.world.item.ArmorItem.dispenseArmor(source, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack))) {
            return ItemStack.EMPTY;
        }
        stack.shrink(1);
        return stack;
    }

    public ArmorMaterial getArmorMaterial() {
        return material;
    }

    public EntityEquipmentSlot getEquipmentSlot() {
        return armorType;
    }

    public int getItemEnchantability() {
        return material.getEnchantability();
    }

    /** Armour tiers (an enum in 1.12.2; a class here so mods can add their own through EnumHelper). */
    public enum ArmorMaterial {
        LEATHER("leather", 5, new int[] {1, 2, 3, 1}, 15, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0.0F),
        CHAIN("chainmail", 15, new int[] {1, 4, 5, 2}, 12, SoundEvents.ITEM_ARMOR_EQUIP_CHAIN, 0.0F),
        IRON("iron", 15, new int[] {2, 5, 6, 2}, 9, SoundEvents.ITEM_ARMOR_EQUIP_IRON, 0.0F),
        GOLD("gold", 7, new int[] {1, 3, 5, 2}, 25, SoundEvents.ITEM_ARMOR_EQUIP_GOLD, 0.0F),
        DIAMOND("diamond", 33, new int[] {3, 6, 8, 3}, 10, SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND, 2.0F);

        private final String name;
        private final int maxDamageFactor;
        private final int[] damageReductionAmountArray;
        private final int enchantability;
        private final SoundEvent soundEvent;
        private final float toughness;
        private ItemStack repairMaterial = ItemStack.EMPTY;

        /** {@code name}: the texture name ({@link #getName}); the constant has its own ({@code LEATHER}, or what EnumHelper was given). */
        ArmorMaterial(String name, int maxDamageFactor, int[] damageReductionAmountArray, int enchantability, SoundEvent soundEvent, float toughness) {
            this.name = name;
            this.maxDamageFactor = maxDamageFactor;
            this.damageReductionAmountArray = damageReductionAmountArray;
            this.enchantability = enchantability;
            this.soundEvent = soundEvent;
            this.toughness = toughness;
        }

        public int getDurability(EntityEquipmentSlot slot) {
            return MAX_DAMAGE_ARRAY[slot.getIndex()] * maxDamageFactor;
        }

        public int getDamageReductionAmount(EntityEquipmentSlot slot) {
            return damageReductionAmountArray[slot.getIndex()];
        }

        public int getEnchantability() {
            return enchantability;
        }

        public SoundEvent getSoundEvent() {
            return soundEvent;
        }

        /** The repair item of Minecraft 1.9 to 1.10 mods, which set this field instead of calling {@code setRepairItem}. */
        public Item customCraftingMaterial;

        /** The game's own tiers name their material here, a mod's tier what it was given (or null). */
        public Item getRepairItem() {
            return switch (name()) {
                case "LEATHER" -> legacyconnector.v1_12_2.net.minecraft.init.Items.LEATHER;
                case "CHAIN", "IRON" -> legacyconnector.v1_12_2.net.minecraft.init.Items.IRON_INGOT;
                case "GOLD" -> legacyconnector.v1_12_2.net.minecraft.init.Items.GOLD_INGOT;
                case "DIAMOND" -> legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND;
                default -> customCraftingMaterial;
            };
        }

        public ArmorMaterial setRepairItem(ItemStack stack) {
            this.repairMaterial = stack;
            return this;
        }

        public ItemStack getRepairItemStack() {
            if (!repairMaterial.isEmpty()) return repairMaterial;
            Item own = getRepairItem();
            return own == null ? ItemStack.EMPTY : new ItemStack(own, 1, customCraftingMaterial == null ? 32767 : 0);
        }

        public String getName() {
            return name;
        }

        public float getToughness() {
            return toughness;
        }
    }

    // ------------------------------------------------------------------ leather colour, attribute modifiers, repair

    private static final java.util.UUID[] ARMOR_MODIFIERS = {java.util.UUID.fromString("845DB27C-C624-495F-8C9F-6020A9A58B6B"),
            java.util.UUID.fromString("D8499B04-0E66-4726-AB29-64469D734E0D"), java.util.UUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"),
            java.util.UUID.fromString("2AD3F246-FEE1-4E67-B886-69FD380BB150")};

    /** Whether the stack is drawn with an undyed overlay (leather, or any armour with a colour). */
    public boolean hasOverlay(ItemStack stack) {
        return material == ArmorMaterial.LEATHER || getColor(stack) != 0x00FFFFFF;
    }

    public boolean hasColor(ItemStack stack) {
        if (material != ArmorMaterial.LEATHER) return false;
        var display = stack.getSubCompound("display");
        return display != null && display.hasKey("color", 3);
    }

    /** The dyed colour of leather armour (display.color, else leather brown); white for other materials. */
    public int getColor(ItemStack stack) {
        if (material != ArmorMaterial.LEATHER) return 16777215;
        var display = stack.getSubCompound("display");
        return display != null && display.hasKey("color", 3) ? display.getInteger("color") : 10511680;
    }

    /** 1.8: the first layer of the icon has the armour's colour, the one over it none. Asked for the items of 1.8 mods only (Colors1122). */
    @Override
    public int getColorFromItemStack(ItemStack stack, int renderPass) {
        int color = renderPass > 0 ? -1 : getColor(stack);
        return color < 0 ? 16777215 : color;
    }

    public void removeColor(ItemStack stack) {
        if (material != ArmorMaterial.LEATHER) return;
        var display = stack.getSubCompound("display");
        if (display != null && display.hasKey("color")) display.removeTag("color");
    }

    public void setColor(ItemStack stack, int color) {
        if (material != ArmorMaterial.LEATHER) throw new UnsupportedOperationException("Can't dye non-leather!");
        stack.getOrCreateSubCompound("display").setInteger("color", color);
    }

    /** Armour points and toughness while worn in its own slot. */
    @Override
    public com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> getItemAttributeModifiers(
            EntityEquipmentSlot equipmentSlot) {
        com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> multimap = super.getItemAttributeModifiers(equipmentSlot);
        if (equipmentSlot == armorType) {
            multimap.put("generic.armor", new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(ARMOR_MODIFIERS[equipmentSlot.getIndex()],
                    "Armor modifier", damageReduceAmount, 0));
            multimap.put("generic.armorToughness", new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier(ARMOR_MODIFIERS[equipmentSlot.getIndex()],
                    "Armor toughness", toughness, 0));
        }
        return multimap;
    }

    /** Repaired in an anvil by the material's repair item (ore dictionary match), as in Forge. */
    @Override
    public boolean getIsRepairable(ItemStack toRepair, ItemStack repair) {
        ItemStack mat = material.getRepairItemStack();
        if (mcc$repairs(mat, repair)) return true;
        return super.getIsRepairable(toRepair, repair);
    }

    /** The empty-slot outline sprites of the four armour slots (feet, legs, chest, head). */
    public static final String[] EMPTY_SLOT_NAMES = {"minecraft:items/empty_armor_slot_boots", "minecraft:items/empty_armor_slot_leggings",
            "minecraft:items/empty_armor_slot_chestplate", "minecraft:items/empty_armor_slot_helmet"};

    /** A click puts it on when its slot is empty; there is no swapping. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.ActionResult<ItemStack> onItemRightClick(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return mcc$putOn(player, hand);
    }

    /** What a click with armour or elytra does. */
    static legacyconnector.v1_12_2.net.minecraft.util.ActionResult<ItemStack> mcc$putOn(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        var slot = legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.getSlotForItemStack(held);
        if (!player.getItemStackFromSlot(slot).isEmpty()) return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL, held);
        player.setItemStackToSlot(slot, held.copy());
        held.setCount(0);
        return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS, held);
    }
}
