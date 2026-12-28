package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import legacyconnector.v1_20_1.Early1201;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.criterion.EffectsChangedTrigger;
import net.minecraft.advancements.criterion.ImpossibleTrigger;
import net.minecraft.advancements.criterion.MobEffectsPredicate;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The 1.16 to 1.20.1 advancement reader mods' mixins move to: it hands on what the game read, and what a mod answers there loads. */
class AdvancementJson1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Criterion<?> impossible() {
        return CriteriaTriggers.IMPOSSIBLE.createCriterion(new ImpossibleTrigger.TriggerInstance());
    }

    @Test
    void theOldReaderAnswersTheAdvancementTheGameRead() {
        Identifier id = Identifier.fromNamespaceAndPath("test", "one"), parent = Identifier.fromNamespaceAndPath("test", "root");
        AdvancementHolder read = Advancement.Builder.advancement().parent(parent).addCriterion("a", impossible()).addCriterion("b", impossible()).sendsTelemetryEvent().build(id);
        assertSame(read, AdvancementJson1201.built(Map.of(id, read), Map.of(id, new JsonObject()), AdvancementJson1201::fromJson).get(id));
        assertSame(read, AdvancementJson1201.built(Map.of(id, read), Map.of(), AdvancementJson1201::fromJson).get(id), "one that another mod added without a file");
        Map<Identifier, AdvancementHolder> all = Map.of(id, read);
        assertSame(all, AdvancementJson1201.built(all, Map.of()), "no mod changed the reader");
    }

    @Test
    void whatAModBuildsThereLoads() {
        Identifier id = Identifier.fromNamespaceAndPath("test", "one"), bad = Identifier.fromNamespaceAndPath("test", "bad");
        AdvancementHolder read = Advancement.Builder.advancement().addCriterion("a", impossible()).sendsTelemetryEvent().build(id);
        AdvancementHolder other = Advancement.Builder.advancement().addCriterion("a", impossible()).build(bad);
        var built = AdvancementJson1201.built(Map.of(id, read, bad, other), Map.of(), (json, context) -> {
            if (context.getAdvancementId().equals(bad)) throw new IllegalStateException("a mod's change fails");
            Map<String, Criterion<?>> criteria = new HashMap<>(read.value().criteria());
            criteria.put("b", impossible());
            // 1.16's constructor, through the call row
            return AdvancementJson1201.newBuilder(null, null, read.value().rewards(), criteria, new String[][] {{"a", "b"}});
        });
        assertEquals(java.util.Set.of("a", "b"), built.get(id).value().criteria().keySet());
        assertEquals(List.of(List.of("a", "b")), built.get(id).value().requirements().requirements());
        assertTrue(built.get(id).value().sendsTelemetryEvent());
        assertSame(other, built.get(bad));
    }

    /** Abnormals Core: criteria put into the builder's own map, its requirements and a predicate's effects read and written by reflection. */
    @Test
    void aBuilderChangedInPlaceLoadsChanged() {
        Identifier id = Identifier.fromNamespaceAndPath("test", "one");
        var speed = MobEffectsPredicate.Builder.effects().and(MobEffects.MOVEMENT_SPEED).build();
        AdvancementHolder read = Advancement.Builder.advancement().addCriterion("a", impossible()).addCriterion("fx",
                CriteriaTriggers.EFFECTS_CHANGED.createCriterion(new EffectsChangedTrigger.TriggerInstance(Optional.empty(), speed, Optional.empty()))).build(id);
        var built = AdvancementJson1201.built(Map.of(id, read), Map.of(), (json, context) -> {
            Advancement.Builder builder = AdvancementJson1201.fromJson(json, context);
            var criteria = AdvancementCompat.builderCriteria(builder);
            criteria.put("b", impossible());
            criteria.remove("a");
            try {
                var requirements = Early1201.classGetDeclaredField(Advancement.Builder.class, "requirements");
                requirements.setAccessible(true);
                assertArrayEquals(new String[][] {{"a"}, {"fx"}}, (String[][]) Early1201.fieldGet(requirements, builder));
                Early1201.fieldSet(requirements, builder, new String[][] {{"b", "fx"}});
                var instance = Early1201.classGetDeclaredField(EffectsChangedTrigger.TriggerInstance.class, "effects");
                instance.setAccessible(true);
                var effects = Early1201.classGetDeclaredField(MobEffectsPredicate.class, "effects");
                @SuppressWarnings("unchecked")
                var map = (Map<Object, Object>) Early1201.fieldGet(effects, Early1201.fieldGet(instance, criteria.get("fx").triggerInstance()));
                assertEquals(java.util.Set.of(MobEffects.MOVEMENT_SPEED.value()), map.keySet());
                map.put(MobEffects.JUMP.value(), new MobEffectsPredicate.MobEffectInstancePredicate());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            return builder;
        });
        Advancement now = built.get(id).value();
        assertEquals(java.util.Set.of("b", "fx"), now.criteria().keySet());
        assertEquals(List.of(List.of("b", "fx")), now.requirements().requirements());
        var fx = (EffectsChangedTrigger.TriggerInstance) now.criteria().get("fx").triggerInstance();
        assertEquals(java.util.Set.of(MobEffects.MOVEMENT_SPEED, MobEffects.JUMP), fx.effects().orElseThrow().effectMap().keySet());
    }
}
