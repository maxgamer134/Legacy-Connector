package legacyconnector.v1_7_10.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A vanilla item asked about another item's stack answers with its own modern item. With the stack's item, a mod item whose addInformation asks
 * the vanilla one came back to itself through its adapter until the stack overflowed (#485); a server's tooltip sweep no longer reaches that.
 */
class ShellTooltip1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void aForeignStackIsNotHandedBackToItsOwnItem() {
        ItemStack foreign = new ItemStack(Items.paper);
        assertEquals(net.minecraft.world.item.Items.IRON_AXE, Items.iron_axe.mcc$shellModern(foreign).getItem());
        assertSame(foreign.mcc$modern(), Items.paper.mcc$shellModern(foreign));
    }
}
