package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.electronwill.nightconfig.core.Config;
import java.lang.reflect.Field;
import legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe.UnsafeHacks;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Private fields of Forge's {@code ForgeConfigSpec} that NeoForge's {@code ModConfigSpec} has under another name or as another type, for mods that build
 * their own spec from a builder's insides by reflection ({@code $get$}/{@code $set$} rows, {@link FieldAccessRows1201}).
 */
public final class ConfigFields1201 {
    private ConfigFields1201() {}

    private static final class Fields {
        static final Field SPEC = field(ModConfigSpec.Builder.class, "spec");
        static final Field RESTART = field(ModConfigSpec.ValueSpec.class, "restartType");

        private static Field field(Class<?> owner, String name) {
            try {
                return owner.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                throw new IllegalStateException("Legacy Connector: " + owner.getName() + "." + name, e);
            }
        }
    }

    /** {@code ForgeConfigSpec.Builder.storage}: the value specs defined so far, by path; the builder's own object, as Forge's was. */
    public static Config storage(ModConfigSpec.Builder builder) {
        return UnsafeHacks.getField(Fields.SPEC, java.util.Objects.requireNonNull(builder));
    }

    /** {@code ForgeConfigSpec.ValueSpec.worldRestart}: NeoForge says which kind of restart a change needs. */
    public static boolean worldRestart(ModConfigSpec.ValueSpec spec) {
        ModConfigSpec.RestartType type = spec.restartType();
        return type != null && type != ModConfigSpec.RestartType.NONE;
    }

    /** A write of that field; a value spec made without its constructor has no kind before it. */
    public static void setWorldRestart(ModConfigSpec.ValueSpec spec, boolean worldRestart) {
        if (worldRestart && worldRestart(spec)) return;   // a game restart is one of the world too
        UnsafeHacks.setField(Fields.RESTART, java.util.Objects.requireNonNull(spec), worldRestart ? ModConfigSpec.RestartType.WORLD : ModConfigSpec.RestartType.NONE);
    }
}
