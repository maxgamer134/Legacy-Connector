package org.kylebeep.legacyconnector;

import sun.misc.Unsafe;

/** Objects made without their constructors (entities need a level), with the fields a test needs set by name. */
public final class Allocated {
    private Allocated() {}

    @SuppressWarnings("unchecked")
    public static <T> T of(Class<T> type) throws ReflectiveOperationException {
        var f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        try {
            return (T) ((Unsafe) f.get(null)).allocateInstance(type);
        } catch (InstantiationException e) {
            throw new AssertionError(e);
        }
    }

    public static void set(Object object, Class<?> owner, String field, Object value) throws ReflectiveOperationException {
        var f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Unsafe unsafe = (Unsafe) f.get(null);
        var declared = owner.getDeclaredField(field);
        long at = unsafe.objectFieldOffset(declared);
        if (declared.getType() == int.class) unsafe.putInt(object, at, (Integer) value);
        else if (declared.getType() == boolean.class) unsafe.putBoolean(object, at, (Boolean) value);
        else if (declared.getType() == float.class) unsafe.putFloat(object, at, (Float) value);
        else if (declared.getType().isPrimitive()) throw new IllegalArgumentException(declared + ": only int, float and boolean");
        else unsafe.putObject(object, at, value);
    }

    /** The hit box of a multi-part entity that asks {@code face}. */
    public static org.kylebeep.legacyconnector.core.host.LegacyPartEntity part(org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face face)
            throws ReflectiveOperationException {
        var part = of(org.kylebeep.legacyconnector.core.host.LegacyPartEntity.class);
        set(part, org.kylebeep.legacyconnector.core.host.LegacyPartEntity.class, "face", face);
        return part;
    }

    /** A modern entity standing at the block whose legacy view is {@code legacy}, whichever version that is. */
    public static net.minecraft.world.entity.Entity standingFor(Object legacy, net.minecraft.core.BlockPos at) throws ReflectiveOperationException {
        var face = (org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face) java.lang.reflect.Proxy.newProxyInstance(Allocated.class.getClassLoader(),
                new Class<?>[] {org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face.class}, (p, m, a) -> m.getName().equals("legacy") ? legacy : null);
        var part = part(face);
        set(part, net.minecraft.world.entity.Entity.class, "blockPosition", at);
        return part;
    }

    /** Gives {@code to} the value {@code from} has in the field, final or not. */
    public static void copy(Object from, Object to, java.lang.reflect.Field field) throws ReflectiveOperationException {
        var f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Unsafe unsafe = (Unsafe) f.get(null);
        long at = unsafe.objectFieldOffset(field);
        Class<?> t = field.getType();
        if (!t.isPrimitive()) unsafe.putObject(to, at, unsafe.getObject(from, at));
        else if (t == boolean.class) unsafe.putBoolean(to, at, unsafe.getBoolean(from, at));
        else if (t == byte.class) unsafe.putByte(to, at, unsafe.getByte(from, at));
        else if (t == short.class) unsafe.putShort(to, at, unsafe.getShort(from, at));
        else if (t == char.class) unsafe.putChar(to, at, unsafe.getChar(from, at));
        else if (t == int.class) unsafe.putInt(to, at, unsafe.getInt(from, at));
        else if (t == long.class) unsafe.putLong(to, at, unsafe.getLong(from, at));
        else if (t == float.class) unsafe.putFloat(to, at, unsafe.getFloat(from, at));
        else unsafe.putDouble(to, at, unsafe.getDouble(from, at));
    }

    /** A server level that knows nothing but the generator of its chunks. */
    public static net.minecraft.server.level.ServerLevel withGenerator(net.minecraft.world.level.chunk.ChunkGenerator generator) throws ReflectiveOperationException {
        var level = of(net.minecraft.server.level.ServerLevel.class);
        var chunks = of(net.minecraft.server.level.ServerChunkCache.class);
        var map = of(net.minecraft.server.level.ChunkMap.class);
        set(map, net.minecraft.server.level.ChunkMap.class, "worldGenContext",
                new net.minecraft.world.level.chunk.status.WorldGenContext(level, generator, null, null, null));
        set(chunks, net.minecraft.server.level.ServerChunkCache.class, "chunkMap", map);
        set(level, net.minecraft.server.level.ServerLevel.class, "chunkSource", chunks);
        return level;
    }
}
