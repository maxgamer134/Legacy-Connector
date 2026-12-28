package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.criterion.BlockPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.20.1 block and fluid predicates that named a tag AND a set match only what is in both (the 1.21.1 record holds one holder set). */
class TagFilteredHolderSet1201Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aMemberOutsideTheTagDoesNotMatch() {
        ResourceKey<Registry<String>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("test", "things"));
        MappedRegistry<String> registry = new MappedRegistry<>(key, Lifecycle.stable());
        Holder.Reference<String> inTag = registry.register(ResourceKey.create(key, Identifier.fromNamespaceAndPath("test", "in_tag")), "in_tag",
                RegistrationInfo.BUILT_IN);
        Holder.Reference<String> notInTag = registry.register(ResourceKey.create(key, Identifier.fromNamespaceAndPath("test", "not_in_tag")),
                "not_in_tag", RegistrationInfo.BUILT_IN);
        Holder.Reference<String> tagOnly = registry.register(ResourceKey.create(key, Identifier.fromNamespaceAndPath("test", "tag_only")),
                "tag_only", RegistrationInfo.BUILT_IN);
        TagKey<String> tag = TagKey.create(key, Identifier.fromNamespaceAndPath("test", "tag"));
        // built before the tag is bound, as mods build predicates in static initialisers
        TagFilteredHolderSet1201<String> both = new TagFilteredHolderSet1201<>(List.of(inTag, notInTag), tag);
        registry.bindTags(Map.of(tag, List.of(inTag, tagOnly)));
        registry.freeze();

        assertTrue(both.contains(inTag), "in the set and in the tag");
        assertFalse(both.contains(notInTag), "in the set, not in the tag");
        assertFalse(both.contains(tagOnly), "in the tag, not in the set");
        assertEquals(List.of(inTag), both.unwrap().right().orElseThrow());
        assertEquals(1, both.size());
        assertEquals(List.of(inTag, notInTag), both.members());
    }

    @Test
    void aBlockPredicateWithTagAndSetKeepsBoth() {
        BlockPredicate p = PredicateGaps1201.newBlockPredicate(BlockTags.LOGS, Set.of(Blocks.OAK_LOG, Blocks.STONE), null, null);
        TagFilteredHolderSet1201<?> both = assertInstanceOf(TagFilteredHolderSet1201.class, p.blocks().orElseThrow());
        assertEquals(BlockTags.LOGS, both.tag());
        // the old fields read back what the mod passed
        assertEquals(BlockTags.LOGS, PredicateGaps1201.blockTag(p));
        assertEquals(Set.of(Blocks.OAK_LOG, Blocks.STONE), PredicateGaps1201.blockSet(p));
        // only one of them given: the plain 1.21.1 sets
        assertEquals(BlockTags.LOGS, PredicateGaps1201.newBlockPredicate(BlockTags.LOGS, null, null, null).blocks().orElseThrow().unwrapKey().orElseThrow());
        assertEquals(Set.of(Blocks.STONE), PredicateGaps1201.blockSet(PredicateGaps1201.newBlockPredicate(null, Set.of(Blocks.STONE), null, null)));
    }
}
