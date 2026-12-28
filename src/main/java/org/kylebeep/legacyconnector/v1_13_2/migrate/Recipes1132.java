package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeSerializer;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.slf4j.LoggerFactory;

/** 1.13's {@code RecipeSerializers}: a serializer knew its own name ({@code getName()}) and was registered alone. */
public final class Recipes1132 {
    private static final Map<Object, String> NAMES = Collections.synchronizedMap(new WeakHashMap<>());

    private Recipes1132() {}

    /** A 1.13 serializer class with {@code getName()} (Forge 25 typed it as a location). */
    public interface Named {
        Identifier getName();
    }

    /** After {@code new RecipeSerializers.SimpleSerializer(name, factory)}. */
    public static void named(Object serializer, Object name, Object factory) {
        NAMES.put(serializer, (String) name);
    }

    /** {@code RecipeSerializers.register(serializer)}. */
    public static RecipeSerializer<?> register(RecipeSerializer<?> serializer) {
        String simple = NAMES.get(serializer);
        Identifier name = simple != null ? Identifier.parse(simple) : serializer instanceof Named named ? named.getName() : null;
        if (name == null) {
            LoggerFactory.getLogger("LegacyConnector/1.13.2").error("Recipe serializer {} has no name and is not registered", serializer.getClass().getName());
            return serializer;
        }
        return MiscCompat.registerLate(BuiltInRegistries.RECIPE_SERIALIZER, name, serializer);
    }
}
