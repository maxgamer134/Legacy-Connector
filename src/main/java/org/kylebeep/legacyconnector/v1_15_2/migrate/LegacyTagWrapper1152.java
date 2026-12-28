package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Collection;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171;

/**
 * Minecraft 1.15.2's tag wrappers ({@code new ItemTags.Wrapper(new Identifier("forge", "ingots/copper"))}): a tag by name that reads the current
 * tag collection on every use. 1.16 replaced them by {@code ItemTags.bind(name)} / Forge's optional tags; forward stage A0 renames each wrapper class to
 * the nested class here ({@code forward/1.15.2/mc-classes.tsv}), which is the same named tag the 1.16-1.17 chain makes ({@link Tags1171}), so the
 * wrapper works wherever such a tag is accepted.
 */
public abstract class LegacyTagWrapper1152<T> implements Tag1171.Named<T> {
    private final Tag1171.Named<T> tag;

    protected LegacyTagWrapper1152(Tag1171.Named<T> tag) {
        this.tag = tag;
    }

    @Override
    public Identifier getName() {
        return tag.getName();
    }

    /** 1.15's {@code Tag.getId()}. */
    public Identifier getId() {
        return tag.getName();
    }

    @Override
    public boolean contains(T value) {
        return tag.contains(value);
    }

    @Override
    public List<T> getValues() {
        return tag.getValues();
    }

    /** 1.15's {@code getSource()}: the entries the tag was built from ({@link TagSources1152}). */
    @SuppressWarnings("unchecked")
    public Collection<T> getSource() {
        return (Collection<T>) TagSources1152.of(tag);
    }

    @Override
    public boolean isDefaulted() {
        return tag.isDefaulted();
    }

    @Override
    public String toString() {
        return "Tag[" + getName() + "]";
    }

    /** 1.15's {@code ItemTags.Wrapper}. */
    public static class Items extends LegacyTagWrapper1152<Item> {
        public Items(Identifier id) {
            super(Tags1171.itemOptional(id));
        }

        @Override
        public boolean contains(Item value) {
            return super.contains(value);
        }
    }

    /** 1.15's {@code BlockTags.Wrapper}. */
    public static class Blocks extends LegacyTagWrapper1152<Block> {
        public Blocks(Identifier id) {
            super(Tags1171.blockOptional(id));
        }

        @Override
        public boolean contains(Block value) {
            return super.contains(value);
        }
    }

    /** 1.15's {@code FluidTags.Wrapper}. */
    public static class Fluids extends LegacyTagWrapper1152<Fluid> {
        public Fluids(Identifier id) {
            super(Tags1171.fluidOptional(id));
        }

        @Override
        public boolean contains(Fluid value) {
            return super.contains(value);
        }
    }

    /** 1.15's {@code EntityTypeTags.Wrapper}. */
    public static class EntityTypes extends LegacyTagWrapper1152<EntityType<?>> {
        public EntityTypes(Identifier id) {
            super(Tags1171.entityTypeOptional(id));
        }

        @Override
        public boolean contains(EntityType<?> value) {
            return super.contains(value);
        }
    }

    /** 1.15's {@code Tag.getId()} on any tag: the name of a named one, else null. */
    public static Identifier id(Tag1171<?> tag) {
        return tag instanceof Tag1171.Named<?> n ? n.getName() : null;
    }

    /** 1.15's {@code Tag.getSource()} on any tag. */
    public static Collection<?> source(Tag1171<?> tag) {
        return TagSources1152.of(tag);
    }

    // 1.15's tag constants (BlockTags.LEAVES, Tags.Items.INGOTS ...) were typed Tag; the 1.17.1 stage's helpers answer them by name (gen_tag_fields_1152.py)

    public static Tag1171<?> blockField(String name) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.blockField(name);
    }

    public static Tag1171<?> itemField(String name) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.itemField(name);
    }

    public static Tag1171<?> fluidField(String name) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.fluidField(name);
    }

    public static Tag1171<?> entityTypeField(String name) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.entityTypeField(name);
    }

    public static Tag1171<?> forgeItemField(String name) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.forgeItemField(name);
    }

    public static Tag1171<?> forgeBlockField(String name) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.forgeBlockField(name);
    }

    public static Tag1171<?> forgeFluidField(String name) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.forgeFluidField(name);
    }

    // BlockTags.bind(name) and its siblings

    public static Tag1171<?> blockBind(String id) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.blockBind(id);
    }

    public static Tag1171<?> itemBind(String id) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.itemBind(id);
    }

    public static Tag1171<?> fluidBind(String id) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.fluidBind(id);
    }

    public static Tag1171<?> entityTypeBind(String id) {
        return org.kylebeep.legacyconnector.v1_17_1.migrate.Tags1171.entityTypeBind(id);
    }
}
