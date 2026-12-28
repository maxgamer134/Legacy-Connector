package legacyconnector.v1_12_2.net.minecraft.advancements.critereon;

import legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger;
import legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * Vanilla's bred_animals trigger. Mods fire it themselves; it fires the modern trigger, whose listeners are the modern advancements. Listeners
 * added here are not used (vanilla advancements listen to the modern trigger).
 */
public class BredAnimalsTrigger implements ICriterionTrigger<BredAnimalsTrigger.Instance> {
    private static final ResourceLocation ID = new ResourceLocation("bred_animals");

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public void addListener(PlayerAdvancements playerAdvancementsIn, ICriterionTrigger.Listener<Instance> listener) {
    }

    @Override
    public void removeListener(PlayerAdvancements playerAdvancementsIn, ICriterionTrigger.Listener<Instance> listener) {
    }

    @Override
    public void removeAllListeners(PlayerAdvancements playerAdvancementsIn) {
    }

    @Override
    public Instance deserializeInstance(com.google.gson.JsonObject json, com.google.gson.JsonDeserializationContext context) {
        return (Instance) new Instance().mcc$with(json);
    }

    public void trigger(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player,
            legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal parent,
            legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal partner,
            legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable child) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null || parent == null || partner == null) return;
        var a = parent.mcc$modern();
        var b = partner.mcc$modern();
        var c = child == null ? null : child.mcc$modern();
        if (a == null || b == null) return;
        // the game's own method takes its Animal class, which a hosted animal is not: the same three contexts, asked of the same criteria
        var parentContext = net.minecraft.advancements.criterion.EntityPredicate.createContext(sp, a);
        var partnerContext = net.minecraft.advancements.criterion.EntityPredicate.createContext(sp, b);
        var childContext = c == null ? null : net.minecraft.advancements.criterion.EntityPredicate.createContext(sp, c);
        java.util.function.Predicate<net.minecraft.advancements.criterion.BredAnimalsTrigger.TriggerInstance> bred = t -> t.matches(parentContext, partnerContext, childContext);
        ((org.kylebeep.legacyconnector.mixin.CriterionTriggerAccess1122) (Object) net.minecraft.advancements.CriteriaTriggers.BRED_ANIMALS).legacyconnector$trigger(sp, bred);
    }

    public static class Instance extends AbstractCriterionInstance {
        public Instance() {
            super(ID);
            mcc$with(null);
        }

        /** 1.12's constructor (its conditions, kept as their 1.12 JSON). */
        public Instance(EntityPredicate parent, EntityPredicate partner, EntityPredicate child) {
            super(ID);
            mcc$with(org.kylebeep.legacyconnector.v1_12_2.advancement.LegacyJson1122.obj("parent", parent, "partner", partner, "child", child));
        }
    }
}
