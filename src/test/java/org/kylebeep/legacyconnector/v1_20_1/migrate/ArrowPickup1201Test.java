package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

/** An arrow asked for its item before its own constructor set it (#659) has an empty one; only a translated mod's arrow is excused. */
class ArrowPickup1201Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final ItemStack thrown = null;

    @Test
    void anItemNotSetYetIsEmpty() {
        assertSame(ItemStack.EMPTY, ArrowPickup1201.orEmpty(() -> thrown.copy()));
        assertSame(ItemStack.EMPTY, ArrowPickup1201.orEmpty(() -> null));
    }

    @Test
    void aModernArrowFailsAsBefore() {
        assertThrows(NullPointerException.class, () -> ArrowPickup1201.early(ArrowPickup1201Test.class, () -> thrown.copy()));
    }
}
