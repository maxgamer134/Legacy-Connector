package legacyconnector.v1_7_10.net.minecraft.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.client.LegacyArmorPose;
import org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.7.10 model part. Rendering applies the legacy transform (rotation point, Z-Y-X rotation, offsets) to the active
 * {@link PoseStack} and emits the boxes into an entity buffer for the currently bound texture.
 */
public class ModelRenderer implements LegacyArmorPose.Part {
    public float textureWidth;
    public float textureHeight;
    private int textureOffsetX;
    private int textureOffsetY;
    public float rotationPointX;
    public float rotationPointY;
    public float rotationPointZ;
    public float rotateAngleX;
    public float rotateAngleY;
    public float rotateAngleZ;
    public boolean mirror;
    public boolean showModel = true;
    public boolean isHidden;
    public List cubeList = new ArrayList();
    public List childModels;
    public final String boxName;
    private final ModelBase baseModel;
    public float offsetX;
    public float offsetY;
    public float offsetZ;
    /** 1.7.10 compiled a part into a display list the first time it was drawn; code that copies models (Morph) keeps only the parts that were. */
    public boolean compiled;
    public int displayList;
    /** The scale of the first render call: 1.7.10 baked the boxes into the display list at that scale and reused it for every later call. */
    private float compiledScale = 0.0625F;
    private final org.kylebeep.legacyconnector.v1_7_10.client.PartLayers mcc$layers = new org.kylebeep.legacyconnector.v1_7_10.client.PartLayers(this::mcc$boxes);

    public ModelRenderer(ModelBase model, String name) {
        this.textureWidth = 64.0F;
        this.textureHeight = 32.0F;
        this.baseModel = model;
        this.boxName = name;
        model.boxList.add(this);
        setTextureSize(model.textureWidth, model.textureHeight);
    }

    public ModelRenderer(ModelBase model) {
        this(model, null);
    }

    public ModelRenderer(ModelBase model, int u, int v) {
        this(model);
        setTextureOffset(u, v);
    }

    public void addChild(ModelRenderer child) {
        if (childModels == null) childModels = new ArrayList();
        childModels.add(child);
    }

    public ModelRenderer setTextureOffset(int u, int v) {
        this.textureOffsetX = u;
        this.textureOffsetY = v;
        return this;
    }

    public ModelRenderer addBox(String name, float x, float y, float z, int w, int h, int d) {
        name = boxName + "." + name;
        TextureOffset off = baseModel.getTextureOffset(name); // a model may answer with places of its own
        if (off != null) setTextureOffset(off.textureOffsetX, off.textureOffsetY);
        cubeList.add(new ModelBox(this, textureOffsetX, textureOffsetY, x, y, z, w, h, d, 0.0F).func_78244_a(name));
        return this;
    }

    public ModelRenderer addBox(float x, float y, float z, int w, int h, int d) {
        cubeList.add(new ModelBox(this, textureOffsetX, textureOffsetY, x, y, z, w, h, d, 0.0F));
        return this;
    }

    public void addBox(float x, float y, float z, int w, int h, int d, float grow) {
        cubeList.add(new ModelBox(this, textureOffsetX, textureOffsetY, x, y, z, w, h, d, grow));
    }

    public void setRotationPoint(float x, float y, float z) {
        rotationPointX = x;
        rotationPointY = y;
        rotationPointZ = z;
    }

    public ModelRenderer setTextureSize(int w, int h) {
        textureWidth = w;
        textureHeight = h;
        return this;
    }

