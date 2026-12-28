package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.advancements.criterion.MinMaxBounds;
import net.minecraft.util.GsonHelper;

/**
 * {@code MinMaxBounds} as a 1.20.1 mod extends it: an abstract class there (nullable {@code min}/{@code max} fields, a {@code (min, max)} constructor,
 * {@code fromJson}/{@code fromReader} helpers with the {@code BoundsFactory} interfaces below), an interface of {@code Optional} accessors in 1.21.1.
 * A mod class extending {@code MinMaxBounds} extends this instead (Mc1201Migration); it is still a 1.21.1 {@code MinMaxBounds}. The two factory
 * interfaces replace the 1.20.1 ones in mod code (mc-classes.tsv); their methods keep the 1.20.1 nullable arguments.
 */
public abstract class LegacyMinMaxBounds<T extends Number> implements MinMaxBounds<T> {
    protected final T min;
    protected final T max;

    protected LegacyMinMaxBounds(T min, T max) {
        this.min = min;
        this.max = max;
    }

    @Override
    public Optional<T> min() {
        return Optional.ofNullable(min);
    }

    @Override
    public Optional<T> max() {
        return Optional.ofNullable(max);
    }

    public T getMin() {
        return min;
    }

    public T getMax() {
        return max;
    }

    @Override
    public boolean isAny() {
        return min == null && max == null;
    }

    /** 1.20.1: null for any bounds, the number for a point, else an object with the bounds that are set. */
    public JsonElement serializeToJson() {
        if (isAny()) return JsonNull.INSTANCE;
        if (min != null && min.equals(max)) return new JsonPrimitive(min);
        JsonObject o = new JsonObject();
        if (min != null) o.addProperty("min", min);
        if (max != null) o.addProperty("max", max);
        return o;
    }

    /** 1.20.1 {@code MinMaxBounds.fromJson}: {@code any} for a missing or null element, a point for a number, else the object's {@code min}/{@code max}. */
    public static <T extends Number, R extends MinMaxBounds<T>> R fromJson(JsonElement json, R any, BiFunction<JsonElement, String, T> parse,
            BoundsFactory<T, R> factory) {
        if (json == null || json.isJsonNull()) return any;
        if (GsonHelper.isNumberValue(json)) {
            T point = parse.apply(json, "value");
            return factory.create(point, point);
        }
        JsonObject o = GsonHelper.convertToJsonObject(json, "value");
        T lo = o.has("min") ? parse.apply(o.get("min"), "min") : null;
        T hi = o.has("max") ? parse.apply(o.get("max"), "max") : null;
        return factory.create(lo, hi);
    }

    /** 1.20.1 {@code MinMaxBounds.fromReader}: 1.21.1's parser, with the factory's nullable arguments. */
    public static <T extends Number, R extends MinMaxBounds<T>> R fromReader(StringReader reader, BoundsFromReaderFactory<T, R> factory,
            Function<String, T> valueFactory, Supplier<DynamicCommandExceptionType> errors, Function<T, T> formatter) throws CommandSyntaxException {
        MinMaxBounds.BoundsFromReaderFactory<T, R> modern = (r, lo, hi) -> factory.create(r, lo.orElse(null), hi.orElse(null));
        return MinMaxBounds.<T, R>fromReader(reader, modern, valueFactory, errors, formatter);
    }

    /** 1.20.1 {@code MinMaxBounds.BoundsFactory}. */
    @FunctionalInterface
    public interface BoundsFactory<T extends Number, R extends MinMaxBounds<T>> {
        R create(T min, T max);
    }

    /** 1.20.1 {@code MinMaxBounds.BoundsFromReaderFactory}. */
    @FunctionalInterface
    public interface BoundsFromReaderFactory<T extends Number, R extends MinMaxBounds<T>> {
        R create(StringReader reader, T min, T max) throws CommandSyntaxException;
    }
}
