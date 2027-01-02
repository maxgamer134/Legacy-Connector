package legacyconnector.v1_20_1.net.minecraftforge.common.util;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Forge 1.20.1's builder of a compound tag ({@code CompoundTag.builder().put(...).build()}). */
public interface INBTBuilder {
    default Builder nbt() {
        return new Builder();
    }

    final class Builder {
        private final CompoundTag tag = new CompoundTag();

        public Builder put(String key, Tag value) {
            tag.put(key, value);
            return this;
        }

        public Builder put(String key, byte value) {
            tag.putByte(key, value);
            return this;
        }

        public Builder put(String key, short value) {
            tag.putShort(key, value);
            return this;
        }

        public Builder put(String key, int value) {
            tag.putInt(key, value);
            return this;
        }

        public Builder put(String key, long value) {
            tag.putLong(key, value);
            return this;
        }

        public Builder put(String key, UUID value) {
            tag.putUUID(key, value);
            return this;
        }

        public Builder put(String key, float value) {
            tag.putFloat(key, value);
            return this;
        }

        public Builder put(String key, double value) {
            tag.putDouble(key, value);
            return this;
        }

        public Builder put(String key, String value) {
            tag.putString(key, value);
            return this;
        }

        public Builder put(String key, byte[] value) {
            tag.putByteArray(key, value);
            return this;
        }

        public Builder put(String key, int[] value) {
            tag.putIntArray(key, value);
            return this;
        }

        public Builder put(String key, long[] value) {
            tag.putLongArray(key, value);
            return this;
        }

        public Builder put(String key, boolean value) {
            tag.putBoolean(key, value);
            return this;
        }

        public CompoundTag build() {
            return tag;
        }
    }
}
