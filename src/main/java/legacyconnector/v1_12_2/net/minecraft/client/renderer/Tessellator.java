package legacyconnector.v1_12_2.net.minecraft.client.renderer;

/** 1.12.2 Tessellator: the shared buffer builder, drawn into the active render context on {@link #draw()}. */
public class Tessellator {
    private final BufferBuilder buffer;
    private final WorldVertexBufferUploader vboUploader = new WorldVertexBufferUploader();
    private static final Tessellator INSTANCE = new Tessellator(2097152);

    public static Tessellator getInstance() {
        return INSTANCE;
    }

    public Tessellator(int bufferSize) {
        buffer = new BufferBuilder(bufferSize);
    }

    public void draw() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("BB.draw", buffer);
        buffer.finishDrawing();
        vboUploader.draw(buffer);
    }

    public BufferBuilder getBuffer() {
        return buffer;
    }

    static {
        org.kylebeep.legacyconnector.core.client.SharedTessellators.add(new org.kylebeep.legacyconnector.core.client.SharedTessellators.Shared() {
            /** A thread that builds chunks has nothing to do with it: this one belongs to the render thread. */
            private static boolean foreign() {
                return net.minecraft.client.Minecraft.getInstance() != null && !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
            }

            @Override
            public boolean atRest() {
                BufferBuilder b = INSTANCE.buffer;
                return !b.isDrawing && b.xOffset == 0 && b.yOffset == 0 && b.zOffset == 0 || foreign();
            }

            @Override
            public double[] now() {
                if (foreign()) return null;
                BufferBuilder b = INSTANCE.buffer;
                return new double[] {b.xOffset, b.yOffset, b.zOffset, b.isDrawing ? 1.0D : 0.0D};
            }

            @Override
            public void translation(double x, double y, double z) {
                INSTANCE.buffer.setTranslation(x, y, z);
            }

            @Override
            public void drop() {
                mcc$reset();
            }
        });
    }

    /** Leaves a draw a failed legacy renderer began and never ended (see the render context setup). */
    public static void mcc$reset() {
        if (INSTANCE.buffer.isDrawing) INSTANCE.buffer.mcc$abort();
    }
}
