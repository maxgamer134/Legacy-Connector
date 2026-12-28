package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import io.redspace.ironsspellbooks.item.curios.CurioBaseItem;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import top.theillusivec4.curios.api.SlotContext;

/** Stands in for {@code SimpleAttributeCurio} of older 1.20.1 versions: a curio that gives one attribute; the slot names the modifier, so two add up. */
public class SimpleAttributeCurio extends CurioBaseItem {
    private final Attribute attribute;
    private final AttributeModifier modifier;

    public SimpleAttributeCurio(Item.Properties properties, Attribute attribute, AttributeModifier modifier) {
        super(properties);
        this.attribute = attribute;
        this.modifier = modifier;
    }

    @Override
    public Multimap<Holder<Attribute>, AttributeModifier> getAttributeModifiers(SlotContext context, Identifier id, ItemStack stack) {
        return ImmutableMultimap.of(HolderCompat.holder(attribute), new AttributeModifier(id, modifier.amount(), modifier.operation()));
    }
}
