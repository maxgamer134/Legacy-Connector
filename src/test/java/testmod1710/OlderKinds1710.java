package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.BlockDirt;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFlower;
import legacyconnector.v1_7_10.net.minecraft.block.BlockLog;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSand;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSapling;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSilverfish;
import legacyconnector.v1_7_10.net.minecraft.block.BlockWood;
import legacyconnector.v1_7_10.net.minecraft.block.BlockWoodSlab;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemHoe;

/** A mod's blocks and items that take what the game's class gives them; the test loads them as mods of several versions. */
public final class OlderKinds1710 {
    private OlderKinds1710() {}

    public static final class Sand extends BlockSand {}

    public static final class Flower extends BlockFlower {
        public Flower() {
            super(Material.plants);
        }
    }

    public static final class Dirt extends BlockDirt {}

    public static final class Wood extends BlockWood {}

    public static final class WoodSlab extends BlockWoodSlab {
        public WoodSlab() {
            super(false);
        }
    }

    public static final class Sapling extends BlockSapling {}

    public static final class Silverfish extends BlockSilverfish {}

    public static final class Log extends BlockLog {}

    public static final class Hoe extends ItemHoe {
        public Hoe() {
            super(Item.ToolMaterial.IRON);
        }
    }

    public static final class Helmet extends ItemArmor {
        public Helmet() {
            super(ItemArmor.ArmorMaterial.IRON, 0, 0);
        }
    }

    public abstract static class Animal extends EntityAgeable {
        private Animal() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        /** Sets the size, then makes it a child. */
        public final void grow(boolean child) {
            setSize(2.0F, 4.0F);
            setScaleForAge(child);
        }
    }

    public static final class Goat extends Animal {
        private Goat() {}

        @Override
        public EntityAgeable createChild(EntityAgeable other) {
            return null;
        }
    }
}
