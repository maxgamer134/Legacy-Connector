package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import legacyconnector.v1_20_1.net.minecraftforge.client.model.ForgeModelBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.junit.jupiter.api.Test;

/**
 * Forge 36-40 posted the model bake event after the atlases were installed, so a handler could bake with {@code ModelLoader.defaultTextureGetter()}
 * (IE's OBJ item models). In 1.21.1 the event comes first: inside a legacy bake handler the default getter is the bake's own.
 */
class BakeTexturesDefaultGetter1201Test {
    @Test
    void defaultGetterInsideABakeHandlerIsTheBakesGetter() {
        Function<Material, TextureAtlasSprite> bakeGetter = material -> null;
        var event = new ModelEvent.ModifyBakingResult(new HashMap<>(), bakeGetter, null);
        AtomicReference<Function<Material, TextureAtlasSprite>> seen = new AtomicReference<>();
        BakeTextures.during(event, () -> seen.set(ForgeModelBakery.defaultTextureGetter()));
        assertSame(bakeGetter, seen.get());
        assertNull(BakeTextures.current(), "the bake's getter is forgotten after the handler");
    }

    @Test
    void defaultGetterOutsideABakeLooksUpTheInstalledAtlas() {
        Function<Material, TextureAtlasSprite> getter = ForgeModelBakery.defaultTextureGetter();
        assertNotSame(null, getter);
        assertNull(BakeTextures.current());
    }

    @Test
    void anAtlasSpriteInsideABakeHandlerComesFromTheBake() {
        var atlasId = net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/atlas/blocks.png");
        var name = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("immersiveengineering", "block/feedthrough");
        AtomicReference<Material> asked = new AtomicReference<>();
        var event = new ModelEvent.ModifyBakingResult(new HashMap<>(), material -> {
            asked.set(material);
            return null;
        }, null);
        AtomicReference<Object> installedAsked = new AtomicReference<>();
        Function<net.minecraft.resources.ResourceLocation, TextureAtlasSprite> installed = n -> {
            installedAsked.set(n);
            return null;
        };
        BakeTextures.during(event, () -> BakeTextures.atlasSprite(atlasId, name, installed));
        assertSame(atlasId, asked.get().atlasLocation());
        assertSame(name, asked.get().texture());
        assertNull(installedAsked.get(), "the uninstalled atlas is not asked during the bake");
        BakeTextures.atlasSprite(atlasId, name, installed);
        assertSame(name, installedAsked.get(), "outside a bake the atlas answers");
    }

    /** 1.16's {@code AtlasTexture.getSprite(null)} was the missing sprite (xaerolib compares a quad's sprite with it); 1.21.1's map throws on null. */
    @Test
    void aNullSpriteNameIsTheMissingSprite() {
        var atlasId = net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/atlas/blocks.png");
        AtomicReference<Object> installedAsked = new AtomicReference<>();
        BakeTextures.atlasSprite(atlasId, null, n -> {
            installedAsked.set(n);
            return null;
        });
        assertSame(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation(), installedAsked.get());
        AtomicReference<Material> asked = new AtomicReference<>();
        var event = new ModelEvent.ModifyBakingResult(new HashMap<>(), material -> {
            asked.set(material);
            return null;
        }, null);
        BakeTextures.during(event, () -> BakeTextures.atlasSprite(atlasId, null, n -> null));
        assertSame(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation(), asked.get().texture());
    }

    /** A mod looks its sprites up in {@code TextureStitchEvent.Pre}: on the first load there were none and it got null. */
    @Test
    void anAtlasThatWasNotStitchedYetAnswersNull() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var atlas = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.renderer.texture.TextureAtlas.class);
        org.kylebeep.legacyconnector.Allocated.set(atlas, net.minecraft.client.renderer.texture.TextureAtlas.class, "texturesByName", java.util.Map.of());
        assertNull(BakeTextures.atlasSprite(atlas, net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/beacon")));
    }

    /** Up to 1.18.2 the event comes when the atlases are installed: a handler bakes with the event's bakery and the installed sprites. */
    @Test
    void afterTheUploadOnlyTheBakeryIsTheBakes() throws Exception {
        var bakery = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.resources.model.ModelBakery.class);
        var event = new ModelEvent.BakingCompleted(null, new HashMap<>(), bakery);
        AtomicReference<Object> seen = new AtomicReference<>();
        BakeTextures.during(event, () -> {
            seen.set(BakeTextures.bakery());
            assertNull(BakeTextures.current());
        });
        assertSame(bakery, seen.get());
        assertNull(BakeTextures.bakery());
    }
}
