package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.DefaultArtifactVersion;
import legacyconnector.v1_7_10.net.minecraft.client.LoadingScreenRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.model.TextureOffset;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.IconFlipped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.ITextureObject;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.SkinManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.input.ReplacedKeys.Presses;
import org.kylebeep.legacyconnector.core.input.WheelTurns;

/** Objects a mod puts in a 1.7.10 field or map, or hands to the game, that were asked anew each time. */
class OldAnswers1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void everyMobOfTheGameWithARendererHasItsTypes() throws Exception {
        var classes = RenderManager.class.getDeclaredField("VANILLA");
        classes.setAccessible(true);
        List<String> without = new ArrayList<>();
        for (Object cls : ((Map<?, ?>) classes.get(null)).keySet()) if (VanillaOverrides1710.types((Class<?>) cls).isEmpty()) without.add(((Class<?>) cls).getSimpleName());
        // thrown and hanging things whose class was one for many kinds; EntityPlayer is drawn by the player renderer's own way
        without.removeAll(List.of("EntityPlayer", "EntityLivingBase", "EntityLiving", "Entity"));
        assertEquals(List.of(), without);
        assertEquals(Set.of(EntityType.ZOMBIE, EntityType.ZOMBIE_VILLAGER), VanillaOverrides1710.types(EntityZombie.class));
    }

    @Test
    void onlyTheRenderersOfThoseTypesAreReplaced() throws Exception {
        var zombie = Allocated.of(net.minecraft.client.renderer.entity.ZombieRenderer.class);
        var pig = Allocated.of(net.minecraft.client.renderer.entity.PigRenderer.class);
        var wrapped = Allocated.of(net.minecraft.client.renderer.entity.CowRenderer.class);
        Map<EntityType<?>, net.minecraft.client.renderer.entity.EntityRenderer<?>> now = Map.of(EntityType.ZOMBIE, zombie, EntityType.PIG, pig);
        var next = VanillaOverrides1710.wrapped(now, List.of(EntityZombie.class), r -> {
            assertSame(zombie, r);
            return wrapped;
        });
        assertEquals(Map.of(EntityType.ZOMBIE, wrapped, EntityType.PIG, pig), next);
        assertNull(VanillaOverrides1710.wrapped(now, List.of(), r -> wrapped));
    }

    @Test
    void modsHearOfTheWheelAfterTheHotbarTurned() {
        List<String> order = new ArrayList<>();
        WheelTurns.around(() -> {
            WheelTurns.after(() -> order.add("told"));
            order.add("turned");
        });
        WheelTurns.after(() -> order.add("at once"));
        assertEquals(List.of("turned", "told", "at once"), order);
        assertThrows(IllegalStateException.class, () -> WheelTurns.around(() -> {
            throw new IllegalStateException();
        }));
    }

    @Test
    void aModsLoadingScreenHearsOfANewWorld() {
        List<String> told = new ArrayList<>();
        LoadingScreens1710.tell(new LoadingScreenRenderer(null) {
            @Override
            public void resetProgressAndMessage(String message) {
                told.add("title '" + message + "'");
            }

            @Override
            public void resetProgresAndWorkingMessage(String message) {
                told.add("line '" + message + "'");
            }
        });
        assertEquals(List.of("title ''", "line ''"), told);
        LoadingScreens1710.tell(null);
    }

    static class Toggled extends KeyBinding {
        boolean down;
        int presses;

        Toggled(String name) {
            super(name, 0, "key.categories.misc");
        }

        @Override
        public boolean getIsKeyPressed() {
            return down;
        }

        @Override
        public boolean isPressed() {
            return presses-- > 0;
        }
    }

    @Test
    void theGameAsksTheBindingAModPutInTheField() {
        var own = new KeyMapping("key.test.sneak1710", 0, "key.categories.misc");
        var mods = new Toggled("key.test.toggled1710");
        mods.down = true;
        ReplacedKeys1710.ask(mods, own, Presses.NONE, true);
        assertTrue(own.isDown());
        mods.down = false;
        mods.presses = 2;
        ReplacedKeys1710.ask(mods, own, Presses.ALL, true);
        assertFalse(own.isDown());
        assertTrue(own.consumeClick() && own.consumeClick());
        assertFalse(own.consumeClick());
        mods.presses = 2;
        ReplacedKeys1710.ask(mods, own, Presses.ONCE, true);
        assertTrue(own.consumeClick());
        assertFalse(own.consumeClick());
        mods.down = true;
        ReplacedKeys1710.ask(mods, own, Presses.NONE, true);
        var games = new KeyBinding(own);
        ReplacedKeys1710.ask(games, own, Presses.ALL, true);
        assertFalse(own.isDown(), "the mod gave the key back while its own binding held it");
        own.setDown(true);
        ReplacedKeys1710.ask(games, own, Presses.ALL, true);
        assertTrue(own.isDown(), "the game's own binding changes nothing");
    }

    @Test
    void aFlippedIconKeepsItsUpperEdge() {
        var icon = new IconFlipped(new TextureAtlasSprite("lctest:flip") {
            @Override
            public float getMinV() {
                return 0.25F;
            }

            @Override
            public float getMaxV() {
                return 0.75F;
            }
        }, false, true);
        assertEquals(0.25F, icon.getMinV());
        assertEquals(0.25F, icon.getMaxV());
    }

    @Test
    void aDependencyOnAnyVersionIsItsNameAlone() {
        assertEquals("othermod", new DefaultArtifactVersion("othermod", true).toString());
        assertEquals("othermod@1.2", new DefaultArtifactVersion("othermod", "1.2").toString());
    }

    @Test
    void aModelNamesThePlacesOfItsBoxesItself() {
        var model = new ModelBase() {
            @Override
            public TextureOffset getTextureOffset(String name) {
                return name.equals("body.a") ? new TextureOffset(12, 34) : null;
            }
        };
        var part = new ModelRenderer(model, "body");
        part.addBox("a", 0, 0, 0, 1, 1, 1);
        var at = new ModelRenderer(model, "body").addBox("b", 0, 0, 0, 1, 1, 1);
        assertEquals(12, Allocated1710.x(part));
        assertEquals(0, Allocated1710.x(at));
    }

    /** The place the next box is read from. */
    private static final class Allocated1710 {
        static int x(ModelRenderer part) {
            try {
                var f = ModelRenderer.class.getDeclaredField("textureOffsetX");
                f.setAccessible(true);
                return f.getInt(part);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    public static class Spark extends EntityFX {
        Spark() {
            super(null, 0, 0, 0);
        }

        @Override
        public int getFXLayer() {
            throw new IllegalStateException("layer");
        }
    }

    @Test
    void aParticleIsAskedForItsLayer() throws Exception {
        var spark = Allocated.of(Spark.class);
        assertThrows(IllegalStateException.class, () -> spark.setParticleIcon(null));
        assertThrows(IllegalStateException.class, () -> spark.setParticleTextureIndex(3));
    }

    @Test
    void aSavedDrawSaysWhatItHolds() {
        var tessellator = Tessellator.mcc$get$instance();
        tessellator.startDrawingQuads();
        try {
            for (int i = 0; i < 4; i++) tessellator.addVertex(i, 0, 0);
            var state = tessellator.getVertexState(0, 0, 0);
            assertFalse(state.getHasTexture() || state.getHasBrightness() || state.getHasNormals());
            tessellator.setNormal(0, 1, 0);
            tessellator.setTextureUV(0, 0);
            tessellator.setBrightness(240);
            state = tessellator.getVertexState(0, 0, 0);
            assertTrue(state.getHasTexture() && state.getHasBrightness() && state.getHasNormals());
        } finally {
            tessellator.reset();
        }
    }

    @Test
    void aSkinIsNamedByTheEndOfItsAddress() {
        var loaded = new TextureManager() {
            @Override
            public ITextureObject getTexture(ResourceLocation location) {
                return (ITextureObject) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ITextureObject.class}, (p, m, a) -> null);
            }
        };
        var skins = new SkinManager(loaded, new java.io.File("skins"), null);
        var texture = new com.mojang.authlib.minecraft.MinecraftProfileTexture("somewhere/abc.png", Map.of());
        assertEquals("skins/abc", skins.loadSkin(texture, com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.SKIN).getResourcePath());
    }

    /** Turns its picture green. */
    static class Green extends TextureAtlasSprite {
        Green(String name) {
            super(name);
        }

        @Override
        public void loadSprite(BufferedImage[] images, AnimationMetadataSection animation, boolean anisotropic) {
            for (int x = 0; x < images[0].getWidth(); x++) for (int y = 0; y < images[0].getHeight(); y++) images[0].setRGB(x, y, 0xFF00FF00);
            super.loadSprite(images, animation, anisotropic);
        }
    }

    /** Notes what the stitching asks of it. */
    static class Noting extends TextureAtlasSprite {
        final List<String> asked = new java.util.ArrayList<>();

        Noting(String name) {
            super(name);
        }

        @Override
        public void loadSprite(BufferedImage[] images, AnimationMetadataSection animation, boolean anisotropic) {
            asked.add("load " + images[0].getWidth());
            super.loadSprite(images, animation, anisotropic);
        }

        @Override
        public void generateMipmaps(int levels) {
            asked.add("smaller " + levels);
            super.generateMipmaps(levels);
        }

        @Override
        public void initSprite(int sheetWidth, int sheetHeight, int x, int y, boolean turned) {
            asked.add("place " + sheetWidth + " " + sheetHeight + " " + x + " " + y);
            super.initSprite(sheetWidth, sheetHeight, x, y, turned);
        }
    }

    /** 1.7.10 did this between the two events of the stitching; the picture has 2 by 2 pixels, so one smaller one is all there can be. */
    @Test
    void anIconsClassIsAskedForEveryStepOnce() {
        var map = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(1, "textures/items");
        var icon = new Noting("lctest:noting");
        assertTrue(map.setTextureEntry("lctest:noting", icon));
        LegacySprites.askOwn(map, "textures/items", 4, new OwnSpriteTicks1710Test.Files());
        assertEquals(List.of("load 2", "smaller 1", "place 2 2 0 0"), icon.asked);
        assertEquals(2, icon.getFrameTextureData(0).length);
        assertEquals(Map.of(), map.mcc$made, "an unchanged picture stays the resource packs'");
        LegacySprites.bake(map, false, new HashMap<>());
        assertEquals(3, icon.asked.size(), "not again when the pack is built");
    }

    static class Plain extends TextureAtlasSprite {
        Plain(String name) {
            super(name);
        }
    }

    @Test
    void anIconsClassMayRepaintTheFileItIsGiven() throws Exception {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var green = new Green("lctest:green");
        LegacySprites.ownPicture(green, "lctest", "green", "textures/items", 0, new OwnSpriteTicks1710Test.Files(), out);
        String id = green.mcc$modernName();
        String file = "assets/" + id.replaceFirst(":", "/textures/") + ".png";
        assertEquals(Set.of(file, file + ".mcmeta"), out.keySet());
        var made = javax.imageio.ImageIO.read(new ByteArrayInputStream(out.get(file).get()));
        assertEquals(4, made.getHeight());
        assertEquals(0xFF00FF00, made.getRGB(0, 0));
        assertEquals("{\"animation\":{\"frames\":[{\"index\":0,\"time\":2},{\"index\":1,\"time\":2}]}}", new String(out.get(file + ".mcmeta").get(),
                java.nio.charset.StandardCharsets.UTF_8));
        out.clear();
        LegacySprites.ownPicture(new Plain("lctest:plain"), "lctest", "plain", "textures/items", 0, new OwnSpriteTicks1710Test.Files(), out);
        assertEquals(Map.of(), out, "an unchanged picture stays the resource packs'");
    }
}
