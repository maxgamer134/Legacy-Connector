package org.kylebeep.legacyconnector.core;

import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;

/**
 * The saved data of a hosted entity whose mod could not read it: the half-read entity's writer would save its defaults over it. While it is unread, the
 * data as it was is saved under one key of its own and the mod's writer is not asked; the mod's reader gets it again at the next load (a fixed build
 * reads it, and the entity saves as usual from then on). The modern side of the entity is saved as ever. One per entity host.
 */
public final class UnreadEntityNbt {
    static final String KEY = "LegacyConnectorUnreadEntity";

    private CompoundTag unread;
    /** What an entity that was not made whole was loaded from, until it has ticked. */
    private CompoundTag loaded;

    /** Lets {@code reader} read {@code tag}, with the kept data under it if an earlier load could not read that. */
    public void read(CompoundTag tag, Consumer<CompoundTag> reader, Consumer<Throwable> failed) {
        read(tag, false, reader, failed);
    }

    /**
     * @param halfMade part of the entity's start failed. Its reader may pass over data without a word, so that is kept too, until the entity works
     *     ({@link #works}): then what it holds is its own.
     */
    public void read(CompoundTag tag, boolean halfMade, Consumer<CompoundTag> reader, Consumer<Throwable> failed) {
        CompoundTag source = tag;
        if (tag.contains(KEY)) {
            source = tag.getCompound(KEY).copy();
            for (String key : tag.getAllKeys()) if (!key.equals(KEY)) source.put(key, tag.get(key).copy());
            plainName(source);
        }
        CompoundTag before = source.copy(); // a reader may take parts out of the tag before it fails
        before.remove("Passengers"); // the riders are saved as entities of their own
        unread = null;
        loaded = halfMade ? before : null;
        try {
            reader.accept(source);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            unread = before;
            failed.accept(e);
        }
    }

    /** Beside kept data the name is always the one the game wrote, as a text component; the old games and their mods have the bare text there. */
    private static void plainName(CompoundTag tag) {
        if (!tag.contains("CustomName", net.minecraft.nbt.Tag.TAG_STRING)) return;
        try {
            var name = net.minecraft.network.chat.Component.Serializer.fromJson(tag.getString("CustomName"), net.minecraft.core.RegistryAccess.EMPTY);
            if (name != null) tag.putString("CustomName", name.getString());
        } catch (RuntimeException e) {
            // no component: bare text already
        }
    }

    /** The entity has ticked without a failure. */
    public void works() {
        loaded = null;
    }

    /** @return whether the data is unread and was put into {@code tag}: the mod's writer is then not to be asked. */
    public boolean write(CompoundTag tag) {
        CompoundTag kept = unread != null ? unread : loaded;
        if (kept == null) return false;
        tag.put(KEY, kept.copy());
        return true;
    }
}
