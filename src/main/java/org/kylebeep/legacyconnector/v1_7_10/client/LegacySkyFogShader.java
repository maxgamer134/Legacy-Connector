package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * Vertex-coloured sky geometry under the sky fog. 1.7.10 drew the upper sky plane and the dark below-horizon disc with GL_FOG on (start 0,
 * end at the far plane), so the disc faded into the fog colour away from the eye; vanilla's position-colour shader has no fog, and the
 * disc of a mod's sky renderer (LOTR's Middle-earth) showed as a hard deep-blue band between the terrain and the horizon.
 */
final class LegacySkyFogShader {
    private static volatile ShaderInstance shader;

    private LegacySkyFogShader() {}

    static void register(RegisterShadersEvent event) {
        shader = null; // A resource reload closes the previous program.
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    Identifier.fromNamespaceAndPath("legacyconnector", "sky_fog"), DefaultVertexFormat.POSITION_COLOR),
                    loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the sky fog shader", error);
        }
    }

    static boolean available() {
        return shader != null;
    }

    static ShaderInstance get() {
        ShaderInstance current = shader;
        return current != null ? current : GameRenderer.getPositionColorShader();
    }
}
