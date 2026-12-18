package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import it.unimi.dsi.fastutil.objects.AbstractObjectList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/**
 * 1.16's {@code ModelRenderer} (Mojang: {@code ModelPart}) was built in code: {@code new ModelRenderer(model, u, v)}, then {@code addBox}, {@code texOffs},
 * {@code addChild}, {@code mirror}. 1.17 bakes parts from layer definitions; 1.21.1's {@code ModelPart} is final and takes its cubes and children in the
 * constructor, but keeps the list and the map it is given. A legacy part is a {@code ModelPart} built with a mutable list and map; the 1.16 builder
 * calls add cubes and children to them, the texture offset, size and mirror flag the next cube uses live here. 1.16's {@code Model.texWidth/texHeight}
 * (gone in 1.17) are kept per model and give a new part its texture size.
 */
public final class Parts1165 {
    private Parts1165() {}

    /** What a 1.16 part knew besides its cubes: where the next cube's texture starts, the texture size, the mirror flag. */
    static final class Data {
        final List<ModelPart.Cube> cubes;
        final Map<String, ModelPart> children;
        int u;
        int v;
        float texWidth = 64.0F;
        float texHeight = 32.0F;
        boolean mirror;

        Data(List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
            this.cubes = cubes;
            this.children = children;
        }
    }

    private static final Map<ModelPart, Data> PARTS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Model, int[]> TEXTURE_SIZES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final java.util.Set<Direction> ALL_FACES = EnumSet.allOf(Direction.class);

    private static ModelPart make(float texWidth, float texHeight, int u, int v) {
        List<ModelPart.Cube> cubes = new ArrayList<>();
        Map<String, ModelPart> children = new LinkedHashMap<>();
        ModelPart part = new ModelPart(cubes, children);
        Data data = new Data(cubes, children);
        data.texWidth = texWidth;
        data.texHeight = texHeight;
        data.u = u;
        data.v = v;
        PARTS.put(part, data);
        return part;
    }

    private static Data data(ModelPart part) {
        Data d = PARTS.get(part);
        if (d == null) d = adoptBaked(part);
        if (d == null) throw new IllegalStateException("A baked 1.17+ model part cannot take 1.16 boxes");
        return d;
    }

    private static final java.lang.reflect.Field CUBES = partField("cubes");
    private static final java.lang.reflect.Field CHILDREN = partField("children");

