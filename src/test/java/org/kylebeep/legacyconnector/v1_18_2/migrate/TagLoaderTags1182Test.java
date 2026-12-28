package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.junit.jupiter.api.Test;

/** 1.18.2's TagLoader.loadAndBuild answered tags: the 1.21.1 collections come back as tags in their order (Tinkers' modifier tags). */
class TagLoaderTags1182Test {
    @Test
    void eachCollectionIsATagInItsOrder() {
        Identifier id = Identifier.fromNamespaceAndPath("tconstruct", "harvest");
        Map<Identifier, Tag1171<String>> tags = Tags1182.asTags(Map.of(id, List.of("b", "a")));
        Object value = tags.get(id);
        assertTrue(value instanceof Tag1171<?>, "a tag, as 1.18.2 answered");
        assertEquals(List.of("b", "a"), tags.get(id).getValues());
        assertTrue(tags.get(id).contains("a"));
    }
}
