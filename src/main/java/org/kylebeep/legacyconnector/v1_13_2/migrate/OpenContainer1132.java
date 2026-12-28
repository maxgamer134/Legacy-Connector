package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

/** Forge 25's {@code FMLPlayMessages.OpenContainer}: what a mod's {@code GUIFACTORY} is given to make the screen of a container the server opened. */
public final class OpenContainer1132 {
    private final Identifier id;
    private final int windowId;
    private final FriendlyByteBuf additionalData;

    public OpenContainer1132(Identifier id, int windowId, FriendlyByteBuf additionalData) {
        this.id = id;
        this.windowId = windowId;
        this.additionalData = additionalData;
    }

    public Identifier getId() {
        return id;
    }

    public int getWindowId() {
        return windowId;
    }

    public FriendlyByteBuf getAdditionalData() {
        return additionalData;
    }
}
