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

    /** Lets {@code reader} read {@code tag}, with the kept data under it if an earlier load could not read that. */
    public void read(CompoundTag tag, Consumer<CompoundTag> reader, Consumer<Throwable> failed) {
        CompoundTag source = tag;
        if (tag.contains(KEY)) {
            source = tag.getCompoundOrEmpty(KEY).copy();
            for (String key : tag.keySet()) if (!key.equals(KEY)) source.put(key, tag.get(key).copy());
        }
        CompoundTag before = source.copy(); // a reader may take parts out of the tag before it fails
        before.remove("Passengers"); // the riders are saved as entities of their own
        unread = null;
        try {
            reader.accept(source);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            unread = before;
            failed.accept(e);
        }
    }

    /** @return whether the data is unread and was put into {@code tag}: the mod's writer is then not to be asked. */
    public boolean write(CompoundTag tag) {
        if (unread == null) return false;
        tag.put(KEY, unread.copy());
        return true;
    }
}
