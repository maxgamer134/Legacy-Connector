package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.junit.jupiter.api.Test;

/** The tags a reload loaded are read through the reload's condition context; a context that has none yet (or refuses) answers nothing. */
class PendingTags1171Test {
    static final ResourceKey<Registry<String>> GAS = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("examplemod", "gas"));
    static final Identifier STEAM = Identifier.fromNamespaceAndPath("examplemod", "steam");

    @Test
    void loadedTagsAreRead() {
        ICondition.IContext context = new ICondition.IContext() {
            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public <T> Map<Identifier, Collection<Holder<T>>> getAllTags(ResourceKey<? extends Registry<T>> registry) {
                return registry.equals(GAS) ? (Map) Map.of(STEAM, List.of(Holder.direct("water_vapor"))) : Map.of();
            }
        };
        Map<Identifier, Collection<Holder<String>>> tags = PendingTags1171.of(context, GAS);
        assertEquals(1, tags.size());
        assertEquals("water_vapor", tags.get(STEAM).iterator().next().value());
    }

    @Test
    void noContextOrNoTagsYetIsEmpty() {
        assertTrue(PendingTags1171.of(null, GAS).isEmpty());
        assertTrue(PendingTags1171.of(ICondition.IContext.TAGS_INVALID, GAS).isEmpty());
        assertFalse(PendingTags1171.of(ICondition.IContext.EMPTY, GAS).containsKey(STEAM));
    }
}
