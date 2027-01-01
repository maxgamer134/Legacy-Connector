package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Method;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Player Animation Lib 1.x calls that changed in 2.x (1.21.1). The library is not a compile dependency of the layer: it is reached through reflection.
 */
public final class PlayerAnimatorCompat {
    private PlayerAnimatorCompat() {}

    private static volatile Method get;

    /** {@code PlayerAnimationRegistry.getAnimation(id)} answered a {@code KeyframeAnimation}; 2.x answers any {@code IPlayable}. */
    public static Object getAnimation(ResourceLocation id) {
        try {
            Method m = get;
            if (m == null) {
                Class<?> registry = Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry", true, PlayerAnimatorCompat.class.getClassLoader());
                get = m = Declared.publicMethod(registry, "getAnimation", ResourceLocation.class);
            }
            return keyframes(m.invoke(null, id));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlayerAnimationRegistry.getAnimation is not available", e);
        }
    }

    /** The animation when it is a {@code KeyframeAnimation}, else null (another format's playable, which an old mod cannot hold). */
    static Object keyframes(Object playable) {
        for (Class<?> c = playable == null ? null : playable.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().endsWith(".core.data.KeyframeAnimation")) return playable;
        }
        return null;
    }
}
