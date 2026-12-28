package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.data.BlockDataSource;
import net.minecraft.network.chat.contents.data.DataSource;
import net.minecraft.network.chat.contents.data.EntityDataSource;
import net.minecraft.network.chat.contents.NbtContents;
import net.minecraft.network.chat.contents.data.StorageDataSource;
import net.minecraft.resources.Identifier;

/**
 * Minecraft 1.18.2's {@code NbtComponent}: the data at an NBT path of a block, an entity or a command storage, one subclass each. 1.19 has
 * {@code Component.nbt(path, interpret, separator, source)}. Up to 1.16 there was no separator.
 */
public abstract class LegacyNbtComponent1182 extends LegacyBaseComponent1182 {
    LegacyNbtComponent1182(String path, boolean interpreting, Optional<Component> separator, DataSource source) {
        super(new NbtContents(path, interpreting, separator, source));
    }

    final NbtContents nbt() {
        return (NbtContents) getContents();
    }

    public String getNbtPath() {
        return nbt().getNbtPath();
    }

    public boolean isInterpreting() {
        return nbt().isInterpreting();
    }

    /** {@code NbtComponent.BlockNbtComponent}. */
    public static class Block extends LegacyNbtComponent1182 {
        public Block(String path, boolean interpreting, String pos) {
            this(path, interpreting, pos, Optional.empty());
        }

        public Block(String path, boolean interpreting, String pos, Optional<Component> separator) {
            super(path, interpreting, separator, new BlockDataSource(pos));
        }

        public String getPos() {
            return ((BlockDataSource) nbt().getDataSource()).posPattern();
        }

        @Override
        public Block plainCopy() {
            return new Block(getNbtPath(), isInterpreting(), getPos(), nbt().getSeparator());
        }
    }

    /** {@code NbtComponent.EntityNbtComponent}. */
    public static class Entity extends LegacyNbtComponent1182 {
        public Entity(String path, boolean interpreting, String selector) {
            this(path, interpreting, selector, Optional.empty());
        }

        public Entity(String path, boolean interpreting, String selector, Optional<Component> separator) {
            super(path, interpreting, separator, new EntityDataSource(selector));
        }

        public String getSelector() {
            return ((EntityDataSource) nbt().getDataSource()).selectorPattern();
        }

        @Override
        public Entity plainCopy() {
            return new Entity(getNbtPath(), isInterpreting(), getSelector(), nbt().getSeparator());
        }
    }

    /** {@code NbtComponent.StorageNbtComponent}. */
    public static class Storage extends LegacyNbtComponent1182 {
        public Storage(String path, boolean interpreting, Identifier id) {
            this(path, interpreting, id, Optional.empty());
        }

        public Storage(String path, boolean interpreting, Identifier id, Optional<Component> separator) {
            super(path, interpreting, separator, new StorageDataSource(id));
        }

        public Identifier getId() {
            return ((StorageDataSource) nbt().getDataSource()).id();
        }

        @Override
        public Storage plainCopy() {
            return new Storage(getNbtPath(), isInterpreting(), getId(), nbt().getSeparator());
        }
    }
}
