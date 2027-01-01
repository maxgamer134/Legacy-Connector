package org.kylebeep.legacyconnector.client;

import java.lang.ref.WeakReference;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The view from an entity old code made the render view entity. {@code EntityRenderer.orientCamera} looked along its body, from a height fixed in 1.7.10
 * ({@code posY - (yOffset - 1.62)}, and {@code posY} was {@code yOffset} above the feet) and at once from the eyes in 1.12.2, where only an animal's head
 * turned the view. The game looks along the head and moves the height over some ticks. The player's own view, and one the game chose, stay the game's.
 */
public final class OldMobView {
    private OldMobView() {}

    public static final float EYES_1710 = 1.62F;

    /** {@code eyes}: the height above the feet; NaN for the entity's own. */
    private record View(WeakReference<Entity> entity, float eyes, boolean headOfAnimals) {}

    private static View view;
    /** The camera stands at another entity's height until the next entity's is set. */
    private static boolean moved;

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.HIGHEST, OldMobView::onAngles);
    }

    /** 1.7.10 code looks from this entity ({@code eyes} above its feet). */
    public static void from1710(Entity entity, float eyes) {
        set(entity, eyes, false);
    }

    public static void from1122(Entity entity) {
        set(entity, Float.NaN, true);
    }

    private static void set(Entity entity, float eyes, boolean headOfAnimals) {
        var mc = Minecraft.getInstance();
        if (entity == null || mc != null && entity == mc.player) {
            view = null;
            return;
        }
        if (view != null && view.entity.refersTo(entity) && Float.compare(view.eyes, eyes) == 0 && view.headOfAnimals == headOfAnimals) return;
        view = new View(new WeakReference<>(entity), eyes, headOfAnimals);
    }

    /**
     * Whether a rider's keys still move it while the game looks from {@code camera}: 1.7.10 copied them to the player whatever the view entity was
     * ({@code EntityPlayerSP.updateEntityActionState}), and the server steers a mod's vehicle by them; 1.12.2 asked for the view entity as the game does now.
     * A player on foot is left out: the game tells the server nothing of its steps while it looks from elsewhere.
     */
    public static boolean ridersKeysCount(Entity player, Entity camera) {
        return view != null && !view.headOfAnimals && camera != null && view.entity.refersTo(camera) && player.isPassenger();
    }

    static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (view == null && !moved) return;
        Camera camera = e.getCamera();
        Entity entity = camera.getEntity();
        if (view == null || !view.entity.refersTo(entity)) {
            if (!moved) return;
            moved = false;
            camera.eyeHeight = camera.eyeHeightOld = entity.getEyeHeight();
            return;
        }
        moved = true;
        camera.eyeHeight = camera.eyeHeightOld = eyes(entity, view.eyes); // read right after this event
        e.setYaw(yaw(entity, view.headOfAnimals, (float) e.getPartialTick()));
    }

    static float eyes(Entity entity, float fixed) {
        return Float.isNaN(fixed) ? entity.getEyeHeight() : fixed;
    }

    static float yaw(Entity entity, boolean headOfAnimals, float partial) {
        if (headOfAnimals && entity instanceof LivingEntity living && isAnimal(entity)) return Mth.lerp(partial, living.yHeadRotO, living.yHeadRot);
        return Mth.lerp(partial, entity.yRotO, entity.getYRot());
    }

    /** 1.12.2 asked for its EntityAnimal; a mod's own one stands in the world as a mob of the layer. */
    private static boolean isAnimal(Entity entity) {
        return entity instanceof Animal || entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 host
                && host.mcc$legacy() instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal;
    }
}
