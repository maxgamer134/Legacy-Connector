package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.MapMaker;
import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.criterion.EffectsChangedTrigger;
import net.minecraft.advancements.criterion.MobEffectsPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;

/**
 * Fields of the advancement classes read and written by reflection, in the shape they had to 1.20.1: a value or null where 1.20.2 took an {@code Optional},
 * the requirements as arrays, the criteria of a builder and the effects of a predicate as maps a mod changes in place.
 */
public final class AdvancementFields1201 {
    /** The effects a mod got of a predicate, which it may have changed (weak identity keys). */
    private static final Map<MobEffectsPredicate, Map<MobEffect, MobEffectsPredicate.MobEffectInstancePredicate>> EFFECTS = new MapMaker().weakKeys().makeMap();

    private AdvancementFields1201() {}

    /** What {@code Field.get} answered, as the old field held it. */
    public static Object old(Field field, Object target, Object value) {
        if (value instanceof Optional<?> o) value = o.orElse(null);
        if (value instanceof AdvancementRequirements r) return names(r);
        if (value instanceof ImmutableMap.Builder<?, ?> && target instanceof Advancement.Builder b) return criteria(b);
        return value;
    }

    /** The value for {@code Field.set}, as the field holds it now. */
    public static Object current(Field field, Object value) {
        if (value instanceof String[][] names) value = requirements(names);
        return field.getType() == Optional.class && !(value instanceof Optional) ? Optional.ofNullable(value) : value;
    }

    static String[][] names(AdvancementRequirements requirements) {
        return requirements.requirements().stream().map(any -> any.toArray(new String[0])).toArray(String[][]::new);
    }

    static AdvancementRequirements requirements(String[][] names) {
        return new AdvancementRequirements(Arrays.stream(names).map(List::of).toList());
    }

    /** {@code MobEffectsPredicate.effects}: by effect, not by holder. */
    public static Map<MobEffect, MobEffectsPredicate.MobEffectInstancePredicate> effects(MobEffectsPredicate predicate) {
        return EFFECTS.computeIfAbsent(predicate, p -> {
            Map<MobEffect, MobEffectsPredicate.MobEffectInstancePredicate> out = new LinkedHashMap<>();
            p.effectMap().forEach((effect, wanted) -> out.put(effect.value(), wanted));
            return out;
        });
    }

    /** The criteria with the predicates a mod changed the effects of. */
    static Map<String, Criterion<?>> changed(Map<String, Criterion<?>> criteria) {
        Map<String, Criterion<?>> out = null;
        for (var e : criteria.entrySet()) {
            if (!(e.getValue().triggerInstance() instanceof EffectsChangedTrigger.TriggerInstance t) || t.effects().isEmpty()) continue;
            var effects = EFFECTS.get(t.effects().get());
            if (effects == null) continue;
            Map<Holder<MobEffect>, MobEffectsPredicate.MobEffectInstancePredicate> now = new LinkedHashMap<>();
            effects.forEach((effect, wanted) -> now.put(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect), wanted));
            if (now.equals(t.effects().get().effectMap())) continue;
            if (out == null) out = new LinkedHashMap<>(criteria);
            out.put(e.getKey(), CriteriaTriggers.EFFECTS_CHANGED.createCriterion(
                    new EffectsChangedTrigger.TriggerInstance(t.player(), Optional.of(new MobEffectsPredicate(now)), t.source())));
        }
        return out == null ? criteria : out;
    }

    /** {@code Advancement.Builder.getCriteria()}: the builder's own map, so what a mod puts there or takes out is built. */
    static Map<String, Criterion<?>> criteria(Advancement.Builder builder) {
        return new Criteria(builder);
    }

    private static final class Criteria extends AbstractMap<String, Criterion<?>> {
        private final Advancement.Builder builder;

        Criteria(Advancement.Builder builder) {
            this.builder = builder;
        }

        private Map<String, Criterion<?>> now() {
            return new LinkedHashMap<>(builder.criteria.buildKeepingLast());
        }

        private void set(Map<String, Criterion<?>> all) {
            builder.criteria = ImmutableMap.<String, Criterion<?>>builder().putAll(all);
        }

        @Override
        public Criterion<?> get(Object key) {
            return now().get(key);
        }

        @Override
        public boolean containsKey(Object key) {
            return now().containsKey(key);
        }

        @Override
        public Criterion<?> put(String key, Criterion<?> value) {
            Map<String, Criterion<?>> all = now();
            Criterion<?> before = all.put(key, value);
            set(all);
            return before;
        }

        @Override
        public Criterion<?> remove(Object key) {
            Map<String, Criterion<?>> all = now();
            Criterion<?> before = all.remove(key);
            if (before != null) set(all);
            return before;
        }

        @Override
        public void clear() {
            set(Map.of());
        }

        @Override
        public Set<Entry<String, Criterion<?>>> entrySet() {
            Map<String, Criterion<?>> all = now();
            return new AbstractSet<>() {
                @Override
                public int size() {
                    return all.size();
                }

                @Override
                public Iterator<Entry<String, Criterion<?>>> iterator() {
                    Iterator<Entry<String, Criterion<?>>> i = all.entrySet().iterator();
                    return new Iterator<>() {
                        @Override
                        public boolean hasNext() {
                            return i.hasNext();
                        }

                        @Override
                        public Entry<String, Criterion<?>> next() {
                            return i.next();
                        }

                        @Override
                        public void remove() {
                            i.remove();
                            set(all);
                        }
                    };
                }
            };
        }
    }
}
