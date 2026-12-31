package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147;
import testmod1710.WrappedIcon1710;

/** A mod's own icon class passes on the registered name of the icon it wraps, and is still drawn with that icon's sprite. */
class WrappedIconNames1710Test {
    private final Map<String, Object> before = new HashMap<>();
    private Object modsBefore;
    private TextureMap blocks;
    private TextureMap items;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void atlases() throws Exception {
        blocks = new TextureMap(0, "textures/blocks");
        items = new TextureMap(1, "textures/items");
        for (String name : new String[] {"blockAtlas", "itemAtlas"}) before.put(name, atlas(name).get(null));
        atlas("blockAtlas").set(null, blocks);
        atlas("itemAtlas").set(null, items);
        modsBefore = mods().get(null);
        if (modsBefore == null) net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of()); // names without a folder are looked up in the mods
    }

    @AfterEach
    void putBack() throws Exception {
        for (var e : before.entrySet()) atlas(e.getKey()).set(null, e.getValue());
        mods().set(null, modsBefore);
    }

    private static java.lang.reflect.Field mods() throws ReflectiveOperationException {
        var field = net.neoforged.fml.ModList.class.getDeclaredField("INSTANCE");
        field.setAccessible(true);
        return field;
    }

    private static java.lang.reflect.Field atlas(String name) throws ReflectiveOperationException {
        var field = Assets1710.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static String inBlockModel(IIcon icon) throws ReflectiveOperationException {
        var name = Assets1710.class.getDeclaredMethod("nameOf", IIcon.class);
        name.setAccessible(true);
        return (String) name.invoke(null, icon);
    }

    private static String inItemModel(IIcon icon) throws ReflectiveOperationException {
        var name = Assets1710.class.getDeclaredMethod("nameOf", IIcon.class, Item.class);
        name.setAccessible(true);
        return (String) name.invoke(null, icon, new Item());
    }

    @Test
    void aPartOfABlocksSheet() throws Exception {
        var part = new WrappedIcon1710(blocks.registerIcon("wraptest:technical/bigFan-v9"), "|0.0");
        assertEquals("wraptest:technical/bigFan-v9|0.0", part.getIconName(), "what the mod sees");
        assertEquals("wraptest:blocks/technical/bigfan-v9|0.0", part.mcc$modernName());
        assertEquals("wraptest:blocks/technical/bigfan-v9", inBlockModel(part));
    }

    @Test
    void anItemsIcon() throws Exception {
        var gem = new WrappedIcon1710(items.registerIcon("wraptest:gems/Cut"), "");
        assertEquals("wraptest:items/gems/cut", inItemModel(gem));
        assertEquals("wraptest:items/gems/cut", gem.mcc$modernName(), "only the item atlas has it");
        assertEquals("wraptest:items/gems/cut", inItemModel(new WrappedIcon1710(gem, "|1.2")), "a part of an icon that wraps one");
    }

    @Test
    void aNameBothAtlasesHave() throws Exception {
        var block = new WrappedIcon1710(blocks.registerIcon("wraptest:ores/tin"), "");
        var item = new WrappedIcon1710(items.registerIcon("wraptest:ores/tin"), "");
        assertEquals("wraptest:blocks/ores/tin", inBlockModel(block));
        assertEquals("wraptest:items/ores/tin", inItemModel(item));
    }

    @Test
    void aSpriteRegisteredUnderAnotherName() throws Exception {
        var made = new TextureAtlasSprite("wraptest:parts/made") {};
        blocks.setTextureEntry("wraptest:parts/entry", made);
        assertEquals("wraptest:blocks/parts/entry", inBlockModel(new WrappedIcon1710(made, "")));
    }

    @Test
    void anIconOfAModsOwnAtlas() {
        var own = new TextureMap(7312, "textures/wraptest_sheet");
        assertEquals("wraptest:wraptest_sheet/dot", new WrappedIcon1710(own.registerIcon("wraptest:dot"), "").mcc$modernName());
    }

    @Test
    void theGamesIconsAndIds() throws Exception {
        assertEquals("minecraft:block/obsidian", inBlockModel(new WrappedIcon1710(blocks.mcc$vanillaIcon("obsidian"), "")));
        assertEquals("minecraft:item/apple", inItemModel(new WrappedIcon1710(items.mcc$vanillaIcon("apple"), "")));
        var made = TextureAtlasSprite.makeAtlasSprite("wraptest:other/folder");
        assertEquals("wraptest:other/folder", new WrappedIcon1710(made, "").mcc$modernName(), "a sprite id stays");
    }

    @Test
    void aTileForACallerThatCountsThem() {
        var block = blocks.registerIcon("wraptest:plates/iron");
        int tile = SpriteSheets147.indexOf(block, true);
        assertNotEquals(0, tile);
        assertEquals(tile, SpriteSheets147.indexOf(new WrappedIcon1710(block, ""), true));
        var item = items.registerIcon("wraptest:plates/iron");
        int picture = SpriteSheets147.indexOf(item, false);
        assertNotEquals(0, picture);
        assertEquals(picture, SpriteSheets147.indexOf(new WrappedIcon1710(item, ""), false));
    }
}
