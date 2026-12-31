package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.StringConcatFactory;
import java.lang.invoke.StringConcatException;

/**
 * The text of an object whose static type says nothing about items ({@code Object.toString()}, {@code String.valueOf(Object)}, Java's string
 * concatenation, {@code String.format}): an item answers its 1.20.1 name ({@code RoundCompat.itemName}), anything else its own text. These run in every legacy class of the
 * in-place pipeline, mixin config plugins included, which run before the mixin configs are prepared: a game class resolved there is loaded too early
 * and every mixin targeting it fails ("loaded too early"). So this class names no game class: an item is recognised by the name of a class in its
 * class's superclass chain, and {@code RoundCompat} (whose static state holds game classes) is reached only for an item, when the game is loaded.
 */
public final class ObjectNames1201 {
    private ObjectNames1201() {}

    private static final String ITEM = "net.minecraft.world.item.Item";
    /** 1.20.1's {@code ItemStack.toString()} was {@code count + " " + item}, with the item's 1.20.1 text; a final class, so compared by name. */
    private static final String STACK = "net.minecraft.world.item.ItemStack";

    /** Whether instances of a class are items (the class is {@code Item} or extends it), without loading {@code Item}. */
    private static final ClassValue<Boolean> IS_ITEM = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (c.getName().equals(ITEM)) return true;
            }
            return false;
        }
    };

    static boolean isItem(Object object) {
        return object != null && IS_ITEM.get(object.getClass());
    }

    static boolean isStack(Object object) {
        return object != null && object.getClass().getName().equals(STACK);
    }

    /**
     * {@code object.toString()} called on a receiver typed {@code Object}: an item answers its 1.20.1 name, an item stack its 1.20.1 text, anything
     * else its own text.
     */
    public static String objectName(Object object) {
        if (isItem(object)) return RoundCompat.itemNameOf(object);
        return isStack(object) ? RoundCompat.stackNameOf(object) : object.toString();
    }

    /** {@code String.valueOf(object)}: {@link #objectName}, and "null" for null as before. */
    public static String stringOf(Object object) {
        return object == null ? "null" : objectName(object);
    }

    /** {@code builder.append(object)}, Java's string concatenation up to version 8. */
    public static StringBuilder append(StringBuilder builder, Object object) {
        return builder.append(stringOf(object));
    }

    public static StringBuffer append(StringBuffer buffer, Object object) {
        return buffer.append(stringOf(object));
    }

    /** {@code Objects.toString(object, otherwise)}. */
    public static String stringOf(Object object, String otherwise) {
        return object == null ? otherwise : objectName(object);
    }

    /** {@code String.format(format, arguments)}: items and item stacks among the arguments become their 1.20.1 text. */
    public static String format(String format, Object[] arguments) {
        return String.format(format, texts(arguments));
    }

    public static String format(java.util.Locale locale, String format, Object[] arguments) {
        return String.format(locale, format, texts(arguments));
    }

    private static Object[] texts(Object[] arguments) {
        if (arguments == null) return null;
        Object[] out = arguments;
        for (int i = 0; i < arguments.length; i++) {
            if (!isItem(arguments[i]) && !isStack(arguments[i])) continue;
            if (out == arguments) out = java.util.Arrays.copyOf(arguments, arguments.length, Object[].class);
            out[i] = objectName(arguments[i]);
        }
        return out;
    }

    private static final MethodHandle STRING_OF;

    static {
        try {
            STRING_OF = MethodHandles.lookup().findStatic(ObjectNames1201.class, "stringOf", MethodType.methodType(String.class, Object.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * The bootstrap of Java's string concatenation ({@code StringConcatFactory.makeConcatWithConstants}) for a site with an argument that may be an
     * item (typed {@code Object}, an interface, or a class of the item hierarchy): such arguments become text through {@link #stringOf} first, as
     * 1.20.1's {@code Item.toString} answered. Other arguments are untouched.
     */
    public static CallSite concat(MethodHandles.Lookup lookup, String name, MethodType type, String recipe, Object... constants)
            throws StringConcatException {
        MethodHandle[] filters = new MethodHandle[type.parameterCount()];
        MethodType plain = type;
        boolean any = false;
        for (int i = 0; i < filters.length; i++) {
            Class<?> p = type.parameterType(i);
            if (!mayBeItem(p)) continue;
            filters[i] = STRING_OF.asType(MethodType.methodType(String.class, p));
            plain = plain.changeParameterType(i, String.class);
            any = true;
        }
        MethodHandle target = StringConcatFactory.makeConcatWithConstants(lookup, name, plain, recipe, constants).getTarget();
        if (any) target = MethodHandles.filterArguments(target, 0, filters);
        return new ConstantCallSite(target);
    }

    /** Whether a value of a static type may be an item or a stack: {@code Object}, an interface outside the JDK, the item hierarchy, {@code ItemStack}. */
    static boolean mayBeItem(Class<?> p) {
        if (p.isPrimitive() || p.isArray()) return false;
        if (p == Object.class) return true;
        if (p.isInterface()) return !p.getName().startsWith("java.");
        return IS_ITEM.get(p) || p.getName().equals(STACK);
    }
}
