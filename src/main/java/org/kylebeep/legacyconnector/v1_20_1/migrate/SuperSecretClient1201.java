package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/** 1.20.4's {@code GameRenderer.cycleEffect} and {@code EFFECTS} (the "super secret settings" shaders), over the three of them 1.21.1 still ships. */
public final class SuperSecretClient1201 {
    private static final ResourceLocation[] EFFECTS = {effect("creeper"), effect("spider"), effect("invert")};
    private static int next;

    private SuperSecretClient1201() {}

    private static ResourceLocation effect(String name) {
        return ResourceLocation.withDefaultNamespace("shaders/post/" + name + ".json");
    }

    public static ResourceLocation[] effects() {
        return EFFECTS;
    }

    /** The next shader; after the last one, none again. */
    public static void cycleEffect(GameRenderer renderer) {
        renderer.shutdownEffect();
        int index = next;
        next = (next + 1) % (EFFECTS.length + 1);
        if (index == EFFECTS.length) return;
        try {
            ObfuscationReflectionHelper.findMethod(GameRenderer.class, "loadEffect", ResourceLocation.class).invoke(renderer, EFFECTS[index]);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("GameRenderer.loadEffect", e);
        }
    }
}
