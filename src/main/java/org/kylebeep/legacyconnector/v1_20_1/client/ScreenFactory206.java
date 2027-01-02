package org.kylebeep.legacyconnector.v1_20_1.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** NeoForge 20.5 and 20.6's config screen factory, which takes the Minecraft instance: what a mod's lambda of that shape becomes, so that 1.21.1 can call it. */
public interface ScreenFactory206 extends IConfigScreenFactory {
    Screen createScreen(Minecraft minecraft, Screen parent);

    @Override
    default Screen createScreen(ModContainer container, Screen parent) {
        return createScreen(Minecraft.getInstance(), parent);
    }
}
