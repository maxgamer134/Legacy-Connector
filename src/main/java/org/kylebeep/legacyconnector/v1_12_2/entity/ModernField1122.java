package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.lang.reflect.Field;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * One private field of a game class that holds what a field of a 1.12.2 class held: the shim's {@code mcc$get$} accessors read and write it,
 * so animation and mod code that looks into vanilla entities sees the running values. Looked up at the first use; a field the game no longer
 * has under that name reads as 0 and ignores writes (logged once).
 */
public final class ModernField1122 {
    private final Class<?> owner;
    private final String name;
    private boolean searched;
    private Field field;

    public ModernField1122(Class<?> owner, String name) {
        this.owner = owner;
        this.name = name;
    }

    private synchronized Field field() {
        if (!searched) {
            searched = true;
            try {
                field = ObfuscationReflectionHelper.findField(owner, name);
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Fields").warn("The game has no field {}.{}; legacy code reads 0", owner.getName(), name);
            }
        }
        return field;
    }

    /** Whether the game still has the field. */
    public boolean present() {
        return field() != null;
    }

    @Override
    public String toString() {
        return owner.getName() + "." + name;
    }

    /** Whether the game has the field with that primitive type. */
    public boolean is(Class<?> type) {
        Field f = field();
        return f != null && f.getType() == type;
    }

    public int getInt(Object o) {
        return get(o) instanceof Number n ? n.intValue() : 0;
    }

    public long getLong(Object o) {
        return get(o) instanceof Number n ? n.longValue() : 0L;
    }

    public float getFloat(Object o) {
        return get(o) instanceof Number n ? n.floatValue() : 0.0F;
    }

    public boolean getBoolean(Object o) {
        return get(o) instanceof Boolean b && b;
    }

    /** A field that holds no number: its value, or null. */
    public Object getObject(Object o) {
        return get(o);
    }

    private Object get(Object o) {
        Field f = field();
        try {
            return f == null ? null : f.get(o);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** Writes a field that holds no number. */
    public void setObject(Object o, Object value) {
        Field f = field();
        try {
            if (f != null && f.getType().isInstance(value)) f.set(o, value);
        } catch (IllegalAccessException e) {
            // keeps the game's value
        }
    }

    public void setBoolean(Object o, boolean value) {
        Field f = field();
        try {
            if (f != null && f.getType() == boolean.class) f.setBoolean(o, value);
        } catch (IllegalAccessException e) {
            // keeps the game's value
        }
    }

    /** Writes the number in the type of the game's field. */
    public void set(Object o, Number value) {
        Field f = field();
        if (f == null) return;
        try {
            Class<?> t = f.getType();
            if (t == int.class) f.setInt(o, value.intValue());
            else if (t == long.class) f.setLong(o, value.longValue());
            else if (t == float.class) f.setFloat(o, value.floatValue());
            else if (t == double.class) f.setDouble(o, value.doubleValue());
        } catch (IllegalAccessException e) {
            // keeps the game's value
        }
    }
}
