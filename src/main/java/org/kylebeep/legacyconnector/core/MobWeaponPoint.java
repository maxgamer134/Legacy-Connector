package org.kylebeep.legacyconnector.core;

import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;

/**
 * Swords of mods up to 1.8.9 deal one point less to fit the attack cooldown ({@code items.modernCombat}), which only players have. A mob that holds one
 * hits as often as before, so its strength gets the point back while it holds the sword.
 */
public final class MobWeaponPoint {
    private MobWeaponPoint() {}

    /** @param lowered whether the stack is a sword registered one point below what its mod gave it */
    public static void listen(IEventBus bus, String version, Predicate<ItemStack> lowered) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "held_sword_" + version);
        bus.addListener((LivingEquipmentChangeEvent e) -> {
            if (e.getSlot() == EquipmentSlot.MAINHAND) held(e.getEntity(), id, lowered.test(e.getTo()));
        });
    }

    static void held(LivingEntity bearer, ResourceLocation id, boolean lowered) {
        if (bearer instanceof Player) return;
        var strength = bearer.getAttribute(Attributes.ATTACK_DAMAGE);
        if (strength == null) return;
        // not saved: the game tells of the held item again when the mob is loaded
        if (lowered) strength.addOrUpdateTransientModifier(new AttributeModifier(id, 1.0D, AttributeModifier.Operation.ADD_VALUE));
        else strength.removeModifier(id);
    }
}
