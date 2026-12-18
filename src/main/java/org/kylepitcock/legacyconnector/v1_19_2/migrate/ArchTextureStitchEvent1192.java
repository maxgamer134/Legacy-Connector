package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import java.util.function.Consumer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.kylepitcock.legacyconnector.v1_18_2.client.Client1182;

/**
 * {@code dev.architectury.event.events.client.ClientTextureStitchEvent} of Architectury 6 (1.19.2), removed in 1.19.3 when Minecraft moved
 * sprite stitching to atlas JSON definitions. Listeners registered on {@link #PRE} are invoked from {@link Client1182#stitchPre} so any
 * sprites they add are emitted as {@code single} sources into the generated atlas definitions.
 */
public interface ArchTextureStitchEvent1192 {
    Event<Pre> PRE = createPre();
    Event<Post> POST = EventFactory.createLoop(Post.class);

    private static Event<Pre> createPre() {
        Event<Pre> ev = EventFactory.createLoop(Pre.class);
        Client1182.registerPreStitch((atlas, adder) -> ev.invoker().stitch(atlas, adder));
        return ev;
    }

    @FunctionalInterface
    interface Pre {
        void stitch(TextureAtlas atlas, Consumer<ResourceLocation> spriteAdder);
    }

    @FunctionalInterface
    interface Post {
        void stitch(TextureAtlas atlas);
    }
}
