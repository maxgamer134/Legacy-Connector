package legacyconnector.v1_7_10.net.minecraft.item;

public enum EnumAction {
    none, eat, drink, block, bow;

    public net.minecraft.world.item.ItemUseAnimation mcc$modern() {
        if (ordinal() > bow.ordinal()) return net.minecraft.world.item.ItemUseAnimation.NONE; // an added constant: a switch map made before it was added is too short for it
        return switch (this) {
            case none -> net.minecraft.world.item.ItemUseAnimation.NONE;
            case eat -> net.minecraft.world.item.ItemUseAnimation.EAT;
            case drink -> net.minecraft.world.item.ItemUseAnimation.DRINK;
            case block -> net.minecraft.world.item.ItemUseAnimation.BLOCK;
            case bow -> net.minecraft.world.item.ItemUseAnimation.BOW;
        };
    }
}
