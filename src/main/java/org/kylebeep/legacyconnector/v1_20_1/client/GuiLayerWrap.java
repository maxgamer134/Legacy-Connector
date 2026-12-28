package org.kylebeep.legacyconnector.v1_20_1.client;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.GuiLayerManager;
import org.kylebeep.legacyconnector.mixin.RegisterGuiLayersEventAccess;

/** {@code RegisterGuiLayersEvent.wrapLayer}, which NeoForge has only in later 21.1 builds: the layer of this name is replaced where it stands. */
public final class GuiLayerWrap {
    private GuiLayerWrap() {}

    public static void wrap(RegisterGuiLayersEvent event, Identifier name, UnaryOperator<LayeredDraw.Layer> wrapper) {
        List<GuiLayerManager.NamedLayer> layers = ((RegisterGuiLayersEventAccess) event).legacyconnector$layers();
        for (int i = 0; i < layers.size(); i++) {
            GuiLayerManager.NamedLayer layer = layers.get(i);
            if (!layer.name().equals(name)) continue;
            layers.set(i, new GuiLayerManager.NamedLayer(name, Objects.requireNonNull(wrapper.apply(layer.layer()), "wrapping layer must not be null")));
            return;
        }
        throw new IllegalArgumentException("No GUI layer named " + name);
    }
}
