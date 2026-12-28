package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * {@link ComponentTests1182}: 1.16-1.18 component class tests and casts decide by what the component holds, so the game's own components (a title
 * screen button's {@code Component.translatable("menu.online")}) answer as the old classes did.
 */
class ComponentTests1182Test {
    /** Selectors parse against the entity types. */
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theGamesComponentsAnswerByTheirContents() {
        MutableComponent online = Component.translatable("menu.online");
        assertTrue(ComponentTests1182.isTranslatable(online));
        assertFalse(ComponentTests1182.isText(online));
        assertTrue(ComponentTests1182.isText(Component.literal("x")));
        assertTrue(ComponentTests1182.isKeybind(Component.keybind("key.jump")));
        assertFalse(ComponentTests1182.isTranslatable(null));
        assertFalse(ComponentTests1182.isTranslatable("menu.online"));
    }

    @Test
    void aCastGivesAStandInWithTheSameKeyStyleAndSiblings() {
        MutableComponent online = Component.translatable("menu.online", 3).withStyle(ChatFormatting.RED).append("!");
        LegacyTranslatableComponent1182 cast = ComponentTests1182.asTranslatable(online);
        assertEquals("menu.online", cast.getKey());
        assertEquals(3, cast.getArgs()[0]);
        assertEquals(online.getStyle(), cast.getStyle());
        assertEquals(online.getSiblings(), cast.getSiblings());
        assertEquals(online, cast);
        assertEquals("x", ComponentTests1182.asText(Component.literal("x")).getText());
        assertEquals("key.jump", ComponentTests1182.asKeybind(Component.keybind("key.jump")).getName());
    }

    @Test
    void scoresSelectorsAndNbtPathsAreTheGamesComponents() {
        var none = java.util.Optional.<Component>empty();
        var storage = net.minecraft.resources.Identifier.parse("a:b");
        assertEquals(Component.score("@s", "kills"), new LegacyScoreComponent1182("@s", "kills"));
        assertEquals(Component.selector("@a", none), new LegacySelectorComponent1182("@a"));
        MutableComponent nbt = Component.nbt("x.y", true, none, new net.minecraft.network.chat.contents.data.StorageDataSource(storage));
        assertEquals(nbt, new LegacyNbtComponent1182.Storage("x.y", true, storage));
        assertTrue(ComponentTests1182.isNbt(nbt) && ComponentTests1182.isStorageNbt(nbt));
        assertFalse(ComponentTests1182.isBlockNbt(nbt) || ComponentTests1182.isEntityNbt(nbt) || ComponentTests1182.isScore(nbt));
        assertEquals(storage, ((LegacyNbtComponent1182.Storage) ComponentTests1182.asNbt(nbt)).getId());
        assertEquals("x.y", ComponentTests1182.asStorageNbt(nbt).plainCopy().getNbtPath());
        assertEquals("0 1 2", new LegacyNbtComponent1182.Block("x", false, "0 1 2").getPos());
        assertEquals("@a", ComponentTests1182.asSelector(Component.selector("@a", none)).getPattern());
        assertEquals("kills", ComponentTests1182.asScore(Component.score("@s", "kills")).getObjective());
        assertThrows(ClassCastException.class, () -> ComponentTests1182.asBlockNbt(nbt));
        assertThrows(ClassCastException.class, () -> ComponentTests1182.asNbt(Component.literal("x")));
    }

    @Test
    void aStandInAndNullCastToThemselvesAndOthersThrow() {
        LegacyTranslatableComponent1182 own = new LegacyTranslatableComponent1182("a");
        assertSame(own, ComponentTests1182.asTranslatable(own));
        assertNull(ComponentTests1182.asTranslatable(null));
        assertThrows(ClassCastException.class, () -> ComponentTests1182.asTranslatable(Component.literal("x")));
        assertThrows(ClassCastException.class, () -> ComponentTests1182.asText("x"));
    }
}
