package org.kylebeep.legacyconnector.v1_14_4.curios;

import java.util.SortedMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Curios 1.x's {@code ICurioItemHandler}, an entity's worn curios by slot identifier (the questions mods ask it). */
public interface CurioHandler1144 {
    SortedMap<String, CurioStacks1144> getCurioMap();

    CurioStacks1144 getStackHandler(String identifier);

    ItemStack getStackInSlot(String identifier, int index);

    void setStackInSlot(String identifier, int index, ItemStack stack);

    int getSlots();

    LivingEntity getWearer();
}
