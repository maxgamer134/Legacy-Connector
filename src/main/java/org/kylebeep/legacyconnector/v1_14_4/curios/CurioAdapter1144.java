package org.kylebeep.legacyconnector.v1_14_4.curios;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_15_2.migrate.AttributeNames1152;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio;

/** A Curios 1.x curio as Curios 9 asks it: each question under the slot's identifier, as 1.x did. */
public final class CurioAdapter1144 implements ICurio {
    final Curio1144 curio;
    private final ItemStack stack;

    public CurioAdapter1144(Curio1144 curio, ItemStack stack) {
        this.curio = curio;
        this.stack = stack;
    }

    /** The curio {@code held} is for Curios 9. Decided here and not in the caller: a class that holds both kinds cannot be linked without Curios. */
    public static ICurio of(Object held, ItemStack stack) {
        return held instanceof Curio1144 before ? new CurioAdapter1144(before, stack) : (ICurio) held;
    }

    @Override
    public ItemStack getStack() {
        return stack;
    }

    @Override
    public void curioTick(SlotContext context) {
        curio.onCurioTick(context.identifier(), context.index(), context.entity());
    }

    @Override
    public void onEquip(SlotContext context, ItemStack previous) {
        curio.onEquipped(context.identifier(), context.entity());
    }

    @Override
    public void onUnequip(SlotContext context, ItemStack next) {
        curio.onUnequipped(context.identifier(), context.entity());
    }

    @Override
    public boolean canEquip(SlotContext context) {
        return curio.canEquip(context.identifier(), context.entity());
    }

    @Override
    public boolean canUnequip(SlotContext context) {
        return curio.canUnequip(context.identifier(), context.entity());
    }

    @Override
    public Multimap<Holder<Attribute>, AttributeModifier> getAttributeModifiers(SlotContext context, ResourceLocation id) {
        Multimap<Holder<Attribute>, AttributeModifier> out = LinkedHashMultimap.create();
        // a name nothing registered did nothing in 1.x either
        curio.getAttributeModifiers(context.identifier()).forEach((name, modifier) -> {
            Holder<Attribute> attribute = AttributeNames1152.find(name);
            if (attribute != null) out.put(attribute, modifier);
        });
        return out;
    }

    @Override
    public List<Component> getSlotsTooltip(List<Component> lines, Item.TooltipContext context) {
        return curio.getTagsTooltip(new java.util.ArrayList<>(lines));
    }

    @Override
    public boolean canEquipFromUse(SlotContext context) {
        return curio.canRightClickEquip();
    }

    @Override
    public void onEquipFromUse(SlotContext context) {
        curio.playEquipSound(context.entity());
    }

    @Override
    public void curioBreak(SlotContext context) {
        curio.onCurioBreak(stack, context.entity());
    }

    @Override
    public boolean canSync(SlotContext context) {
        return curio.shouldSyncToTracking(context.identifier(), context.entity());
    }

    @Override
    public CompoundTag writeSyncData(SlotContext context) {
        CompoundTag tag = curio.getSyncTag();
        return tag == null ? new CompoundTag() : tag;
    }

    @Override
    public void readSyncData(SlotContext context, CompoundTag tag) {
        curio.readSyncTag(tag);
    }

    @Override
    public ICurio.DropRule getDropRule(SlotContext context, DamageSource source, boolean recentlyHit) {
        return curio.getDropRule(context.entity());
    }
}
