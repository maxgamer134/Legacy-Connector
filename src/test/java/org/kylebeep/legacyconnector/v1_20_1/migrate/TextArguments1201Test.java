package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Arguments of a translated text that the modern game does not take become strings, also when the mod's array has a type of its own. */
class TextArguments1201Test {
    @Test
    void anArrayOfIdsIsTaken() {
        var ids = new Identifier[] {Identifier.withDefaultNamespace("stone")};
        var text = (TranslatableContents) MiscCompat.translatable("a.key", (Object[]) ids).getContents();
        assertArrayEquals(new Object[] {"minecraft:stone"}, text.getArgs());
        assertEquals(Identifier.withDefaultNamespace("stone"), ids[0], "the mod's own array stays as it is");
    }
}
