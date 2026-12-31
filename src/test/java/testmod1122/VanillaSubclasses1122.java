package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.block.BlockCrops;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_12_2.net.minecraft.item.ItemAppleGold;
import legacyconnector.v1_12_2.net.minecraft.item.ItemDye;
import legacyconnector.v1_12_2.net.minecraft.item.ItemEnchantedBook;
import legacyconnector.v1_12_2.net.minecraft.item.ItemFishFood;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A mod's subclasses of vanilla classes that override nothing that is under test. */
public final class VanillaSubclasses1122 {
    private VanillaSubclasses1122() {}

    public static class Fish extends ItemFishFood {
        public Fish(boolean cooked) {
            super(cooked);
            setTranslationKey("trout");
        }
    }

    public static class Dye extends ItemDye {
        public Dye() {
            setTranslationKey("tint");
        }
    }

    public static class Book extends ItemEnchantedBook {
        public Book() {
            setTranslationKey("tome");
        }
    }

    public static class Apple extends ItemAppleGold {
        public Apple() {
            super(4, 1.2F, false);
            setTranslationKey("pear");
        }
    }

    /** A crop that is ripe at three. */
    public static class ShortCrop extends BlockCrops {
        @Override
        public int getMaxAge() {
            return 3;
        }
    }

    public static class Orb extends EntityXPOrb {
        public Orb(World world) {
            super(world);
        }
    }
}
