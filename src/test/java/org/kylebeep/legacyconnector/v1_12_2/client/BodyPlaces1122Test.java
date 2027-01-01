package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.ServerAddress;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.Timer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/** What the hooks of 1.12.2 coremods answer in drawn blocks, the client's timer and server addresses is used, and their changes of a mob's model arrive. */
class BodyPlaces1122Test {
    public static class Hooks {
        public static IBlockState gold(IBlockState state, BlockPos pos) {
            return pos.getY() == 5 ? Blocks.GOLD_BLOCK.getDefaultState() : state;
        }

        public static void twice(Timer timer) {
            Timer.mcc$set$elapsedTicks(timer, Timer.mcc$get$elapsedTicks(timer) * 2);
        }

        public static String other(String typed) {
            return "other.test:" + typed.length();
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @Test
    void aBlockIsDrawnAsAnother() throws Exception {
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        HookedPlace.with("1.12.2", CoremodSitesBodies1122.BLOCK_STATE, Hooks.class, "gold", "(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;)"
                + "Lnet/minecraft/block/state/IBlockState;", "", () -> {
            assertSame(net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState(), CoremodSitesBodies1122.drawnAs(stone, new net.minecraft.core.BlockPos(1, 5, 1)));
            assertSame(stone, CoremodSitesBodies1122.drawnAs(stone, new net.minecraft.core.BlockPos(1, 6, 1)));
        });
        assertSame(stone, CoremodSitesBodies1122.drawnAs(stone, new net.minecraft.core.BlockPos(1, 5, 1)));
    }

    @Test
    void theTimerRunsTheTicksTheHookLeft() throws Exception {
        HookedPlace.with("1.12.2", CoremodSitesClock1122.TIMER, Hooks.class, "twice", "(Lnet/minecraft/util/Timer;)V", "", () -> {
            assertEquals(6, CoremodSitesClock1122.ticks(3));
            assertEquals(0, CoremodSitesClock1122.ticks(0));
        });
        assertEquals(3, CoremodSitesClock1122.ticks(3));
    }

    @Test
    void anAddressIsReadAsTheHookAnswers() throws Exception {
        HookedPlace.with("1.12.2", CoremodSitesClock1122.ADDRESS, Hooks.class, "other", "(Ljava/lang/String;)Ljava/lang/String;", "", () -> {
            var address = ServerAddress.fromString("abc");
            assertEquals("other.test", address.getIP());
            assertEquals(3, address.getPort());
        });
        assertEquals("abc", ServerAddress.fromString("abc").getIP());
    }

    @Test
    void theArmourGlintsOwnColourIsTheItemGlints() {
        assertEquals(0xFF8040CC, CoremodSitesPictures1122.glintColor(0.38F, 0.19F, 0.608F), "0.38 is 0.76 of a half");
        assertEquals(0xFFFF0000, CoremodSitesPictures1122.glintColor(1, 0, 0));
    }

    @Test
    void theCoremodsWordListIsAskedForTheSearchTabOnly() {
        var tabs = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB;
        var search = tabs.get(net.minecraft.world.item.CreativeModeTabs.SEARCH);
        assertTrue(CoremodSitesPictures1122.asks(search, "stone"));
        assertFalse(CoremodSitesPictures1122.asks(search, "#stone"), "a search by tag");
        assertFalse(CoremodSitesPictures1122.asks(tabs.get(net.minecraft.world.item.CreativeModeTabs.BUILDING_BLOCKS), "stone"), "another tab");
    }

    @Test
    void onlyPicturesOfBlocksAndItemsAreSprites() {
        assertEquals("blocks/a/b", CoremodSitesPictures1122.picture("textures/blocks/a/b.png"));
        assertEquals("items/c", CoremodSitesPictures1122.picture("textures/items/c.png"));
        assertEquals(null, CoremodSitesPictures1122.picture("textures/blocks/a.png.mcmeta"));
        assertEquals(null, CoremodSitesPictures1122.picture("textures/gui/a.png"));
    }

    @Test
    void aTurnedPartArrivesAndTheOthersStay() {
        ModelRenderer legacy = new ModelRenderer(new ModelBase() {});
        ModelPart modern = new ModelPart(java.util.List.of(), java.util.Map.of());
        modern.x = 2;
        modern.yRot = 0.5F;
        CoremodSitesBodies1122.pose(new ModelPart[] {modern, modern}, new ModelRenderer[] {legacy, null});
        assertEquals(0.5F, legacy.rotateAngleY);
        legacy.rotateAngleX = 1.25F;
        legacy.rotationPointY = -3;
        CoremodSitesBodies1122.take(new ModelRenderer[] {legacy, null}, new ModelPart[] {modern, modern});
        assertEquals(1.25F, modern.xRot);
        assertEquals(0.5F, modern.yRot);
        assertEquals(2, modern.x);
        assertEquals(-3, modern.y);
    }
}
