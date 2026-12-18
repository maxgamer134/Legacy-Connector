package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** ItemColors.register of translated 1.20.1 code: tints become opaque, a null handler means "no tint" as before. */
class ClientCompatItemColorTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        // as DeferredEnchantment1201Test: the dist is set before any Minecraft class loads, and an empty mod list lets the feature flags load
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null)
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aNullHandlerAnswersNoTint() {
        ItemColors colors = new ItemColors();
        ClientCompat.registerItemColor(colors, null, Items.STONE);
        assertEquals(-1, colors.getColor(new ItemStack(Items.STONE), 0));
    }

    @Test
    void aHandlersTintBecomesOpaque() {
        ItemColors colors = new ItemColors();
        ClientCompat.registerItemColor(colors, (stack, tint) -> 0x123456, Items.STONE);
        assertEquals(0xFF123456, colors.getColor(new ItemStack(Items.STONE), 0));
    }
}
