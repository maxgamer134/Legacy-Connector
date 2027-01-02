package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.junit.jupiter.api.Test;

class PendingRecipeTags1201Test {
    private static final ResourceKey<Registry<String>> WORDS = ResourceKey.createRegistryKey(ResourceLocation.parse("test:words"));
    private static final TagKey<String> TAG = TagKey.create(WORDS, ResourceLocation.parse("c:ingots/constantan"));
    private static final Iterable<Holder<String>> BOUND = List.of(Holder.direct("bound"));
    private static final List<Holder<String>> LOADED = List.of(Holder.direct("loaded"));

    private final ICondition.IContext context = new ICondition.IContext() {
        @Override
        @SuppressWarnings("unchecked")
        public <T> Map<ResourceLocation, Collection<Holder<T>>> getAllTags(ResourceKey<? extends Registry<T>> registry) {
            return Map.of(TAG.location(), (Collection<Holder<T>>) (Collection<?>) LOADED);
        }
    };

    @Test
    void theLoadedTagsAnswerOnlyWhileRecipesLoad() {
        PendingRecipeTags1201.during(context, () -> assertEquals(LOADED, PendingRecipeTags1201.members(TAG, () -> BOUND)));
        assertEquals(BOUND, PendingRecipeTags1201.members(TAG, () -> BOUND));
    }

    @Test
    void aTagTheLoadDoesNotNameIsTheRegistrys() {
        TagKey<String> other = TagKey.create(WORDS, ResourceLocation.parse("c:ingots/nothing"));
        PendingRecipeTags1201.during(context, () -> assertEquals(BOUND, PendingRecipeTags1201.members(other, () -> BOUND)));
    }
}