    public void render(float scale) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesNet.Client.modelPartDrawn(this);
        if (isHidden || !showModel) return;
        mcc$compile(scale);
        PoseStack pose = RenderContext.pose();
        if (pose == null) return;
        pose.pushPose();
        pose.translate(offsetX, offsetY, offsetZ);
        transform(pose, scale);
        draw(pose, compiledScale);
        if (childModels != null) for (Object c : childModels) ((ModelRenderer) c).render(scale);
        pose.popPose();
    }

    /**
     * The boxes become a display list, at the scale of the first call for good. The part draws its boxes itself here; its list is only filled for those who
     * call it: a kind of part of a mod's own, or a mod that asks for it (Forge mods reach this method and the two fields by reflection).
     */
    private void compileDisplayList(float scale) {
        compiledScale = scale;
        // the list goes on for good: a mod that makes its model anew for every frame must not keep them all through it
        var self = new java.lang.ref.WeakReference<>(this);
        displayList = DisplayLists.part(() -> {
            PoseStack pose = RenderContext.pose();
            ModelRenderer part = self.get();
            if (pose != null && part != null) part.draw(pose, scale);
        });
        compiled = true;
    }

    private void mcc$compile(float scale) {
        if (compiled) return;
        if (getClass() != ModelRenderer.class) {
            compileDisplayList(scale);
            return;
        }
        compiledScale = scale;
        displayList = DisplayLists.generate(1);
        compiled = true;
    }

    /** The part alone, turned about Y, X and Z in this order; its offset and children are left out (the wolf's head and tail). */
    public void renderWithRotation(float scale) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesNet.Client.modelPartDrawn(this);
        if (isHidden || !showModel) return;
        mcc$compile(scale);
        PoseStack pose = RenderContext.pose();
        if (pose == null) return;
        pose.pushPose();
        try {
            if (!mcc$armorPose(pose, scale)) {
                pose.translate(rotationPointX * scale, rotationPointY * scale, rotationPointZ * scale);
                pose.mulPose(new Quaternionf().rotationYXZ(rotateAngleY, rotateAngleX, rotateAngleZ));
            }
            draw(pose, compiledScale);
        } finally {
            pose.popPose();
        }
    }

    /** Applies this part's transform to the stack without drawing (used to attach other renders to a part). */
    public void postRender(float scale) {
        if (isHidden || !showModel) return;
        mcc$compile(scale);
        PoseStack pose = RenderContext.pose();
        if (pose != null) transform(pose, scale);
    }

    @Override
    public float mcc$reach(Vector3f direction, float scale) {
        float reach = Float.NEGATIVE_INFINITY;
        for (Object o : cubeList) if (o instanceof ModelBox box) {
            reach = Math.max(reach, LegacyArmorPose.boxReach(direction, box.posX1, box.posY1, box.posZ1, box.posX2, box.posY2, box.posZ2));
        }
        if (childModels != null) for (Object o : childModels) {
            ModelRenderer child = (ModelRenderer) o;
            if (child.showModel && !child.isHidden) reach = Math.max(reach, LegacyArmorPose.childReach(child, direction, scale,
                    child.rotationPointX, child.rotationPointY, child.rotationPointZ, child.offsetX, child.offsetY, child.offsetZ,
                    child.rotateAngleX, child.rotateAngleY, child.rotateAngleZ));
        }
        return reach;
    }

    /** A legacy armor part takes the pose of the wearer's modern model (LegacyArmorPose). */
    private boolean mcc$armorPose(PoseStack pose, float scale) {
        return org.kylebeep.legacyconnector.client.LegacyArmorPose.transform(this, pose, scale, rotationPointX,
                org.kylebeep.legacyconnector.client.LegacyArmorPose.atOrigin(rotationPointX, rotationPointY, rotationPointZ, rotateAngleX, rotateAngleY, rotateAngleZ));
    }

    private void transform(PoseStack pose, float scale) {
        if (mcc$armorPose(pose, scale)) return;
        pose.translate(rotationPointX * scale, rotationPointY * scale, rotationPointZ * scale);
        if (rotateAngleX != 0 || rotateAngleY != 0 || rotateAngleZ != 0) {
            pose.mulPose(new Quaternionf().rotationZYX(rotateAngleZ, rotateAngleY, rotateAngleX));
        }
    }

    private void mcc$boxes(org.kylebeep.legacyconnector.v1_7_10.client.PartLayers.Boxes to) {
        for (Object o : cubeList) if (o instanceof ModelBox b) to.box(b.posX1, b.posY1, b.posZ1, b.posX2, b.posY2, b.posZ2, b.mcc$grow);
    }

    private void draw(PoseStack pose, float scale) {
        if (cubeList.isEmpty()) return;
        // Modern cubes are emitted in 1/16 units; legacy passes the unit scale explicitly (almost always 1/16).
        boolean rescale = Math.abs(scale - 0.0625F) > 1.0E-6F;
        if (rescale) {
            pose.pushPose();
            pose.scale(scale * 16.0F, scale * 16.0F, scale * 16.0F);
        }
        var buffer = RenderContext.modelBuffer(mcc$layers, pose.last());
        int light = RenderContext.lightOrForced(), overlay = RenderContext.overlay(), color = RenderContext.argb();
        boolean own = false, apart = RenderContext.flatBoxesApart(), flat = false;
        for (Object o : cubeList) {
            ModelBox box = (ModelBox) o;
            if (box.mcc$drawsItself()) own = true;
            else if (apart && box.mcc$flat) flat = true;
            else box.mcc$cube.compile(pose.last(), buffer, light, overlay, color);
        }
        if (rescale) pose.popPose();
        if (!own && !flat) return;
        // a mod's own kind of box (Tabula 5 models have fractional sizes, which 1.7.10's box has not) carries the scale in its vertices
        boolean immediate = false;
        if (own) for (Object o : cubeList) {
            ModelBox box = (ModelBox) o;
            if (!box.mcc$drawsItself()) continue;
            if (box.mcc$record(scale)) box.mcc$drawRecorded(pose.last(), buffer, light, overlay, color);
            else immediate = true;
        }
        // from here on each one ends the buffer the boxes before were written to
        if (flat) {
            if (rescale) {
                pose.pushPose();
                pose.scale(scale * 16.0F, scale * 16.0F, scale * 16.0F);
            }
            var flats = RenderContext.flatModelBuffer(mcc$layers, pose.last());
            for (Object o : cubeList) {
                ModelBox box = (ModelBox) o;
                if (box.mcc$flat && !box.mcc$drawsItself()) box.mcc$cube.compile(pose.last(), flats, light, overlay, color);
            }
            if (rescale) pose.popPose();
        }
        if (immediate) for (Object o : cubeList) {
            ModelBox box = (ModelBox) o;
            if (box.mcc$drawsItself() && !box.mcc$record(scale)) box.mcc$drawImmediate(scale);
        }
    }
}
