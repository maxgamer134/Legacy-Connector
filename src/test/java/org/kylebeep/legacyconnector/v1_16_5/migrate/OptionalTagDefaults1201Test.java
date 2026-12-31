package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries;
import legacyconnector.v1_20_1.net.minecraftforge.registries.tags.ITagManager;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.testsupport.ForwardRows;

/** Optional tag defaults of Forge 1.18.2 to 1.20.1 ({@code ITagManager}) and of the tag classes of 1.16.5 to 1.18.1 ({@code BlockTags.createOptional}). */
class OptionalTagDefaults1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        OptionalTagDefaults1165.clear();
    }

    private static Map<ResourceLocation, List<TagLoader.EntryWithSource>> loadItems(Map<ResourceLocation, List<TagLoader.EntryWithSource>> data) {
        Map<ResourceLocation, List<TagLoader.EntryWithSource>> loaded = new HashMap<>(data);
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.ITEM), loaded, ArrayList::new);
        return loaded;
    }

    private static Set<String> ids(List<TagLoader.EntryWithSource> entries) {
        return entries == null ? null : entries.stream().map(e -> e.entry().toString()).collect(Collectors.toSet());
    }

    private static ITagManager<Item> tags() {
        return ForgeRegistries.ITEMS.tags();
    }

    @Test
    void anUndefinedTagHoldsItsDefaults() {
        TagKey<Item> made = tags().createOptionalTagKey(ResourceLocation.parse("mymod:fuels"), Set.of(() -> Items.STICK));
        TagKey<Item> later = tags().createTagKey(ResourceLocation.parse("mymod:coins"));
        tags().addOptionalTagDefaults(later, Set.of(() -> Items.GOLD_NUGGET, () -> Items.IRON_NUGGET));
        var loaded = loadItems(Map.of());
        assertEquals(Set.of("minecraft:stick"), ids(loaded.get(made.location())));
        assertEquals(Set.of("minecraft:gold_nugget", "minecraft:iron_nugget"), ids(loaded.get(later.location())));
    }

    @Test
    void aTagOfTheDataKeepsTheData() {
        TagKey<Item> tag = tags().createOptionalTagKey(ResourceLocation.parse("mymod:fuels"), Set.of(() -> Items.STICK));
        assertEquals(Set.of(), ids(loadItems(Map.of(tag.location(), new ArrayList<>())).get(tag.location())));
    }

    /** Forge bound such a tag to an empty list: known to the registry, without a warning. */
    @Test
    void aTagWithoutDefaultsIsKnownAndEmpty() {
        TagKey<Item> tag = tags().createOptionalTagKey(ResourceLocation.parse("mymod:nothing"), Set.of());
        assertEquals(Set.of(), ids(loadItems(Map.of()).get(tag.location())));
    }

    @Test
    void aForgeNameIsTheTagTheDataWentTo() {
        TagKey<Item> tag = tags().createOptionalTagKey(ResourceLocation.parse("forge:made_up/thing"), Set.of(() -> Items.STICK));
        assertEquals(Set.of("minecraft:stick"), ids(loadItems(Map.of()).get(tags().createTagKey(ResourceLocation.parse("forge:made_up/thing")).location())));
    }

    /** Forge dropped a default that is not registered; the defaulted item registry names every stranger air. */
    @Test
    void anUnregisteredDefaultIsDropped() {
        TagKey<Item> tag = tags().createOptionalTagKey(ResourceLocation.parse("mymod:fuels"), Set.of(() -> null, () -> Items.STICK));
        assertEquals(Set.of("minecraft:stick"), ids(loadItems(Map.of()).get(tag.location())));
        OptionalTagDefaults1165.add(Registries.ITEM, ResourceLocation.parse("mymod:old"), Set.of((Supplier<Object>) () -> "no item"));
        assertFalse(ids(loadItems(Map.of()).get(ResourceLocation.parse("mymod:old"))).contains("minecraft:air"));
    }

    @Test
    void theOldTagClassesTakeDefaultsToo() throws Exception {
        String desc = "(Lnet/minecraft/resources/ResourceLocation;Ljava/util/Set;)Lorg/kylebeep/legacyconnector/v1_17_1/migrate/Tag1171$Named;";
        for (String version : List.of("1.17.1", "1.18.1")) {
            ResourceLocation id = ResourceLocation.parse("mymod:old_" + version);
            ForwardRows.call(version, "net/minecraft/tags/ItemTags", "createOptional", desc, id, Set.of((Supplier<Item>) () -> Items.STICK));
            assertEquals(Set.of("minecraft:stick"), ids(loadItems(Map.of()).get(id)), version);
            ForwardRows.call(version, "net/minecraft/tags/ItemTags", "createOptional", desc, id, null);   // Forge's own one-argument form passes null
        }
    }
}
