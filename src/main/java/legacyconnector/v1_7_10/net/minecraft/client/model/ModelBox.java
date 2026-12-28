package legacyconnector.v1_7_10.net.minecraft.client.model;

import net.minecraft.client.model.geom.ModelPart;

/** A textured box; becomes a modern {@link ModelPart.Cube}, which uses the identical UV unwrapping. */
public class ModelBox {
    // Declaration order matters: mods read these by field index (ObfuscationReflectionHelper.getPrivateValue(.., 1)).
    private PositionTextureVertex[] vertexPositions;
    /** The six faces (west, east, down, up, north, south as in vanilla's unwrapping), for code that reads or adjusts vertices. */
    public TexturedQuad[] quadList;
    public final float posX1;
    public final float posY1;
    public final float posZ1;
    public final float posX2;
    public final float posY2;
    public final float posZ2;
    public String field_78247_g;
    final ModelPart.Cube mcc$cube;
    /** No thickness: two of its faces lie in one plane. */
    final boolean mcc$flat;
    /** The quads made here: a subclass that put its own in {@link #quadList} (a box with fractional sizes) is drawn from those. */
    private final TexturedQuad[] mcc$plainQuads;
    /** A box that draws itself, as recorded by its first draw: x, y, z, u, v, normal per vertex. */
    private float[] mcc$recorded;
    private float mcc$recordedScale;
    private boolean mcc$immediate;
    final float mcc$grow;

    public ModelBox(ModelRenderer renderer, int u, int v, float x, float y, float z, int w, int h, int d, float grow) {
        this.posX1 = x;
        this.posY1 = y;
        this.posZ1 = z;
        this.posX2 = x + w;
        this.posY2 = y + h;
        this.posZ2 = z + d;
        this.mcc$grow = grow;
        this.mcc$flat = grow == 0.0F && (w == 0 || h == 0 || d == 0);
        // Models are built by common code too (entity constructors); only a client has the modern cube class.
        this.mcc$cube = net.neoforged.fml.loading.FMLLoader.getCurrent().getDist() == net.neoforged.api.distmarker.Dist.CLIENT
                ? org.kylebeep.legacyconnector.client.FlatBoxes.cube(u, v, x, y, z, w, h, d, grow, renderer.mirror, renderer.textureWidth, renderer.textureHeight)
                : null;
        // vanilla 1.7.10's unwrapping (a mirrored box flips x), so code reading or drawing the quads sees the real UVs
        float x1 = x - grow, y1 = y - grow, z1 = z - grow;
        float x2 = x + w + grow, y2 = y + h + grow, z2 = z + d + grow;
        if (renderer.mirror) {
            float t = x2;
            x2 = x1;
            x1 = t;
        }
        PositionTextureVertex p0 = new PositionTextureVertex(x1, y1, z1, 0.0F, 0.0F);
        PositionTextureVertex p1 = new PositionTextureVertex(x2, y1, z1, 0.0F, 8.0F);
        PositionTextureVertex p2 = new PositionTextureVertex(x2, y2, z1, 8.0F, 8.0F);
        PositionTextureVertex p3 = new PositionTextureVertex(x1, y2, z1, 8.0F, 0.0F);
        PositionTextureVertex p4 = new PositionTextureVertex(x1, y1, z2, 0.0F, 0.0F);
        PositionTextureVertex p5 = new PositionTextureVertex(x2, y1, z2, 0.0F, 8.0F);
        PositionTextureVertex p6 = new PositionTextureVertex(x2, y2, z2, 8.0F, 8.0F);
        PositionTextureVertex p7 = new PositionTextureVertex(x1, y2, z2, 8.0F, 0.0F);
        this.vertexPositions = new PositionTextureVertex[] {p0, p1, p2, p3, p4, p5, p6, p7};
        float tw = renderer.textureWidth, th = renderer.textureHeight;
        this.quadList = new TexturedQuad[] {
                new TexturedQuad(new PositionTextureVertex[] {p5, p1, p2, p6}, u + d + w, v + d, u + d + w + d, v + d + h, tw, th),
                new TexturedQuad(new PositionTextureVertex[] {p0, p4, p7, p3}, u, v + d, u + d, v + d + h, tw, th),
                new TexturedQuad(new PositionTextureVertex[] {p5, p4, p0, p1}, u + d, v, u + d + w, v + d, tw, th),
                new TexturedQuad(new PositionTextureVertex[] {p2, p3, p7, p6}, u + d + w, v + d, u + d + w + w, v, tw, th),
                new TexturedQuad(new PositionTextureVertex[] {p1, p0, p3, p2}, u + d, v + d, u + d + w, v + d + h, tw, th),
                new TexturedQuad(new PositionTextureVertex[] {p4, p5, p6, p7}, u + d + w + d, v + d, u + d + w + d + w, v + d + h, tw, th)};
        if (renderer.mirror) for (TexturedQuad q : quadList) q.flipFace();
        this.mcc$plainQuads = quadList;
    }

