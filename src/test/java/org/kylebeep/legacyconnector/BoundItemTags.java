package org.kylebeep.legacyconnector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** Item tags for a test, in addition to the ones that are bound; closing it takes them back. */
public final class BoundItemTags implements AutoCloseable {
    private final Map<TagKey<Item>, List<Holder<Item>>> before = new HashMap<>();

    public BoundItemTags(Map<ResourceLocation, List<Item>> more) {
        BuiltInRegistries.ITEM.getTags().forEach(t -> before.put(t.getFirst(), t.getSecond().stream().toList()));
        Map<TagKey<Item>, List<Holder<Item>>> now = new HashMap<>(before);
        more.forEach((id, items) -> {
            TagKey<Item> key = TagKey.create(Registries.ITEM, id);
            before.putIfAbsent(key, List.of());
            now.put(key, items.stream().<Holder<Item>>map(Item::builtInRegistryHolder).toList());
        });
        BuiltInRegistries.ITEM.bindTags(now);
    }

    @Override
    public void close() {
        BuiltInRegistries.ITEM.bindTags(before);
    }
}
