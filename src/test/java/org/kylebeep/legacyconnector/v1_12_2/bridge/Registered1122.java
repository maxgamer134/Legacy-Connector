package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.Item;

/** The properties that registering a legacy item gives its modern one, for tests in other packages. */
public final class Registered1122 {
    private Registered1122() {}

    public static net.minecraft.world.item.Item.Properties properties(Item legacy) {
        return ItemBridge1122.properties(legacy);
    }
}
