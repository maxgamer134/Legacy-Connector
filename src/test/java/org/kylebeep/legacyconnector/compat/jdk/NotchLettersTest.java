package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;

/**
 * An obfuscated field name in a mod's string is a letter of the mod's own release. SDK's Mods for 1.2.5 asks EntityRenderer for "V" (cameraZoom there; 1.4.7's V is
 * another field) and Minecraft for "aa" (leftClickCounter; 1.4.7's aa is another field). The rows are those of the loader's join tables.
 */
class NotchLettersTest {
    private static final Class<?> RENDERER = legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class;
    private static final Class<?> MINECRAFT = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.class;
    private static final String MC = "net/minecraft/client/Minecraft";

    private static NotchNames[] base() throws Exception {
        Method of = NotchNames.class.getDeclaredMethod("of", String.class);
        of.setAccessible(true);
        return new NotchNames[] {(NotchNames) of.invoke(null, "1.4.7")};
    }

    private static NotchNames[] with(boolean server, String... rows) throws Exception {
        return new NotchNames[] {NotchNames.withLetters(base()[0], List.of(rows), server)};
    }

    private static final String[] ROWS_125 = {"C\tc\tlr\tban", "C\tc\t" + MC + "\t" + MC, "F\tc\tlr\tV\tD\tban\tX\tD", "F\tc\t" + MC + "\taa\tI\t" + MC + "\tW\tI"};

    @Test
    void aLetterIsReadAsTheModsOwnRelease() throws Exception {
        assertEquals("cameraZoom", NotchNames.field(with(false, ROWS_125), RENDERER, "V"));
        assertEquals("leftClickCounter", NotchNames.field(with(false, ROWS_125), MINECRAFT, "aa"));
        assertNotEquals("cameraZoom", NotchNames.field(base(), RENDERER, "V"), "1.4.7's V is another field");
        assertEquals("cameraZoom", NotchNames.field(base(), RENDERER, "X"));
    }

    /** SDK's Guns 1.2.5 reads EntityLiving's "cc": the class is EntityLivingBase today. */
    @Test
    void aClassThatWasRenamedLaterKeepsItsLetters() throws Exception {
        Class<?> living = legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class;
        assertEquals("lastDamage", NotchNames.field(base(), living, "bA"));
        assertEquals("lastDamage", NotchNames.field(with(false, "C\tc\tacq\tmd", "F\tc\tacq\tcc\tI\tmd\tbA\tI"), living, "cc"));
    }

    @Test
    void aLetterItsReleaseDoesNotHaveNamesNothing() throws Exception {
        assertNotNull(NotchNames.field(base(), RENDERER, "X"));
        assertNull(NotchNames.field(with(false, ROWS_125), RENDERER, "X"));
        assertNull(NotchNames.field(with(true, ROWS_125), RENDERER, "V"), "the server's jar had other letters");
    }

    @Test
    void oneLetterForTwoFieldsOfAMergedClassIsNotGuessed() throws Exception {
        assertNull(NotchNames.field(with(false, "C\tc\tlr\tban", "C\tc\tzz\tban", "F\tc\tlr\tV\tD\tban\tX\tD", "F\tc\tzz\tV\tI\tban\tt\tI"), RENDERER, "V"));
    }

    /** A release next to a supported one (1.4.5): rows without a side, and an id where the supported release has no letter. */
    @Test
    void aNeighbourReleaseHasLettersOfItsOwn() throws Exception {
        assertEquals("cameraZoom", NotchNames.field(with(false, "C\tqq\tban", "F\tqq\tb\tX"), RENDERER, "b"));
        assertEquals("cameraZoom", NotchNames.field(with(false, "C\tqq\tban", "F\tqq\tc\tfield_78503_V"), RENDERER, "c"));
    }

    @Test
    void theModThatAsksDecides() throws Exception {
        NotchNames[] all = base();
        assertSame(all, NotchNames.tablesOf(null, all), "not known who asks");
        assertSame(all, NotchNames.tablesOf(mod("1.7.10", null), all));
        assertSame(all[0], NotchNames.tablesOf(mod("1.4.7", null), new NotchNames[0])[0]);
        NotchNames own = NotchNames.tablesOf(mod("1.4.7", "1.2.5"), all)[0];
        assertNotSame(all[0], own);
        assertSame(own, NotchNames.tablesOf(mod("1.4.7", "1.2.5"), all)[0]);
        assertNotSame(own, NotchNames.tablesOf(mod("1.4.7", "1.2.5/server"), all)[0]);
    }

    private static LegacyModRecord mod(String version, String letters) {
        JsonObject metadata = new JsonObject();
        metadata.addProperty("modernId", "example");
        if (letters != null) metadata.addProperty("letters", letters);
        return new LegacyModRecord(version, "Example", "example.Main", null, null, metadata);
    }

    /** A static field 1.7 took from its class ({@code Block.stone}) is a stand-in of the facade; its letter is the class's. */
    @Test
    void aFacadesFieldHasTheLetterOfItsClass() throws Exception {
        var stone = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.facade(legacyconnector.v1_7_10.net.minecraft.block.Block.class, "stone");
        Class<?> owner = ReflectionCompat.shimOf(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.ownerOf(stone));
        assertSame(legacyconnector.v1_7_10.net.minecraft.block.Block.class, owner);
        assertEquals("w", NotchNames.ownName(base()[0], owner, "stone"));
        assertNull(ReflectionCompat.shimOf("net/minecraft/NoSuchClass"));
    }

    /** {@code Field.getName()} answers the letter of the mod's release: TooManyItems walks a class's fields for "p". */
    @Test
    void aFieldsNameIsTheModsOwnLetter() throws Exception {
        assertEquals("V", NotchNames.ownName(with(false, ROWS_125)[0], RENDERER, "cameraZoom"));
        assertEquals("aa", NotchNames.ownName(with(false, ROWS_125)[0], MINECRAFT, "leftClickCounter"));
        assertEquals("X", NotchNames.ownName(base()[0], RENDERER, "cameraZoom"));
        assertEquals("noSuchField", NotchNames.ownName(base()[0], RENDERER, "noSuchField"), "a field without a letter keeps its name");
        assertEquals("h", NotchNames.ownName(base()[0], RENDERER, "mcc125$Example$h"));
        assertEquals("cameraZoom", ReflectionCompat.getName(RENDERER.getDeclaredField("cameraZoom")), "no mod on the stack");
    }
}
