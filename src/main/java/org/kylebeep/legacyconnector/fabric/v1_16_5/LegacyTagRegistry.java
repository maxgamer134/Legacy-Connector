package org.kylebeep.legacyconnector.fabric.v1_16_5;

import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.fabric.v1_20_1.FabricConventionTags;
import org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;

/** Fabric API 1.16.5's {@code TagRegistry}: a tag by its name, common tags ({@code c:}) under their 1.21.1 name like the mods' data. */
public final class LegacyTagRegistry {
    private LegacyTagRegistry() {}

    public static Tag1171<Block> block(Identifier id) {
        return tag(Registries.BLOCK, id);
    }

    public static Tag1171<EntityType<?>> entityType(Identifier id) {
        return tag(Registries.ENTITY_TYPE, id);
    }

    public static Tag1171<Fluid> fluid(Identifier id) {
        return tag(Registries.FLUID, id);
    }

    public static Tag1171<Item> item(Identifier id) {
        return tag(Registries.ITEM, id);
    }

    /** A tag of a collection of the mod's choice, asked on every use as tags reload. */
    public static <T> Tag1171.Named<T> create(Identifier id, Supplier<TagCollection1171<T>> tags) {
        return new Tag1171.Named<>() {
            private Tag1171<T> now() {
                Tag1171<T> t = tags.get().getTag(id);
                return t != null ? t : Tag1171.empty();
            }

            @Override
            public Identifier getName() {
                return id;
            }

            @Override
            public boolean contains(T value) {
                return now().contains(value);
            }

            @Override
            public java.util.List<T> getValues() {
                return now().getValues();
            }
        };
    }

    private static <T> Tag1171<T> tag(ResourceKey<? extends Registry<T>> registry, Identifier id) {
        return NamedTag1171.of(FabricConventionTags.create(registry, id));
    }
}
