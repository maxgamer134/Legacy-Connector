package org.kylebeep.legacyconnector.v1_16_5.client;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.model.object.skull.SkullModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SkullBlock;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * Skull types of Forge 1.16.5 mods. 1.16 drew a head through {@code SkullTileEntityRenderer}, which mods hooked for their own types (a mixin at the head of
 * its static render method); 1.17 split it into a model per type ({@code SkullBlockRenderer.createSkullRenderers}, NeoForge's {@code CreateSkullModels})
 * and a skin per type ({@code SKIN_BY_TYPE}), and every head on a mob, an armor stand or in the hand reads both: a type with neither crashed the renderer.
 * Forge 36 had no way to register them, so a 1.16.5 mod's own type gets the player head model and, unless the mod put one there, the default skin.
 */
public final class Skulls1165 {
    private Skulls1165() {}

    /** The skull types of 1.16.5 mods (drawn through 1.16's put-back render method, {@code SkullRenderLegacy1165Mixin}). */
    private static final Set<SkullBlock.Type> LEGACY_TYPES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static boolean isLegacyType(SkullBlock.Type type) {
        return type != null && LEGACY_TYPES.contains(type);
    }

    /** The head model of a type (1.16's {@code MODEL_BY_TYPE}), the player head for a type with none. */
    public static net.minecraft.client.model.object.skull.SkullModelBase model(SkullBlock.Type type) {
        var models = RemovedFields1165.skullModels();
        var model = models.get(type);
        return model != null ? model : models.get(SkullBlock.Types.PLAYER);
    }

    public static void createSkullModels(EntityRenderersEvent.CreateSkullModels event) {
        Set<SkullBlock.Type> done = new HashSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof AbstractSkullBlock skull)) continue;
            SkullBlock.Type type = skull.getType();
            if (type == null || type instanceof SkullBlock.Types || done.contains(type)) continue;
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (!Forge1201Runtime.upTo1165(id.getNamespace())) continue;
            done.add(type);
            LEGACY_TYPES.add(type);
            event.registerSkullModel(type, new SkullModel(event.getEntityModelSet().bakeLayer(ModelLayers.PLAYER_HEAD)));
            SkullBlockRenderer.SKIN_BY_TYPE.putIfAbsent(type, DefaultPlayerSkin.getDefaultTexture());
        }
    }

    // a mod's direct call of 1.16's static methods (forward/1.16.5/mc-calls.tsv): the methods SkullRenderLegacy1165Mixin puts back, so that other mods'
    // injections into them run for this draw too

    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class Handles {
        static final java.lang.invoke.MethodHandle RENDER = putBack("renderSkull", java.lang.invoke.MethodType.methodType(void.class,
                net.minecraft.core.Direction.class, float.class, SkullBlock.Type.class, com.mojang.authlib.GameProfile.class, float.class,
                com.mojang.blaze3d.vertex.PoseStack.class, net.minecraft.client.renderer.MultiBufferSource.class, int.class));
        static final java.lang.invoke.MethodHandle RENDER_TYPE = putBack("getRenderType", java.lang.invoke.MethodType.methodType(
                net.minecraft.client.renderer.rendertype.RenderType.class, SkullBlock.Type.class, com.mojang.authlib.GameProfile.class));
    }

    private static java.lang.invoke.MethodHandle putBack(String name, java.lang.invoke.MethodType type) {
        try {
            return java.lang.invoke.MethodHandles.privateLookupIn(SkullBlockRenderer.class, java.lang.invoke.MethodHandles.lookup())
                    .findStatic(SkullBlockRenderer.class, name, type);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** 1.16's {@code SkullTileEntityRenderer.render(direction, yRot, type, profile, animation, pose, buffers, light)}. */
    public static void renderSkull(net.minecraft.core.Direction direction, float yRot, SkullBlock.Type type, com.mojang.authlib.GameProfile profile,
            float animation, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        try {
            if (Handles.RENDER != null) {
                Handles.RENDER.invokeExact(direction, yRot, type, profile, animation, pose, buffers, light);
                return;
            }
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
        SkullBlockRenderer.renderSkull(direction, yRot, animation, pose, buffers, light, model(type), renderType(type, profile));
    }

    /** 1.16's {@code SkullTileEntityRenderer.getRenderType(type, profile)}. */
    public static net.minecraft.client.renderer.rendertype.RenderType renderType(SkullBlock.Type type, com.mojang.authlib.GameProfile profile) {
        try {
            if (Handles.RENDER_TYPE != null) return (net.minecraft.client.renderer.rendertype.RenderType) Handles.RENDER_TYPE.invokeExact(type, profile);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
        return SkullBlockRenderer.getRenderType(type, profile == null ? null : new net.minecraft.world.item.component.ResolvableProfile(profile));
    }
}
