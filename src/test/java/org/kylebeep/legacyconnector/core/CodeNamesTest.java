package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The key a mod reads for a name built in code is the lang key the code took the text from; only a name of several parts gets one of its own. */
class CodeNamesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static class NamedItem extends Item implements CodeNames.Named {
        private final java.util.function.Supplier<String> name;

        NamedItem(String path, java.util.function.Supplier<String> name) {
            super(new Properties());
            this.name = name;
            Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("codenames", path), this);
        }

        @Override
        public Component mcc$codeName(ItemStack stack) {
            String s = name.get();
            return s == null ? null : Component.literal(s);
        }
    }

    private static String key(NamedItem item) {
        return CodeNames.itemKey(item, new ItemStack(item), "tile.shared.name");
    }

    @Test
    void theLangKeyTheNameCameFrom() {
        var item = new NamedItem("controller", () -> {
            CodeNames.translated("mod.other", "Other");
            return CodeNames.translated("mod.controller", "Structure Controller");
        });
        assertEquals("mod.controller", key(item));
    }

    @Test
    void aNameOfSeveralPartsLeadsToItself() {
        var item = new NamedItem("red_lamp.big", () -> CodeNames.translated("mod.red", "Red") + " " + CodeNames.translated("mod.lamp", "Lamp"));
        assertEquals("item.codenames.red_lamp.big", key(item));
        assertEquals("Red Lamp", CodeNames.text("item.codenames.red_lamp.big"));
        assertEquals("item.codenames.dir.lamp", key(new NamedItem("dir/lamp", () -> "A Lamp")));
        assertEquals("A Lamp", CodeNames.text("item.codenames.dir.lamp"));
    }

    @Test
    void noNameIsReadFromTheRawKey() {
        assertEquals("item.codenames.none", key(new NamedItem("none", () -> null)));
        assertEquals("Shared", CodeNames.text("item.codenames.none"));
        assertEquals("item.codenames.raw", key(new NamedItem("raw", () -> "tile.nothing.name")));
        assertEquals("item.codenames.broken", key(new NamedItem("broken", () -> { throw new IllegalStateException(); })));
        assertEquals("Crystal Rainbow", CodeNames.words("tile.crystal.rainbow.name"));
        assertEquals("Liquid Ender", CodeNames.words("tile.LiquidEnder.name"));
        assertEquals("Crystal Tile Non-Cube", CodeNames.words("tile.CrystalTileNon-Cube.name"));
    }

    /** "tile.null.name" is shared by everything without a name: each is read from its id. */
    @Test
    void whatWasNeverNamedIsReadFromItsId() {
        var item = new NamedItem("planted_flax", () -> null);
        assertEquals("item.codenames.planted_flax", CodeNames.itemKey(item, new ItemStack(item), "tile.null.name"));
        assertEquals("Planted Flax", CodeNames.text("item.codenames.planted_flax"));
        assertNull(CodeNames.words("item.null.name"));
    }

    /** The mod answers as on a server, but the thread that asks makes no chunk: a read that waits for one must not take it for a generator. */
    @Test
    void askingForANameGeneratesNothing() {
        var seen = new java.util.ArrayList<String>();
        var item = new NamedItem("asked", () -> {
            seen.add(ServerWork.serverSide() + " " + ServerWork.threads().contains(Thread.currentThread()));
            return "Asked For";
        });
        key(item);
        assertEquals("true false", seen.get(0));
        ServerWork.enter();
        try {
            seen.clear();
            key(new NamedItem("asked_there", () -> {
                seen.add(ServerWork.serverSide() + " " + ServerWork.threads().contains(Thread.currentThread()));
                return "Asked There";
            }));
            assertEquals("true true", seen.get(0));
            org.junit.jupiter.api.Assertions.assertTrue(ServerWork.threads().contains(Thread.currentThread()), "still generating afterwards");
        } finally {
            ServerWork.exit();
        }
        org.junit.jupiter.api.Assertions.assertFalse(ServerWork.active());
    }

    /** A name asked for while mods load, before any lang file is read. */
    @Test
    void whatWasNamelessBeforeTheLanguagesHasItsTextAfterwards() {
        String[] name = {null};
        var plain = new NamedItem("early", () -> null);
        var built = new NamedItem("early_built", () -> name[0]);
        assertEquals("item.codenames.early", CodeNames.itemKey(plain, new ItemStack(plain), "tile.early.name"));
        assertEquals("Early", CodeNames.text("item.codenames.early"));
        assertEquals("item.codenames.early_built", key(built));
        assertEquals("Shared", CodeNames.text("item.codenames.early_built"));
        var before = net.minecraft.locale.Language.getInstance();
        net.minecraft.locale.Language.inject(new net.minecraft.locale.Language() {
            @Override
            public String getOrDefault(String key, String or) {
                return key.equals("tile.early.name") ? "Early Bird" : before.getOrDefault(key, or);
            }

            @Override
            public boolean has(String key) {
                return key.equals("tile.early.name") || before.has(key);
            }

            @Override
            public boolean isDefaultRightToLeft() {
                return false;
            }

            @Override
            public net.minecraft.util.FormattedCharSequence getVisualOrder(net.minecraft.network.chat.FormattedText text) {
                return before.getVisualOrder(text);
            }
        });
        try {
            name[0] = "Red Lamp";
            assertEquals("Early Bird", CodeNames.text("item.codenames.early"));
            assertEquals("Red Lamp", CodeNames.text("item.codenames.early_built"));
            assertEquals("tile.early.name", CodeNames.itemKey(plain, new ItemStack(plain), "tile.early.name"));
        } finally {
            net.minecraft.locale.Language.inject(before);
        }
    }

    /** As Thermal Dynamics' cover: the raw name the mod gave its item looks like a key made here. */
    @Test
    void anItemWhoseRawNameIsSuchAKeyDoesNotAskForItForEver() {
        String own = "item.codenames.cover";
        var item = new NamedItem("cover", () -> null) {
            boolean asMod;

            @Override
            public String getDescriptionId() {
                java.util.function.Supplier<String> lookup = () -> CodeNames.text(own);
                String text = asMod ? CodeNames.forMod(lookup) : lookup.get();
                return CodeNames.itemKey(this, new ItemStack(this), (text == null ? own : text) + ".name");
            }
        };
        assertEquals(own, item.getDescriptionId());
        assertEquals("Codenames Cover", CodeNames.text(own));
        item.asMod = true;
        assertEquals(own, item.getDescriptionId());
        assertEquals("Codenames Cover", CodeNames.text(own));
        assertNull(CodeNames.forMod(() -> CodeNames.text(own)), "the mod gets its raw name back");
    }

    @Test
    void whatIsNoItemOfAModHasNoText() {
        assertNull(CodeNames.text("item.codenames.unknown"));
        assertNull(CodeNames.text("item.minecraft.stick"));
        assertEquals("x", CodeNames.translated("k", "x")); // outside a name nothing is kept
    }

    /** As ChromatiCraft's ores: on the client the name depends on what the player has found, and a list that keeps the text of the key kept "Stone". */
    @Test
    void aNameThatDependsOnThePlayerIsTheOneAServerGives() {
        var item = new NamedItem("ore", () -> ServerWork.active() ? "Firaxite" : "Stone");
        assertEquals("item.codenames.ore", key(item));
        assertEquals("Firaxite", CodeNames.text("item.codenames.ore"));
        var client = new NamedItem("client", () -> {
            if (ServerWork.active()) throw new IllegalStateException("no such class on a server");
            return "Shown Here";
        });
        key(client);
        assertEquals("Shown Here", CodeNames.text("item.codenames.client"));
        org.junit.jupiter.api.Assertions.assertFalse(ServerWork.active());
    }

    @Test
    void aHiddenOreIsHiddenAsDeepslate() {
        assertEquals(net.minecraft.world.level.block.Blocks.DEEPSLATE.getName(), CodeNames.deepslate(Component.literal(net.minecraft.world.level.block.Blocks.STONE.getName().getString())));
        assertEquals(Component.translatable("block.legacyconnector.deepslate_ore", Component.literal("Tin Ore")), CodeNames.deepslate(Component.literal("Tin Ore")));
    }

    @Test
    void aRawKeyWithSpacesIsNoName() {
        org.junit.jupiter.api.Assertions.assertTrue(CodeNames.rawKey("tile.Cherries Bush.name"));
        org.junit.jupiter.api.Assertions.assertTrue(CodeNames.rawKey("tile.null.name"));
        org.junit.jupiter.api.Assertions.assertFalse(CodeNames.rawKey("The mod's own .name"));
        org.junit.jupiter.api.Assertions.assertEquals("Cherries Bush", CodeNames.words("tile.Cherries Bush.name"));
    }
}
