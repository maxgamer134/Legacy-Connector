package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.Recipe;

/** Run-time side of {@code Shapes120Pass}: 1.20.2 to 1.20.4 shapes of interfaces that take a registry provider or a codec today. */
public final class Shapes120 {
    private Shapes120() {}

    /** NeoForge's {@code serializeNBT()} of 1.20.4, on one of the mod's objects or one of NeoForge's own. */
    @SuppressWarnings("unchecked")
    public static Tag serializeNbt(Object o) {
        if (o instanceof legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<?> old) return old.serializeNBT();
        return ((net.neoforged.neoforge.common.util.INBTSerializable<Tag>) o).serializeNBT(legacyconnector.v1_20_1.ForgeApi1201.registries());
    }

    @SuppressWarnings("unchecked")
    public static void deserializeNbt(Object o, Tag tag) {
        if (o instanceof legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<?> old) {
            ((legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable<Tag>) old).deserializeNBT(tag);
        } else {
            ((net.neoforged.neoforge.common.util.INBTSerializable<Tag>) o).deserializeNBT(legacyconnector.v1_20_1.ForgeApi1201.registries(), tag);
        }
    }

    /** The network form of a serializer that has {@code fromNetwork(buffer)} and {@code toNetwork(buffer, recipe)}. */
    public static StreamCodec<RegistryFriendlyByteBuf, Recipe<?>> streamCodec(Object serializer) {
        Method from = find(serializer, "fromNetwork", FriendlyByteBuf.class);
        Method to = find(serializer, "toNetwork", FriendlyByteBuf.class, Recipe.class);
        return StreamCodec.of((buffer, recipe) -> call(to, serializer, buffer, recipe), buffer -> (Recipe<?>) call(from, serializer, buffer));
    }

    private static Method find(Object serializer, String name, Class<?>... parameters) {
        try {
            Method m = org.kylebeep.legacyconnector.util.Declared.publicMethod(serializer.getClass(), name, parameters);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Legacy Connector: recipe serializer " + serializer.getClass().getName() + " has no " + name, e);
        }
    }

    private static Object call(Method method, Object on, Object... arguments) {
        try {
            return method.invoke(on, arguments);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime) throw runtime;
            if (e.getCause() instanceof Error error) throw error;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
