package legacyconnector.v1_7_10.net.minecraft;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/** What an old mod's enchanting table reads of an item that came after its game (#751). */
class LaterItems1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aLaterItemCanBeEnchanted() {
        assertTrue(ItemBridge.legacyOfVanilla(Items.CROSSBOW).getItemEnchantability() > 0);
        assertEquals(0, ItemBridge.legacyOfVanilla(Items.COPPER_INGOT).getItemEnchantability());
    }
}
