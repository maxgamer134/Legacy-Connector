package legacyconnector.v1_20_1.net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The order of the tool tiers a server's data pack gives reaches its clients, as over Forge's {@code forge:tier_sorting}. */
class TierOrderSyncTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void ownOrder() {
        TierSortingRegistry.sort(null);
    }

    private static TierOrderSync.Order sent(TierOrderSync.Order order) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        TierOrderSync.Order.CODEC.encode(buf, order);
        TierOrderSync.Order got = TierOrderSync.Order.CODEC.decode(buf);
        assertEquals(0, buf.readableBytes());
        return got;
    }

    @Test
    void theClientFollowsTheServersOrderUntilItLeaves() {
        TierSortingRegistry.sort(null);
        List<Tier> own = TierSortingRegistry.getSortedTiers();
        List<Tier> reversed = new ArrayList<>(own);
        Collections.reverse(reversed);
        TierOrderSync.Order order = sent(new TierOrderSync.Order(reversed.stream().map(TierSortingRegistry::getName).toList()));
        TierSortingRegistry.follow(order.tiers());
        assertEquals(reversed, TierSortingRegistry.getSortedTiers());
        assertEquals(order, TierOrderSync.current());
        assertFalse(TierSortingRegistry.getTiersLowerThan(Tiers.STONE).contains(Tiers.WOOD));
        // the next server says nothing (LoggingIn): the client's own order again
        TierSortingRegistry.sort(null);
        assertEquals(own, TierSortingRegistry.getSortedTiers());
    }

    @Test
    void aTierOnlyTheServerHasIsLeftOut() {
        TierSortingRegistry.follow(List.of(ResourceLocation.parse("wood"), ResourceLocation.parse("elsewhere:tier"), ResourceLocation.parse("iron")));
        assertEquals(List.of(Tiers.WOOD, Tiers.IRON), TierSortingRegistry.getSortedTiers());
    }
}
