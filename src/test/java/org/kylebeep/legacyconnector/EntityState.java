package org.kylebeep.legacyconnector;

import java.util.Map;
import java.util.TreeMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** What one of the game's entities holds, to be compared before and after a mod had its hands on it. */
public final class EntityState {
    private EntityState() {}

    /** A stack by what it is and says; two stacks are never equal by themselves. */
    private record Stack(ItemStack stack) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Stack s && ItemStack.matches(stack, s.stack);
        }

        @Override
        public int hashCode() {
            return stack.getItem().hashCode();
        }

        @Override
        public String toString() {
            return stack + " " + stack.getComponentsPatch();
        }
    }

    public static Map<String, Object> of(Entity entity) {
        var out = new TreeMap<String, Object>();
        var synced = entity.getEntityData().getNonDefaultValues();
        if (synced != null) for (var value : synced) out.put("data " + value.id(), plain(value.value()));
        out.put("type", entity.getType());
        if (entity instanceof LivingEntity living) {
            var damage = living.getAttribute(Attributes.ATTACK_DAMAGE);
            if (damage != null) out.put("damage", damage.getBaseValue());
        }
        if (entity instanceof Mob mob) out.put("armour", plain(mob.getBodyArmorItem()));
        return out;
    }

    private static Object plain(Object value) {
        return value instanceof ItemStack stack ? new Stack(stack.copy()) : value;
    }
}
