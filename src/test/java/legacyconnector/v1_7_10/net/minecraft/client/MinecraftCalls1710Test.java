package legacyconnector.v1_7_10.net.minecraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.util.MouseHelper;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What old code is answered by the client object; the expected values are those of the old methods. */
class MinecraftCalls1710Test {
    private static final class Shown extends net.minecraft.client.Minecraft {
        Shown() {
            super(null);
        }

        @Override
        public boolean isSameThread() {
            return true;
        }
    }

    private static final class Chunks extends net.minecraft.client.multiplayer.ClientChunkCache {
        Chunks() {
            super(null, 0);
        }

        @Override
        public int getLoadedChunksCount() {
            return 25;
        }

        @Override
        public String gatherStats() {
            return "25, 25";
        }
    }

    private static final class Sections extends net.minecraft.client.renderer.LevelRenderer {
        Sections() {
            super(null, null, null, null);
        }

        @Override
        public String getSectionStatistics() {
            return "C: 3/10 (s) D: 8, pC: 000, pU: 00, aB: 00";
        }
    }

    private Shown game;
    private net.minecraft.client.Minecraft before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws Exception {
        before = net.minecraft.client.Minecraft.getInstance();
        game = Allocated.of(Shown.class);
        put(game);
    }

    @AfterEach
    void stop() throws Exception {
        put(before);
    }

    private static void put(net.minecraft.client.Minecraft value) throws Exception {
        var f = net.minecraft.client.Minecraft.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, value);
    }

    private void set(String field, Object value) throws Exception {
        Allocated.set(game, net.minecraft.client.Minecraft.class, field, value);
    }

    @Test
    void theUnicodeFontSettingIsAnswered() throws Exception {
        Options options = Allocated.of(Options.class);
        set("options", options);
        for (boolean forced : new boolean[] {true, false}) {
            Allocated.set(options, Options.class, "forceUnicodeFont", OptionInstance.createBoolean("test", forced));
            assertEquals(forced, Minecraft.getMinecraft().isUnicode());
        }
    }

    /** ChunkProviderClient.makeString: the name, then the chunks in the map and in the list. */
    @Test
    void theWorldProviderNameIsTheClientChunkStores() throws Exception {
        var level = Allocated.of(net.minecraft.client.multiplayer.ClientLevel.class);
        Allocated.set(level, net.minecraft.client.multiplayer.ClientLevel.class, "chunkSource", Allocated.of(Chunks.class));
        game.level = level;
        assertEquals("MultiplayerChunkCache: 25, 25", Minecraft.getMinecraft().getWorldProviderName());
    }

    /** "P: " particles ". T: " World.getDebugLoadedEntities(), which itself starts with "All: ". */
    @Test
    void theEntityDebugLineSaysAll() throws Exception {
        var particles = Allocated.of(net.minecraft.client.particle.ParticleEngine.class);
        Allocated.set(particles, net.minecraft.client.particle.ParticleEngine.class, "particles", new java.util.HashMap<>());
        set("particleEngine", particles);
        assertEquals("P: 0. T: All: 0", Minecraft.getMinecraft().debugInfoEntities());
    }

    /** "C: %d/%d. F: %d, O: %d, E: %d": panels cut the numbers out of it. */
    @Test
    void theChunkDebugLineHasTheOldShape() throws Exception {
        set("levelRenderer", Allocated.of(Sections.class));
        assertEquals("C: 3/10. F: 7, O: 0, E: 0", Minecraft.getMinecraft().debugInfoRenders());
    }

    @Test
    void togglingFullScreenTogglesTheWindow() throws Exception {
        set("window", Allocated.of(com.mojang.blaze3d.platform.Window.class));
        assertFalse(Minecraft.getMinecraft().isFullScreen());
        Minecraft.getMinecraft().toggleFullscreen();
        assertTrue(Minecraft.getMinecraft().isFullScreen());
        Minecraft.getMinecraft().toggleFullscreen();
        assertFalse(Minecraft.getMinecraft().isFullScreen());
    }

    /** The old method began by setting the four tick delay before the next click. */
    @Test
    void aRightClickStartsTheClickDelay() throws Exception {
        game.gameMode = Allocated.of(net.minecraft.client.multiplayer.MultiPlayerGameMode.class);
        Minecraft.getMinecraft().rightClickMouse();
        var delay = net.minecraft.client.Minecraft.class.getDeclaredField("rightClickDelay");
        delay.setAccessible(true);
        assertEquals(4, delay.getInt(game));
    }

    @Test
    void theMouseHelperAModPutsInIsTheOneRead() {
        Minecraft mc = Minecraft.getMinecraft();
        MouseHelper old = Minecraft.mcc$get$mouseHelper(mc);
        assertNotNull(old);
        MouseHelper own = new MouseHelper();
        try {
            Minecraft.mcc$set$mouseHelper(mc, own);
            assertSame(own, Minecraft.mcc$get$mouseHelper(mc));
        } finally {
            Minecraft.mcc$set$mouseHelper(mc, old);
        }
    }

    @Test
    void theGamesOwnPackIsThere() {
        var pack = Minecraft.getMinecraft().mcDefaultResourcePack;
        assertEquals("Default", pack.getPackName());
        assertEquals(java.util.Set.of("minecraft"), pack.getResourceDomains());
    }

    /** EntityRenderer's constructor makes both mouse filters; camera mods read them by name. */
    @Test
    void theRendererHasBothMouseFilters() throws Exception {
        Object renderer = Minecraft.getMinecraft().entityRenderer;
        for (String name : new String[] {"mouseFilterXAxis", "mouseFilterYAxis"}) {
            var field = renderer.getClass().getDeclaredField(name);
            field.setAccessible(true);
            assertNotNull(field.get(renderer), name);
        }
    }
}
