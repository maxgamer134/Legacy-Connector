package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.embeddedt.embeddium.api.options.OptionIdentifier;
import org.embeddedt.embeddium.api.options.structure.OptionGroup;
import org.embeddedt.embeddium.api.options.structure.OptionImpl;
import org.embeddedt.embeddium.api.options.structure.OptionStorage;
import org.junit.jupiter.api.Test;

class EmbeddiumCompatTest {
    /** Embeddium 0.3 gave an option without an id {@code OptionIdentifier.EMPTY}. */
    @Test
    @SuppressWarnings("unchecked")
    void anOptionWithoutAnIdIsBuilt() {
        OptionStorage<Object> storage = new OptionStorage<>() {};
        var builder = (OptionImpl.Builder<Object, Integer>) EmbeddiumCompat.optionBuilder(Integer.class, storage);
        assertSame(Integer.class, builder.type);
        assertSame(storage, builder.storage);
        assertSame(OptionIdentifier.EMPTY, builder.build().id);
        var own = new OptionIdentifier<Integer>("mod", "option");
        assertSame(own, builder.setId(own).build().id, "an id the mod gives counts");
    }

    @Test
    void aModsOwnOptionHasNoId() {
        assertSame(OptionIdentifier.EMPTY, EmbeddiumCompat.noId(new Object()));
    }

    /** ... and a group its {@code DEFAULT_ID}. */
    @Test
    void aGroupWithoutAnIdIsBuilt() {
        var builder = (OptionGroup.Builder) EmbeddiumCompat.groupBuilder();
        assertEquals(OptionIdentifier.create("embeddium", "empty"), builder.build().id);
    }
}
