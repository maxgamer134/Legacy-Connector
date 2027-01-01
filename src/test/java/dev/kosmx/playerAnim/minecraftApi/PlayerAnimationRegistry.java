package dev.kosmx.playerAnim.minecraftApi;

import dev.kosmx.playerAnim.api.IPlayable;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Stand-in for the tests: the members of playerAnimator 2.0.4 for 1.21.1 that the bridge calls, by their real names and signatures. */
public final class PlayerAnimationRegistry {
    public static final Map<ResourceLocation, IPlayable> ANIMATIONS = new HashMap<>();

    public static IPlayable getAnimation(ResourceLocation id) {
        return ANIMATIONS.get(id);
    }
}
