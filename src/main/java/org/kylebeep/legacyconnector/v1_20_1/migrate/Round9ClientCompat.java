package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;

/**
 * Client-side helpers of gap round 9 (1.20.1 mods on 1.21.1). Reached from {@code mc-calls.tsv}, {@code mc-fields.tsv} and {@code mc-bridges.tsv}.
 */
public final class Round9ClientCompat {
    private Round9ClientCompat() {}

    /**
     * {@code Toast.TEXTURE} ({@code textures/gui/toasts.png}): 1.21.1 draws toasts from the {@code toast/*} sprites of the GUI atlas and no longer ships the
     * sheet. APPROXIMATION: the old location is answered, a mod that blits it gets the missing texture, nothing fails to link or throws.
     */
    public static net.minecraft.resources.Identifier toastTexture() {
        return net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/toasts.png");
    }

    /** Per class: the {@code builder(RenderType)} a mod's pack class declares, or empty. */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_PACK_BUILDER = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            var own = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "builder", CompatBufferBuilder.class, RenderType.class);
            return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
        }
    };

    /** The builders of a mod's own packs: a 1.20.1 pack held one per layer and answered the same one every time. */
    private static final java.util.Map<SectionBufferBuilderPack, java.util.Map<RenderType, CompatBufferBuilder>> OWN_PACKS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code pack.builder(type)}: the pack's own method when a mod's class has one. */
    public static CompatBufferBuilder packBuilder(SectionBufferBuilderPack pack, RenderType type) {
        var own = OWN_PACK_BUILDER.get(pack.getClass());
        return own.isEmpty() ? packBuilderBody(pack, type) : (CompatBufferBuilder) OwnMethods1201.invoke(own.get(), pack, type);
    }

    /** {@code ChunkBufferBuilderPack.builder(RenderType)}: the section pack hands out byte buffers now; the builder writes into the layer's own buffer. */
    public static CompatBufferBuilder packBuilderBody(SectionBufferBuilderPack pack, RenderType type) {
        // inside the layer's copy of the 1.20.1 section compile: the builder that compile fills (SectionCompileScope1201)
        CompatBufferBuilder inCompile = SectionCompileScope1201.builderOf(pack, type);
        if (inCompile != null) return inCompile;
        // a mod's pack class begins the builder when it hands it out and ends the one it is handed next: both are the same object
        if (pack.getClass() != SectionBufferBuilderPack.class) {
            return OWN_PACKS.computeIfAbsent(pack, p -> new java.util.concurrent.ConcurrentHashMap<>())
                    .computeIfAbsent(type, t -> CompatBufferBuilder.over(pack.buffer(t)));
        }
        return CompatBufferBuilder.over(pack.buffer(type));
    }

    /** The 1.21.1 {@code RenderType.draw(MeshData)} seen by a mod's 1.20.1 {@code end(BufferBuilder, VertexSorting)} override: the builder that holds the mesh. */
    public static CompatBufferBuilder builderOf(MeshData mesh) {
        return CompatBufferBuilder.ofMesh(mesh);
    }

    /** The sorting argument of the same call: 1.21.1 sorts when the mesh is built, so the sorting is only a hint here (distance to the origin). */
    public static VertexSorting sortingOf(MeshData mesh) {
        return VertexSorting.DISTANCE_TO_ORIGIN;
    }

    /**
     * {@code super.end(builder, sorting)} of a mod's {@code RenderType} subclass: the vanilla draw of the finished builder (set up the state, draw the mesh,
     * clear the state). It does not go through {@code draw(MeshData)}: the bridge of the mod's override lives there and would call the override again.
     */
    public static void end(RenderType type, CompatBufferBuilder builder, VertexSorting sorting) {
        if (!builder.isBuilding()) return;
        MeshData mesh = builder.end();
        if (mesh == null) return;
        type.setupRenderState();
        BufferUploader.drawWithShader(mesh);
        type.clearRenderState();
    }
}
