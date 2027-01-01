package org.embeddedt.embeddium.impl.render.chunk;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import org.embeddedt.embeddium.impl.gl.device.RenderDevice;
import org.embeddedt.embeddium.impl.render.viewport.Viewport;

/** Stand-in for Embeddium's class of this name (1.0.15): the calls of a search, written down; its graphics calls are refused where Embeddium refuses them. */
public class RenderSectionManager {
    public final List<String> calls = new ArrayList<>();
    public boolean fails;

    public void update(Camera camera, Viewport viewport, int frame, boolean spectator) {
        calls.add("update " + frame + " " + spectator);
        if (fails) throw new IllegalStateException("search");
    }

    public void updateChunks(boolean now) {
        if (!RenderDevice.ACTIVE[0]) throw new IllegalStateException("Tried to access device from unmanaged context");
        calls.add("updateChunks " + now);
    }

    public void markGraphDirty() {
        calls.add("dirty");
    }

    public boolean needsUpdate() {
        return true;
    }
}
