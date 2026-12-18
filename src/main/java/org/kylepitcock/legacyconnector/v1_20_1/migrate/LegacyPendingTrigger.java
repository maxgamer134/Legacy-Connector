package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.Codec;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.PlayerAdvancements;
import org.kylepitcock.legacyconnector.core.host.HostRegistries;

/**
 * The trigger of a criterion a 1.20.1 mod built before it registered that trigger. A 1.20.1 {@code Criterion} held only the condition, so a mod could
 * build its advancements first and register their triggers afterwards (Create builds every advancement's builtin trigger condition in
 * {@code AllAdvancements}' static initializer, then calls {@code AllTriggers.register()}). The 1.21.1 record also holds the trigger: this one stands for
 * the trigger of the condition's id and reaches the registered trigger of that id each time it is used.
 */
public final class LegacyPendingTrigger<T extends CriterionTriggerInstance> implements CriterionTrigger<T> {
    private final ResourceLocation id;

    public LegacyPendingTrigger(ResourceLocation id) {
        this.id = id;
    }

    /** The trigger id the condition names (null: the condition named none). */
    public ResourceLocation id() {
        return id;
    }

    /** The registered trigger of the id, or null while none is. */
    @SuppressWarnings("unchecked")
    public CriterionTrigger<T> registered() {
        return id == null ? null : (CriterionTrigger<T>) HostRegistries.get(BuiltInRegistries.TRIGGER_TYPES, id);
    }

    private CriterionTrigger<T> require() {
        CriterionTrigger<T> t = registered();
        if (t == null) throw new IllegalStateException("No advancement trigger " + id + " is registered");
        return t;
    }

    @Override
    public void addPlayerListener(PlayerAdvancements advancements, Listener<T> listener) {
        // a trigger nobody registered can never fire: nothing to listen to (throwing here would fail the player's whole advancement load)
        CriterionTrigger<T> t = registered();
        if (t != null) t.addPlayerListener(advancements, listener);
    }

    @Override
    public void removePlayerListener(PlayerAdvancements advancements, Listener<T> listener) {
        CriterionTrigger<T> t = registered();
        if (t != null) t.removePlayerListener(advancements, listener);
    }

    @Override
    public void removePlayerListeners(PlayerAdvancements advancements) {
        CriterionTrigger<T> t = registered();
        if (t != null) t.removePlayerListeners(advancements);
    }

    @Override
    public Codec<T> codec() {
        return require().codec();
    }

    @Override
    public String toString() {
        return "LegacyPendingTrigger[" + id + "]";
    }
}
