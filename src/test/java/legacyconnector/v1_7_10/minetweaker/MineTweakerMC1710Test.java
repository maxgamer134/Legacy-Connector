package legacyconnector.v1_7_10.minetweaker;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC;
import legacyconnector.v1_7_10.minetweaker.api.player.IPlayer;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What add-ons ask of MineTweaker 3's conversions; the player of a real command needs a running server. */
class MineTweakerMC1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theBlockOfAnItem() {
        assertSame(Blocks.stone, MineTweakerMC.getBlock(MineTweakerMC.getIItemStack(new ItemStack(Blocks.stone, 1, 0))));
        Block none = MineTweakerMC.getBlock(MineTweakerMC.getIItemStack(new ItemStack(Items.stick, 1, 0)));
        assertSame(Blocks.air, none, "an item that places nothing gives air");
        assertThrows(NullPointerException.class, () -> MineTweakerMC.getBlock(null));
    }

    @Test
    void onlyThePlayersOfTheGameHaveOne() {
        assertNull(MineTweakerMC.getPlayer(null));
        IPlayer foreign = (IPlayer) java.lang.reflect.Proxy.newProxyInstance(IPlayer.class.getClassLoader(), new Class<?>[] {IPlayer.class}, (p, m, a) -> m.getName().equals("toString") ? "foreign" : null);
        assertThrows(ClassCastException.class, () -> MineTweakerMC.getPlayer(foreign));
    }
}
