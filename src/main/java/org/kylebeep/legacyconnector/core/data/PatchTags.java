package org.kylebeep.legacyconnector.core.data;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.slf4j.LoggerFactory;

/** Component changes of a stack as a tag an old version keeps or sends. One component that cannot be written or read does not take the others with it. */
public final class PatchTags {
    private static final AtomicInteger FAILURES = new AtomicInteger();

    private PatchTags() {}

    /** Null when there is nothing that can be written. */
    public static Tag write(DataComponentPatch patch) {
        if (patch.isEmpty()) return null;
        try {
            // the client's stacks hold the client's enchantments: written with the server's registries alone they were lost in single player
            return MigrateContext.encode(DataComponentPatch.CODEC, patch).getOrThrow();
        } catch (RuntimeException e) {
            failed("write", e);
            return patch.size() < 2 ? null : writeEach(patch);
        }
    }

    private static Tag writeEach(DataComponentPatch patch) {
        var out = new CompoundTag();
        for (var e : patch.entrySet()) {
            DataComponentPatch.Builder one = DataComponentPatch.builder();
            if (e.getValue().isEmpty()) one.remove(e.getKey());
            else set(one, e.getKey(), e.getValue().get());
            try {
                if (MigrateContext.encode(DataComponentPatch.CODEC, one.build()).getOrThrow() instanceof CompoundTag written) out.merge(written);
            } catch (RuntimeException unwritable) {
                failed("write " + e.getKey() + " of", unwritable);
            }
        }
        return out.isEmpty() ? null : out;
    }

    /** What the tag holds; of a tag that cannot be read as a whole every component that can (the others belong to a mod that is gone). */
    public static DataComponentPatch read(Tag encoded) {
        if (encoded == null) return DataComponentPatch.EMPTY;
        var ops = MigrateContext.registries().createSerializationContext(NbtOps.INSTANCE);
        try {
            return DataComponentPatch.CODEC.parse(ops, encoded).getOrThrow();
        } catch (RuntimeException e) {
            failed("read", e);
            if (!(encoded instanceof CompoundTag all) || all.size() < 2) return DataComponentPatch.EMPTY;
            DataComponentPatch.Builder out = DataComponentPatch.builder();
            for (String key : all.getAllKeys()) {
                var one = new CompoundTag();
                one.put(key, all.get(key));
                try {
                    DataComponentPatch.CODEC.parse(ops, one).resultOrPartial(why -> failed("read " + key + " of", new IllegalStateException(why))).ifPresent(part -> {
                        for (var c : part.entrySet()) {
                            if (c.getValue().isEmpty()) out.remove(c.getKey());
                            else set(out, c.getKey(), c.getValue().get());
                        }
                    });
                } catch (RuntimeException unreadable) {
                    failed("read " + key + " of", unreadable);
                }
            }
            return out.build();
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> void set(DataComponentPatch.Builder builder, DataComponentType<T> type, Object value) {
        builder.set(type, (T) value);
    }

    public static void failed(String what, RuntimeException e) {
        if (FAILURES.incrementAndGet() <= 5) LoggerFactory.getLogger("LegacyConnector/Items").warn("Could not {} the components of a legacy stack: {}", what, e.toString());
    }
}
