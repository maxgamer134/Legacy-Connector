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

    /** The translation of the shared buffer now, for {@link #mcc$takeBack}. */
    public static double[] mcc$shift() {
        return new double[] {INSTANCE.buffer.xOffset, INSTANCE.buffer.yOffset, INSTANCE.buffer.zOffset};
    }

    /**
     * A legacy renderer threw between its setTranslation and the one that takes it back: the translation is again what it was before the renderer. 1.12.2 ended
     * with such an error; here the game goes on, and whatever was drawn later with the shared buffer stood that far beside its place.
     */
    public static void mcc$takeBack(double[] shift) {
        INSTANCE.buffer.setTranslation(shift[0], shift[1], shift[2]);
    }

    /** Leaves a draw a failed legacy renderer began and never ended (see the render context setup). */
    public static void mcc$reset() {
        if (INSTANCE.buffer.isDrawing) INSTANCE.buffer.mcc$abort();
    }
}
