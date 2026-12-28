package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;

/**
 * One section compile of the layer's copy of 1.20.1's {@code RebuildTask.compile} (RebuildTaskLegacy1201Mixin), on the thread that runs it.
 * In 1.20.1 {@code ChunkBufferBuilderPack.builder(type)} answered the one builder of that layer that the compile was filling, and a mod drawing its
 * own geometry into the section (from an injection into {@code compile}) wrote into it, beginning it with {@code RenderChunk.beginLayer} when the
 * compile had not. 1.21.1's pack holds only the memory; the compile keeps its builders itself. While the copy runs, the pack's {@code builder(type)}
 * answers the builder over the compile's own one for that layer, and the layers a mod begins are built with the others.
 */
public final class SectionCompileScope1201 {
    private static final ThreadLocal<SectionCompileScope1201> CURRENT = new ThreadLocal<>();

    private final SectionBufferBuilderPack pack;
    private final Map<RenderType, BufferBuilder> builders;
    private final Map<RenderType, CompatBufferBuilder> handedOut = new IdentityHashMap<>();
    private final SectionCompileScope1201 outer;

    private SectionCompileScope1201(SectionBufferBuilderPack pack, Map<RenderType, BufferBuilder> builders, SectionCompileScope1201 outer) {
        this.pack = pack;
        this.builders = builders;
        this.outer = outer;
    }

    /** Starts the compile of one section: {@code builders} is the compile's own layer to builder map. */
    public static SectionCompileScope1201 enter(SectionBufferBuilderPack pack, Map<RenderType, BufferBuilder> builders) {
        SectionCompileScope1201 scope = new SectionCompileScope1201(pack, builders, CURRENT.get());
        CURRENT.set(scope);
        return scope;
    }

    public void exit() {
        if (outer == null) CURRENT.remove();
        else CURRENT.set(outer);
    }

    /** {@code pack.builder(type)} during a compile of that pack on this thread; null otherwise. */
    static CompatBufferBuilder builderOf(SectionBufferBuilderPack pack, RenderType type) {
        SectionCompileScope1201 scope = CURRENT.get();
        if (scope == null || scope.pack != pack) return null;
        CompatBufferBuilder b = scope.handedOut.get(type);
        if (b == null) {
            b = CompatBufferBuilder.over(pack.buffer(type));
            scope.handedOut.put(type, b);
        }
        BufferBuilder own = scope.builders.get(type);
        if (own != null && b.started() == null) b.adopt(own);
        return b;
    }

    /** The builder of {@code type}: the compile's own, else the one a mod began through {@link #builderOf}; null when the layer was never begun. */
    public BufferBuilder builder(RenderType type) {
        BufferBuilder own = builders.get(type);
        if (own != null) return own;
        CompatBufferBuilder b = handedOut.get(type);
        return b == null ? null : b.started();
    }
}
