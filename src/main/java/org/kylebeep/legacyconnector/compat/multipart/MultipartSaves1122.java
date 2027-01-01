package org.kylebeep.legacyconnector.compat.multipart;

import java.lang.reflect.InvocationTargetException;
import java.util.Locale;
import java.util.function.BiConsumer;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122;

/**
 * Microblocks of Forge Multipart (1.12.2) in worlds and item stacks that an earlier build of the layer saved. The mod names a material by the text of its block
 * state; that build gave vanilla's plain blocks a property 1.12.2 never had, so a gold cover was saved as {@code minecraft:gold_block[meta=0]}. The mod's own list
 * of renamed materials reads that name on; without it such a part comes back as stone.
 */
public final class MultipartSaves1122 {
    private MultipartSaves1122() {}

    public static void afterPostInit(Class<?> mod) {
        try {
            var rename = Class.forName("codechicken.microblock.MicroMaterialRegistry", true, mod.getClassLoader()).getMethod("remapName", String.class, String.class);
            renames((saved, now) -> {
                try {
                    rename.invoke(null, saved, now);
                } catch (IllegalAccessException | InvocationTargetException e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Compat").warn("Microblocks of plain blocks that an earlier build saved may come back as stone: {}", e.toString());
        }
    }

    static void renames(BiConsumer<String, String> to) {
        for (String field : Vanilla1122.PLAIN) {
            String name = "minecraft:" + field.toLowerCase(Locale.ROOT);
            for (int meta = 0; meta < 16; meta++) to.accept(name + "[meta=" + meta + "]", name);
        }
    }
}
