package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.common.collect.Maps;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagManager;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * 1.18.2's {@code net.minecraft.tags.Tag}: a class there (a list of values, {@code Tag.empty()}, {@code new Tag(collection)}), an interface in 1.17
 * ({@link Tag1171}, the stand-in both versions share). A 1.18.2 call names it as a class (no interface flag), which the JVM refuses on the interface, so
 * the calls come here ({@code forward/1.18.2/mc-calls.tsv}).
 */
public final class Tags1182 {
    private Tags1182() {}

    /** {@code Tag.empty()}. */
    public static <T> Tag1171<T> empty() {
        return Tag1171.empty();
    }

    /** {@code new Tag(values)}: the values in their order (1.18.2 kept them as a list). */
    public static <T> Tag1171<T> of(Collection<T> values) {
        List<T> list = List.copyOf(values);
        return new Tag1171<>() {
            @Override
            public boolean contains(T value) {
                return list.contains(value);
            }

            @Override
            public List<T> getValues() {
                return list;
            }
        };
    }

    /** {@code tag.getValues()}. */
    public static <T> List<T> getValues(Tag1171<T> tag) {
        return tag.getValues();
    }

    /**
     * {@code TagManager.LoadResult.tags()}: 1.18.2 kept each tag as a {@code Tag} of holders, 1.21.1 as a collection of them (KubeJS reads the item tags
     * being loaded through it). A read-only view.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Map<Identifier, Tag1171<?>> loadResultTags(TagManager.LoadResult<?> result) {
        Map<Identifier, Collection<?>> tags = (Map) result.tags();
        return Maps.transformValues(tags, values -> of((Collection) values));
    }

    /*
     * The vanilla tag classes' create(String) (BlockTags.create, ItemTags.bind, BiomeTags.create, ...), private there and opened by mods' access
     * transformers to make their own tags: 1.18.2 read the name as a full id ({@code new Identifier(name)}, "mod:path"), 1.21.1 puts every
     * name under minecraft: and refuses one with a namespace.
     */
    private static <T> net.minecraft.tags.TagKey<T> tag(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry, String name) {
        return net.minecraft.tags.TagKey.create(registry, Identifier.parse(name));
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> blockTag(String name) {
        return tag(net.minecraft.core.registries.Registries.BLOCK, name);
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.item.Item> itemTag(String name) {
        return tag(net.minecraft.core.registries.Registries.ITEM, name);
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> entityTypeTag(String name) {
        return tag(net.minecraft.core.registries.Registries.ENTITY_TYPE, name);
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid> fluidTag(String name) {
        return tag(net.minecraft.core.registries.Registries.FLUID, name);
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.level.gameevent.GameEvent> gameEventTag(String name) {
        return tag(net.minecraft.core.registries.Registries.GAME_EVENT, name);
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> biomeTag(String name) {
        return tag(net.minecraft.core.registries.Registries.BIOME, name);
    }

    public static net.minecraft.tags.TagKey<net.minecraft.world.level.levelgen.structure.Structure> structureTag(String name) {
        return tag(net.minecraft.core.registries.Registries.STRUCTURE, name);
    }

    /**
     * 1.18.2's {@code TagLoader.loadAndBuild(resources)} answered each tag as a {@code Tag}; 1.21.1's answers its values as a collection. A mod that read
     * the values as tags (Tinkers' modifier tags: {@code GenericTagUtil.reverseTags}) failed with a ClassCastException and its reload listener lost its
     * data. The values come back as tags, in their order.
     */
    public static <T> Map<Identifier, Tag1171<T>> loadAndBuild(net.minecraft.tags.TagLoader<T> loader, net.minecraft.server.packs.resources.ResourceManager resources) {
        return asTags(loader.loadAndBuild(resources));
    }

    static <T> Map<Identifier, Tag1171<T>> asTags(Map<Identifier, ? extends Collection<T>> built) {
        Map<Identifier, Tag1171<T>> out = new java.util.LinkedHashMap<>();
        for (var e : built.entrySet()) out.put(e.getKey(), of(e.getValue()));
        return out;
    }
}