    private static final ClassValue<Boolean> OVERRIDES_RENDER = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != ModelBox.class; c = c.getSuperclass()) {
                try {
                    c.getDeclaredMethod("render", legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.class, float.class);
                    return true;
                } catch (NoSuchMethodException | LinkageError ignored) {
                    // not declared here
                }
            }
            return false;
        }
    };
    private static final java.util.Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The box is not the plain cube its constructor made: its class overrides render, or its quads were replaced. */
    boolean mcc$drawsItself() {
        if (quadList == mcc$plainQuads && (getClass() == ModelBox.class || !OVERRIDES_RENDER.get(getClass()))) return false;
        return FAILED.isEmpty() || !FAILED.contains(getClass());
    }

    /**
     * Records what {@link #render} draws, once per scale: 1.7.10 called it a single time too, while the part's display list was compiled at the scale
     * of its first draw (the scale ModelRenderer passes here). A box two parts share, or a part compiled again, is recorded again. Answers false for a box
     * whose drawing is more than plain quads (its own colours, another primitive, GL calls of its own); {@link #mcc$drawImmediate} draws that one.
     */
    boolean mcc$record(float scale) {
        if (!mcc$immediate && (mcc$recorded == null || mcc$recordedScale != scale)) {
            mcc$recordedScale = scale;
            var recorder = new legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$Recorder();
            try {
                render(recorder, scale);
                mcc$recorded = recorder.quads();
            } catch (RuntimeException | LinkageError e) {
                mcc$failed(e);
                return true;
            }
            mcc$immediate = mcc$recorded == null;
        }
        return !mcc$immediate;
    }

    /** Draws the recorded quads like a modern cube; the scale is in the vertices already. */
    void mcc$drawRecorded(com.mojang.blaze3d.vertex.PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light, int overlay, int color) {
        float[] q = mcc$recorded;
        if (q == null) return;
        var at = new org.joml.Vector3f();
        var n = new org.joml.Vector3f();
        for (int i = 0; i + 7 < q.length; i += 8) {
            pose.pose().transformPosition(q[i], q[i + 1], q[i + 2], at);
            pose.transformNormal(q[i + 5], q[i + 6], q[i + 7], n);
            buffer.addVertex(at.x, at.y, at.z, color, q[i + 3], q[i + 4], overlay, light, n.x, n.y, n.z);
        }
    }

    void mcc$drawImmediate(float scale) {
        var tessellator = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        try {
            render(tessellator, scale);
        } catch (RuntimeException | LinkageError e) {
            tessellator.mcc$reset();
            mcc$failed(e);
        }
    }

    private void mcc$failed(Throwable e) {
        if (FAILED.add(getClass())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render")
                .warn("Model box {} failed to draw itself; its cube is drawn the plain way", getClass().getName(), e);
    }

    /** Draws the box's quads (1.7.10's immediate-mode path: the caller binds the texture). */
    public void render(legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator tessellator, float scale) {
        for (TexturedQuad q : quadList) q.draw(tessellator, scale);
    }

    public ModelBox func_78244_a(String name) {
        this.field_78247_g = name;
        return this;
    }
}
