package org.kylebeep.legacyconnector.fabric.v1_16_5;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** Fabric API 1.16.5's {@code FabricKeyBinding} (dropped with 1.17): a key mapping made by a builder from an id. */
public final class LegacyKeyBinding extends KeyMapping {
    private LegacyKeyBinding(String name, InputConstants.Type type, int code, String category) {
        super(name, type, code, category);
    }

    public static final class Builder {
        private final Identifier id;
        private final InputConstants.Type type;
        private final int code;
        private final String category;

        private Builder(Identifier id, InputConstants.Type type, int code, String category) {
            this.id = id;
            this.type = type;
            this.code = code;
            this.category = category;
        }

        public static Builder create(Identifier id, InputConstants.Type type, int code, String category) {
            return new Builder(id, type, code, category);
        }

        public LegacyKeyBinding build() {
            return new LegacyKeyBinding("key." + id.getNamespace() + "." + id.getPath(), type, code, category);
        }
    }
}
