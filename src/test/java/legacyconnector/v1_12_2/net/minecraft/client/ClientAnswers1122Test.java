package legacyconnector.v1_12_2.net.minecraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.util.SearchTree;
import legacyconnector.v1_12_2.net.minecraft.client.util.SearchTreeManager;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.MouseFilter;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.LanguageMap;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** Answers of 1.12.2's client classes, as read from the bytecode of the game with Forge's patches. */
class ClientAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void aSearchTreeIsThereOnceItWasRegistered() {
        var manager = new SearchTreeManager();
        assertNull(manager.get(SearchTreeManager.ITEMS));
        assertNull(manager.get(SearchTreeManager.RECIPES));
        var names = new String[] {"red apple"};
        var tree = new SearchTree<ItemStack>(stack -> List.of(names[0]), stack -> List.of(new ResourceLocation("minecraft", "apple")));
        var apple = new ItemStack(Items.APPLE);
        tree.add(apple);
        tree.recalculate();
        manager.register(SearchTreeManager.ITEMS, tree);
        assertSame(tree, manager.get(SearchTreeManager.ITEMS));
        assertEquals(List.of(apple), manager.get(SearchTreeManager.ITEMS).search("apple"));
        names[0] = "roter apfel";
        manager.onResourceManagerReload(null);
        assertEquals(List.of(apple), manager.get(SearchTreeManager.ITEMS).search("apfel"), "a new language gives new names");
    }

    @Test
    void whatTheClientsFontCannotWriteIsLeftOut() {
        String text = "\u00a7cRed\u00a7r \u4e2d\u20ac!~\u00e9";
        assertEquals("Red !~\u00e9", FMLCommonHandler.instance().stripSpecialChars(text));
    }

    @Test
    void anySortOfHorseIsRiddenUntamedToo() throws ReflectiveOperationException {
        var controller = Allocated.of(PlayerControllerMP.class);
        try (var game = new RunningGame()) {
            assertFalse(controller.isRidingHorse());
            var player = Allocated.of(net.minecraft.client.player.LocalPlayer.class);
            game.minecraft.player = player;
            assertFalse(controller.isRidingHorse());
            Allocated.set(player, Entity.class, "vehicle", Allocated.of(net.minecraft.world.entity.animal.Pig.class));
            assertFalse(controller.isRidingHorse());
            Allocated.set(player, Entity.class, "vehicle", Allocated.of(net.minecraft.world.entity.animal.horse.Llama.class));
            assertTrue(controller.isRidingHorse());
        }
    }

    @Test
    void theMouseIsSmoothed() {
        var filter = new MouseFilter();
        assertEquals(2.5F, filter.smooth(10.0F, 0.5F)); // 5 asked for, half of it at first
        assertEquals(3.125F, filter.smooth(0.0F, 0.5F)); // (10 - 2.5) / 2 = 3.75, from 2.5 half the way
        filter.reset();
        assertEquals(-2.5F, filter.smooth(-10.0F, 0.5F));
    }

    @Test
    void aModAddsLinesToTheLanguage() {
        LanguageMap.inject(new ByteArrayInputStream("answers.test.line=Read %s\n#answers.test.note=no\n".getBytes(StandardCharsets.UTF_8)));
        assertEquals("Read me", legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocalFormatted("answers.test.line", "me"));
        assertFalse(legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.canTranslate("#answers.test.note"));
    }

    @Test
    void aNewCompiledChunkHasNoLayers() {
        var chunk = new CompiledChunk();
        assertTrue(chunk.isEmpty());
        assertTrue(chunk.isLayerEmpty(BlockRenderLayer.CUTOUT));
        assertFalse(chunk.isLayerStarted(BlockRenderLayer.CUTOUT));
        chunk.setLayerStarted(BlockRenderLayer.CUTOUT);
        assertTrue(chunk.isLayerStarted(BlockRenderLayer.CUTOUT));
        assertFalse(chunk.isLayerStarted(BlockRenderLayer.SOLID));
        assertTrue(chunk.isLayerEmpty(BlockRenderLayer.CUTOUT), "started is not used");
    }

    @Test
    void aSoundByNameKeepsItsName() {
        var packet = new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomSound("testmod:horn", SoundCategory.BLOCKS, 1.5D, 64.0D, -2.25D, 0.5F, 2.0F);
        assertEquals("testmod:horn", packet.getSoundName());
        assertEquals(SoundCategory.BLOCKS, packet.getCategory());
        assertEquals(1.5D, packet.getX());
        assertEquals(0.5F, packet.getVolume());
        assertEquals(2.0F, packet.getPitch());
    }

    @Test
    void aHandshakeSpeaks1122() {
        var state = legacyconnector.v1_12_2.net.minecraft.network.EnumConnectionState.LOGIN;
        var plain = new legacyconnector.v1_12_2.net.minecraft.network.handshake.client.C00Handshake("host", 1, state);
        assertEquals(340, plain.getProtocolVersion());
        assertSame(state, plain.getRequestedState());
        assertFalse(plain.hasFMLMarker());
        assertTrue(new legacyconnector.v1_12_2.net.minecraft.network.handshake.client.C00Handshake("host", 1, state, true).hasFMLMarker());
    }

    @Test
    void theSnooperIsOnByDefault() throws ReflectiveOperationException {
        var settings = legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings.class.getDeclaredField("snooperEnabled");
        assertNotNull(settings);
        assertTrue(settings.getBoolean(new legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings()));
    }
}
