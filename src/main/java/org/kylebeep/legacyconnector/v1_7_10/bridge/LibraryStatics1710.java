package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.StaticFields;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Static content fields of a 1.7.10 mod that is kept only as a class library (a native successor replaces it, so it never runs): its
 * {@code public static Item/Block/Fluid} fields stay null, and add-ons that read them fail. Each field a table names is filled with the
 * legacy view of the native object of that id: the item ({@link ItemBridge#legacyItemOf}), the block's default state
 * ({@link BlockBridge#legacyBlock}) or the fluid ({@link FluidBridge#legacyFor}). Only empty fields whose type accepts the view are
 * written; a missing class, field or native id is counted and left alone. The tables live with the compat code of the mod they describe.
 */
public final class LibraryStatics1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/LibraryStatics");

    private LibraryStatics1710() {}

    /** Filled, already set, missing (no class, field, native object or a type that does not fit). */
    public record Result(int filled, int kept, int missing) {}

    /**
     * Fills the fields of the library classes: class name to (field name to native id). Runs before the add-ons' preInit, after the native
     * registries are complete.
     */
    public static Result fill(ClassLoader loader, Map<String, Map<String, Identifier>> table) {
        int filled = 0, kept = 0, missing = 0;
        for (var cls : table.entrySet()) {
            Class<?> owner;
            try {
                owner = Class.forName(cls.getKey(), true, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                missing += cls.getValue().size();
                LOG.debug("Library class {} is not there: {}", cls.getKey(), e.toString());
                continue;
            }
            for (var e : cls.getValue().entrySet()) {
                try {
                    Field f = owner.getField(e.getKey());
                    if (!Modifier.isStatic(f.getModifiers())) {
                        missing++;
                        continue;
                    }
                    if (f.get(null) != null) {
                        kept++;
                        continue;
                    }
                    Object view = view(f.getType(), e.getValue());
                    if (view == null || !f.getType().isInstance(view)) {
                        missing++;
                        continue;
                    }
                    StaticFields.set(f, view);
                    filled++;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    missing++;
                    LOG.debug("Could not fill {}.{}: {}", cls.getKey(), e.getKey(), ex.toString());
                }
            }
        }
        return new Result(filled, kept, missing);
    }

    /** The legacy view of the native object of {@code id} that a field of {@code type} can hold, or null. */
    public static Object view(Class<?> type, Identifier id) {
        if (Fluid.class.isAssignableFrom(type)) {
            var fluid = BuiltInRegistries.FLUID.getOptional(id).orElse(null);
            return fluid == null ? null : FluidBridge.legacyFor(fluid);
        }
        if (Block.class.isAssignableFrom(type)) {
            var block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            return block == null ? null : BlockBridge.legacyBlock(block.defaultBlockState());
        }
        if (Item.class.isAssignableFrom(type)) {
            var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            return item == null ? null : ItemBridge.legacyItemOf(new net.minecraft.world.item.ItemStack(item));
        }
        return null;
    }
}
