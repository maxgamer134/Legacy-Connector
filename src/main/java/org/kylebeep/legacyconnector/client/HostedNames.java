package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import org.kylebeep.legacyconnector.core.LegacyText;
import org.slf4j.LoggerFactory;

/**
 * The name over an entity that its legacy renderer draws. The game asks {@link RenderNameTagEvent} right before it draws a name: a mod hides it there, shows it
 * where there would be none, or changes the text. The legacy renderer draws the name itself, so it asks at the same place in its own steps, and the game,
 * whose base renderer runs after it, does not ask a second time. One object is one draw of an entity. Render thread only.
 */
public final class HostedNames {
    private static final AtomicBoolean FAILED = new AtomicBoolean();
    /** The draw under way; the one the game's base renderer runs for; the one a later pass goes on with. */
    private static HostedNames drawing, told, resumed;

    private final Entity entity;
    private final EntityRenderer<?> renderer;
    private final PoseStack pose = new PoseStack();
    private final MultiBufferSource buffers;
    private final int light;
    private final float partialTick;
    private boolean asked;
    private TriState shown = TriState.DEFAULT;
    private String text;

    private HostedNames(Entity entity, EntityRenderer<?> renderer, PoseStack at, MultiBufferSource buffers, int light, float partialTick) {
        this.entity = entity;
        this.renderer = renderer;
        this.buffers = buffers;
        this.light = light;
        this.partialTick = partialTick;
        // the entity's own place: at the name step the matrix is wherever the legacy renderer has it
        pose.last().pose().set(at.last().pose());
        pose.last().normal().set(at.last().normal());
    }

    /** The names of a draw that begins, with the pose at the entity. */
    public static HostedNames of(Entity entity, EntityRenderer<?> renderer, PoseStack at, MultiBufferSource buffers, int light, float partialTick) {
        if (resumed != null && resumed.entity == entity) return resumed;
        return new HostedNames(entity, renderer, at, buffers, light, partialTick);
    }

    /** The legacy renderer runs from here on; what this returns goes to {@link #close}. */
    public HostedNames open() {
        HostedNames outer = drawing;
        drawing = this;
        return outer;
    }

    public static void close(HostedNames outer) {
        drawing = outer;
    }

    /** Whether the name of this entity is drawn; {@code own} is the legacy renderer's word, which counts when no mod has another. */
    public static boolean shown(Entity entity, boolean own) {
        HostedNames now = drawing;
        if (now == null || entity == null || now.entity != entity) return own;
        now.ask();
        return now.shown.isTrue() || own && now.shown.isDefault();
    }

    /** The name to draw: {@code own}, unless a mod changed it. */
    public static String text(Entity entity, String own) {
        HostedNames now = drawing;
        return now == null || entity == null || now.entity != entity || now.text == null ? own : now.text;
    }

    /** Asks the mods, once a draw. */
    public void ask() {
        if (asked) return;
        asked = true;
        try {
            var event = new RenderNameTagEvent(entity, entity.getDisplayName(), renderer, pose, buffers, light, partialTick);
            NeoForge.EVENT_BUS.post(event);
            shown = event.canRender();
            if (!event.getContent().equals(event.getOriginalContent())) text = LegacyText.of(event.getContent());
        } catch (RuntimeException | LinkageError e) {
            // not the legacy renderer's failure, which would switch it off
            if (!FAILED.getAndSet(true)) LoggerFactory.getLogger("LegacyConnector/Render").error("A mod failed at the name of {} (logged once)", entity.getType(), e);
        }
    }

    public boolean asked() {
        return asked;
    }

    /** Runs the game's base renderer after the legacy one: it leaves the question out if it was asked ({@link #toPost}). */
    public static void afterwards(HostedNames names, Runnable base) {
        HostedNames outer = told;
        told = names;
        try {
            base.run();
        } finally {
            told = outer;
        }
    }

    /** Draws the later passes of the same frame with the answer of the first; the game itself asked if the legacy renderer had not. */
    public static void again(HostedNames names, Runnable draw) {
        HostedNames outer = resumed;
        resumed = names;
        if (names != null) names.asked = true;
        try {
            draw.run();
        } finally {
            resumed = outer;
        }
    }

    /** Whether the game's base renderer posts this event ({@code EntityRendererNameOnceMixin}). */
    public static boolean toPost(Event event) {
        if (!(event instanceof RenderNameTagEvent name)) return true;
        if (told != null && told.entity == name.getEntity()) return !told.asked;
        // the legacy renderer had the game draw the entity: that is the question of this draw
        if (drawing != null && drawing.entity == name.getEntity()) drawing.asked = true;
        return true;
    }
}
