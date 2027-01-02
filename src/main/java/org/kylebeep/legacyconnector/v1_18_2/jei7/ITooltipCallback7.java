package org.kylebeep.legacyconnector.v1_18_2.jei7;

import java.util.List;
import net.minecraft.network.chat.Component;

/** {@code ITooltipCallback}. */
public interface ITooltipCallback7<T> {
    void onTooltip(int slot, boolean input, T ingredient, List<Component> tooltip);
}
