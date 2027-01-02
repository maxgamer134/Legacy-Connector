package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModContainer;

/** Client-only argument maps of the 1.20.x mc-bridges rows. */
public final class Later120Client {
    private Later120Client() {}

    /** The Minecraft instance a 20.5 config screen factory asks for, where 1.21.1 hands the mod's container. */
    public static Minecraft minecraft(ModContainer container) {
        return Minecraft.getInstance();
    }
}
