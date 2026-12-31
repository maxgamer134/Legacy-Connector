package testentries;

import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * Items, mobs and slots of mods of 1.7.10 and 1.12.2 that the layer reaches by name.
 * Each comes as a class only its package sees and as a private nested class, with public members, as mods write them (outside the layer's packages).
 */
public final class HiddenShimClasses {
    private HiddenShimClasses() {}

    public static final ModelBiped MODEL = new ModelBiped();

    static final class PackagedArmor extends ItemArmor {
        PackagedArmor() {
            super(ItemArmor.ArmorMaterial.IRON, 0, EntityEquipmentSlot.CHEST);
        }

        public boolean hasOverlay(ItemStack stack) {
            return true;
        }

        public int getColor(ItemStack stack) {
            return 0x123456;
        }

        public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
            return "hiddentest:textures/own.png";
        }

        public ModelBiped getArmorModel(EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot, ModelBiped model) {
            return MODEL;
        }
    }

    private static final class NestedArmor extends ItemArmor {
        NestedArmor() {
            super(ItemArmor.ArmorMaterial.IRON, 0, EntityEquipmentSlot.CHEST);
        }

        public boolean hasOverlay(ItemStack stack) {
            return true;
        }

        public int getColor(ItemStack stack) {
            return 0x123456;
        }

        public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
            return "hiddentest:textures/own.png";
        }

        public ModelBiped getArmorModel(EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot, ModelBiped model) {
            return MODEL;
        }
    }

    public static ItemArmor armor(boolean nested) {
        return nested ? new NestedArmor() : new PackagedArmor();
    }

    static final class PackagedMob extends EntityZombie {
        public PackagedMob(World world) {
            super(world);
        }
    }

    private static final class NestedMob extends EntityZombie {
        public NestedMob(World world) {
            super(world);
        }
    }

    public static EntityZombie mob(boolean nested, World world) {
        return nested ? new NestedMob(world) : new PackagedMob(world);
    }

    static final class PackagedPatternSlot extends legacyconnector.v1_7_10.net.minecraft.inventory.Slot {
        PackagedPatternSlot() {
            super(null, 0, 0, 0);
        }

        public boolean isPhantom() {
            return true;
        }
    }

    private static final class NestedPatternSlot extends legacyconnector.v1_7_10.net.minecraft.inventory.Slot {
        NestedPatternSlot() {
            super(null, 0, 0, 0);
        }

        public boolean isPhantom() {
            return true;
        }
    }

    public static legacyconnector.v1_7_10.net.minecraft.inventory.Slot patternSlot(boolean nested) {
        return nested ? new NestedPatternSlot() : new PackagedPatternSlot();
    }

    static final class PackagedBlockKey {
        private final legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack;

        PackagedBlockKey(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            this.stack = stack;
        }

        public legacyconnector.v1_7_10.net.minecraft.item.ItemStack asItemStack() {
            return stack;
        }
    }

    private static final class NestedBlockKey {
        private final legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack;

        NestedBlockKey(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            this.stack = stack;
        }

        public legacyconnector.v1_7_10.net.minecraft.item.ItemStack asItemStack() {
            return stack;
        }
    }

    public static Object blockKey(boolean nested, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        return nested ? new NestedBlockKey(stack) : new PackagedBlockKey(stack);
    }
}
