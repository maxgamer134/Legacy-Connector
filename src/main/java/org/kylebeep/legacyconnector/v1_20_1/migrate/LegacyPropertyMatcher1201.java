package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.StateHolder;

/**
 * 1.20.1's {@code StatePropertiesPredicate.PropertyMatcher} with its two kinds, {@code ExactPropertyMatcher(name, value)} and
 * {@code RangedPropertyMatcher(name, min, max)} (either bound null when open). 1.21.1 keeps one record of a name and a value matcher, so a mod that
 * builds, inspects or casts matchers (a codec of its own over the old classes) gets these, and {@link #toModern}/{@link #of} convert where they meet
 * a 1.21.1 predicate ({@code new StatePropertiesPredicate(list)}, its {@code properties} field).
 */
public abstract class LegacyPropertyMatcher1201 {
    private final String name;

    protected LegacyPropertyMatcher1201(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    /** The 1.21.1 matcher that checks the same thing. */
    public abstract StatePropertiesPredicate.PropertyMatcher toModern();

    /** 1.20.1's JSON value of the property: the exact string, or an object with "min" and/or "max". */
    public abstract JsonElement toJson();

    public <S extends StateHolder<?, S>> boolean match(StateDefinition<?, S> definition, S state) {
        return toModern().match(definition, state);
    }

    /** 1.20.1's {@code checkState(definition, onError)}: reports the name when the block has no such property. */
    public void checkState(StateDefinition<?, ?> definition, Consumer<String> onError) {
        if (definition.getProperty(name) == null) onError.accept(name);
    }

    /** A 1.21.1 matcher as the 1.20.1 kind it corresponds to. */
    public static LegacyPropertyMatcher1201 of(StatePropertiesPredicate.PropertyMatcher modern) {
        if (modern.valueMatcher() instanceof StatePropertiesPredicate.RangedMatcher ranged) {
            return new Ranged(modern.name(), ranged.minValue().orElse(null), ranged.maxValue().orElse(null));
        }
        if (modern.valueMatcher() instanceof StatePropertiesPredicate.ExactMatcher exact) return new Exact(modern.name(), exact.value());
        throw new IllegalArgumentException("Unknown state property matcher " + modern);
    }

    /** The matchers of a 1.21.1 predicate, as 1.20.1's list. */
    public static List<LegacyPropertyMatcher1201> listOf(StatePropertiesPredicate predicate) {
        List<LegacyPropertyMatcher1201> out = new ArrayList<>(predicate.properties().size());
        for (StatePropertiesPredicate.PropertyMatcher m : predicate.properties()) out.add(of(m));
        return out;
    }

    /**
     * 1.20.1's {@code StatePropertiesPredicate.Builder.matchers}, a list a mod adds its own matchers to (a range it builds itself): a view of 1.21.1's
     * builder, which takes additions at its end.
     */
    public static List<Object> builderMatchers(StatePropertiesPredicate.Builder builder) {
        return new AbstractList<Object>() {
            @Override
            public Object get(int index) {
                return of(builder.matchers.build().get(index));
            }

            @Override
            public int size() {
                return builder.matchers.build().size();
            }

            @Override
            public boolean add(Object matcher) {
                builder.matchers.add(matcher instanceof LegacyPropertyMatcher1201 legacy ? legacy.toModern() : (StatePropertiesPredicate.PropertyMatcher) matcher);
                return true;
            }
        };
    }

    /** {@code new StatePropertiesPredicate(list)} with 1.20.1 matchers (1.21.1 ones in the list pass as they are). */
    public static StatePropertiesPredicate predicate(List<?> matchers) {
        List<StatePropertiesPredicate.PropertyMatcher> out = new ArrayList<>(matchers.size());
        for (Object m : matchers) {
            if (m instanceof LegacyPropertyMatcher1201 legacy) out.add(legacy.toModern());
            else if (m instanceof StatePropertiesPredicate.PropertyMatcher modern) out.add(modern);
            else throw new IllegalArgumentException("Not a state property matcher: " + m);
        }
        return new StatePropertiesPredicate(out);
    }

    /** 1.20.1's {@code ExactPropertyMatcher}: the property's value is the given string. */
    public static final class Exact extends LegacyPropertyMatcher1201 {
        public final String value;

        public Exact(String name, String value) {
            super(name);
            this.value = value;
        }

        @Override
        public StatePropertiesPredicate.PropertyMatcher toModern() {
            return new StatePropertiesPredicate.PropertyMatcher(getName(), new StatePropertiesPredicate.ExactMatcher(value));
        }

        @Override
        public JsonElement toJson() {
            return new JsonPrimitive(value);
        }
    }

    /** 1.20.1's {@code RangedPropertyMatcher}: the property's value lies between the bounds (null = open). */
    public static final class Ranged extends LegacyPropertyMatcher1201 {
        @Nullable public final String minValue;
        @Nullable public final String maxValue;

        public Ranged(String name, @Nullable String minValue, @Nullable String maxValue) {
            super(name);
            this.minValue = minValue;
            this.maxValue = maxValue;
        }

        @Override
        public StatePropertiesPredicate.PropertyMatcher toModern() {
            return new StatePropertiesPredicate.PropertyMatcher(getName(),
                    new StatePropertiesPredicate.RangedMatcher(Optional.ofNullable(minValue), Optional.ofNullable(maxValue)));
        }

        @Override
        public JsonElement toJson() {
            JsonObject o = new JsonObject();
            if (minValue != null) o.addProperty("min", minValue);
            if (maxValue != null) o.addProperty("max", maxValue);
            return o;
        }
    }
}