    private static java.lang.reflect.Field partField(String name) {
        try {
            java.lang.reflect.Field f = ModelPart.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * A part 1.21.1 baked from a layer definition (a humanoid model's head, which a 1.16 armor model empties and hangs its own boxes under): its cube list
     * and child map become mutable copies, so the 1.16 builder calls work on it as on a part built with {@code new} (texture size 64 x 32, 1.16's default).
     */
    @SuppressWarnings("unchecked")
    private static synchronized Data adoptBaked(ModelPart part) {
        Data d = PARTS.get(part);
        if (d != null || part == null || CUBES == null || CHILDREN == null) return d;
        try {
            Object cubes = CUBES.get(part);
            List<ModelPart.Cube> ownCubes = cubes instanceof ArrayList<?> || cubes instanceof it.unimi.dsi.fastutil.objects.ObjectArrayList<?>
                    ? (List<ModelPart.Cube>) cubes : new it.unimi.dsi.fastutil.objects.ObjectArrayList<>((List<ModelPart.Cube>) cubes);
            Map<String, ModelPart> ownChildren = new LinkedHashMap<>((Map<String, ModelPart>) CHILDREN.get(part));
            CUBES.set(part, ownCubes);
            CHILDREN.set(part, ownChildren);
            d = new Data(ownCubes, ownChildren);
            PARTS.put(part, d);
            return d;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    // ---- constructors

    /** {@code new ModelRenderer(model)}: the model's texture size, texture offset 0, 0. */
    public static ModelPart create(Model model) {
        return create(model, 0, 0);
    }

    /** {@code new ModelRenderer(model, u, v)}. */
    public static ModelPart create(Model model, int u, int v) {
        int[] size = model == null ? null : TEXTURE_SIZES.get(model);
        return make(size != null ? size[0] : 64, size != null ? size[1] : 32, u, v);
    }

    /** {@code new ModelRenderer(texWidth, texHeight, u, v)}. */
    public static ModelPart create(int texWidth, int texHeight, int u, int v) {
        return make(texWidth, texHeight, u, v);
    }

    // ---- builder

    public static ModelPart setTexSize(ModelPart part, int width, int height) {
        Data d = data(part);
        d.texWidth = width;
        d.texHeight = height;
        return part;
    }

    public static ModelPart texOffs(ModelPart part, int u, int v) {
        Data d = data(part);
        d.u = u;
        d.v = v;
        return part;
    }

    public static boolean getMirror(ModelPart part) {
        Data d = PARTS.get(part);
        return d != null && d.mirror;
    }

    public static void setMirror(ModelPart part, boolean mirror) {
        Data d = PARTS.get(part);
        if (d != null) d.mirror = mirror;
    }

    public static ModelPart addBox(ModelPart part, float x, float y, float z, float w, float h, float d) {
        return box(part, x, y, z, w, h, d, 0.0F, 0.0F, 0.0F, data(part).mirror);
    }

    /** {@code addBox(x, y, z, w, h, d, grow)}: 1.16's seven-float overload is void. */
    public static void addBox(ModelPart part, float x, float y, float z, float w, float h, float d, float grow) {
        box(part, x, y, z, w, h, d, grow, grow, grow, data(part).mirror);
    }

    /** {@code addBox(x, y, z, w, h, d, growX, growY, growZ)}. */
    public static void addBox(ModelPart part, float x, float y, float z, float w, float h, float d, float gx, float gy, float gz) {
        box(part, x, y, z, w, h, d, gx, gy, gz, data(part).mirror);
    }

    public static ModelPart addBox(ModelPart part, float x, float y, float z, float w, float h, float d, boolean mirror) {
        return box(part, x, y, z, w, h, d, 0.0F, 0.0F, 0.0F, mirror);
    }

    public static void addBox(ModelPart part, float x, float y, float z, float w, float h, float d, float grow, boolean mirror) {
        box(part, x, y, z, w, h, d, grow, grow, grow, mirror);
    }

    /** {@code addBox(name, x, y, z, w, h, d, grow, u, v)}: a named box with its own texture offset. */
    public static ModelPart addBox(ModelPart part, String name, float x, float y, float z, int w, int h, int d, float grow, int u, int v) {
        Data data = data(part);
        int ou = data.u;
        int ov = data.v;
        data.u = u;
        data.v = v;
        box(part, x, y, z, w, h, d, grow, grow, grow, data.mirror);
        data.u = ou;
        data.v = ov;
        return part;
    }

    private static ModelPart box(ModelPart part, float x, float y, float z, float w, float h, float d, float gx, float gy, float gz, boolean mirror) {
        Data data = data(part);
        data.cubes.add(new ModelPart.Cube(data.u, data.v, x, y, z, w, h, d, gx, gy, gz, mirror, data.texWidth, data.texHeight, ALL_FACES));
        return part;
    }

    public static void addChild(ModelPart part, ModelPart child) {
        Data d = data(part);
        d.children.put("legacy_" + d.children.size(), child);
    }

    // ---- Model.texWidth / texHeight (gone in 1.17)

    public static int texWidth(Model model) {
        int[] s = TEXTURE_SIZES.get(model);
        return s != null ? s[0] : 64;
    }

    public static int texHeight(Model model) {
        int[] s = TEXTURE_SIZES.get(model);
        return s != null ? s[1] : 32;
    }

    public static void setTexWidth(Model model, int width) {
        TEXTURE_SIZES.computeIfAbsent(model, m -> new int[] {64, 32})[0] = width;
    }

    public static void setTexHeight(Model model, int height) {
        TEXTURE_SIZES.computeIfAbsent(model, m -> new int[] {64, 32})[1] = height;
    }

    /** {@code Model.accept(part)}: 1.16 models were part consumers that ignored the parts (vanilla's accept did nothing). */
    public static void accept(Object model, Object part) {
    }

    // ---- mod classes that extend 1.16's ModelRenderer (rendering leftovers, 2026-12-17)
    // super(model[, u, v]) / super(texWidth, texHeight, u, v) of a subclass becomes 1.21.1's super(cubes, children) (the loader opens the final class
    // for it): the =args tokens make the mutable list and map, and the post hook registers the new part with them, so the 1.16 builder calls work on
    // the subclass as on a part built with new. The list and map wait in a thread-local between the two (nothing else runs in between: ModelPart's
    // constructor only stores them).

    private static final ThreadLocal<Object[]> PENDING = new ThreadLocal<>();

    /** {@code =args} token: the cube list the subclass hands to ModelPart's constructor. */
    public static List<ModelPart.Cube> pendingCubes() {
        List<ModelPart.Cube> cubes = new ArrayList<>();
        PENDING.set(new Object[] {cubes, null});
        return cubes;
    }

    /** {@code =args} token: the child map, after {@link #pendingCubes()}. */
    public static Map<String, ModelPart> pendingChildren() {
        Map<String, ModelPart> children = new LinkedHashMap<>();
        Object[] p = PENDING.get();
        if (p != null) p[1] = children;
        return children;
    }

    @SuppressWarnings("unchecked")
    private static void adopt(Object part, float texWidth, float texHeight, int u, int v) {
        Object[] p = PENDING.get();
        PENDING.remove();
        if (!(part instanceof ModelPart mp) || p == null || p[1] == null) return;
        Data data = new Data((List<ModelPart.Cube>) p[0], (Map<String, ModelPart>) p[1]);
        data.texWidth = texWidth;
        data.texHeight = texHeight;
        data.u = u;
        data.v = v;
        PARTS.put(mp, data);
    }

    /** Post hook of {@code super(model)}. */
    public static void adoptSubclass(Object part, Object model) {
        adoptSubclass(part, model, 0, 0);
    }

    /** Post hook of {@code super(model, u, v)}. */
    public static void adoptSubclass(Object part, Object model, int u, int v) {
        int[] size = model instanceof Model m ? TEXTURE_SIZES.get(m) : null;
        adopt(part, size != null ? size[0] : 64, size != null ? size[1] : 32, u, v);
    }

    /** Post hook of {@code super(texWidth, texHeight, u, v)}. */
    public static void adoptSubclass(Object part, int texWidth, int texHeight, int u, int v) {
        adopt(part, texWidth, texHeight, u, v);
    }

    /** {@code =args} token of 1.16's {@code new ModelBox(...)}: 1.17's cube also takes the faces it draws; 1.16 drew all six. */
    public static java.util.Set<Direction> allFaces() {
        return ALL_FACES;
    }

    /** {@code part.createShallowCopy()} of 1.16: a part with the same pose, texture size, offset and mirror flag, without cubes or children. */
    public static ModelPart createShallowCopy(ModelPart part) {
        Data d = PARTS.get(part);
        ModelPart copy = d != null ? make(d.texWidth, d.texHeight, d.u, d.v) : make(64.0F, 32.0F, 0, 0);
        if (d != null) PARTS.get(copy).mirror = d.mirror;
        copy.copyFrom(part);
        return copy;
    }

    // ---- ModelRenderer.children (round 3): 1.16 kept an ObjectList; 1.21.1 keeps a name -> part Map (opened by the access transformer). The legacy
    // field read gets a live list view of the same storage, so a mod that walks or changes a part's children changes the real part. ModelRenderer.cubes
    // is RemovedFields1165.partCubes: it swaps a baked part's immutable list for a mutable one once, so mods can edit vanilla parts' boxes too.

    /** {@code part.children} of 1.16: the child parts in order; an added child gets a generated name, as {@link #addChild} gives it. */
    public static ObjectList<ModelPart> children(ModelPart part) {
        return new ChildView(part.children);
    }

    static final class ChildView extends AbstractObjectList<ModelPart> {
        private final Map<String, ModelPart> map;

        ChildView(Map<String, ModelPart> map) {
            this.map = map;
        }

        private String keyAt(int index) {
            if (index < 0 || index >= map.size()) throw new IndexOutOfBoundsException(index);
            java.util.Iterator<String> it = map.keySet().iterator();
            for (int i = 0; i < index; i++) it.next();
            return it.next();
        }

        @Override public ModelPart get(int index) { return map.get(keyAt(index)); }
        @Override public int size() { return map.size(); }
        @Override public ModelPart set(int index, ModelPart value) { return map.put(keyAt(index), value); }
        @Override public ModelPart remove(int index) { return map.remove(keyAt(index)); }
        @Override public void clear() { map.clear(); }

        @Override
        public void add(int index, ModelPart value) {
            if (index != map.size()) throw new UnsupportedOperationException("1.21.1 keeps a part's children by name: they can only be appended");
            String key = "legacy_" + map.size();
            for (int n = map.size() + 1; map.containsKey(key); n++) key = "legacy_" + n;
            map.put(key, value);
        }
    }
}
