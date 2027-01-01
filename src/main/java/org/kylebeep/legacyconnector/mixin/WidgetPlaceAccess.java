package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A widget's place and size as the fields hold them, whatever its class answers for them ({@code ListEdges1201}). */
@Mixin(AbstractWidget.class)
public interface WidgetPlaceAccess {
    @Accessor("x")
    int legacyconnector$placeX();

    @Accessor("x")
    void legacyconnector$placeX(int x);

    @Accessor("y")
    int legacyconnector$placeY();

    @Accessor("y")
    void legacyconnector$placeY(int y);

    @Accessor("width")
    int legacyconnector$placeWidth();

    @Accessor("width")
    void legacyconnector$placeWidth(int width);

    @Accessor("height")
    int legacyconnector$placeHeight();

    @Accessor("height")
    void legacyconnector$placeHeight(int height);
}
