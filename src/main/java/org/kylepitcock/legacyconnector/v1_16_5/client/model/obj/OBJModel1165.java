package org.kylepitcock.legacyconnector.v1_16_5.client.model.obj;

import com.google.common.collect.Multimap;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.Transformation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.client.model.IModelBuilder;
import net.neoforged.neoforge.client.model.obj.ObjMaterialLibrary;
import net.neoforged.neoforge.client.model.obj.ObjModel;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.kylepitcock.legacyconnector.v1_16_5.client.model.IMultipartModelGeometry1165;
import org.kylepitcock.legacyconnector.v1_18_2.client.model.IModelConfiguration1182;
import org.kylepitcock.legacyconnector.v1_18_2.client.model.IModelGeometryPart1182;
import org.kylepitcock.legacyconnector.v1_18_2.client.model.ModelLoaderRegistry1182;

/**
 * Forge 36's {@code OBJModel} (Forge 41+: NeoForge's {@link ObjModel}). The file is read by NeoForge's OBJ parser, the quads are made by its
 * {@code makeQuad}: the two loaders are the same code, renamed. What this class keeps is Forge 36's shape, which mods reach into by reflection (Immersive
 * Engineering reads {@code parts}, {@code texCoords}, {@code makeQuad}, {@code ModelGroup.parts}, {@code ModelObject.meshes}, {@code ModelMesh.faces} and
 * {@code mat} by name): plain maps where NeoForge has multimaps, the same private field and method names and types. Materials are NeoForge's
 * {@link ObjMaterialLibrary.Material}, whose fields are Forge 36's {@code MaterialLibrary.Material}'s.
 */
public class OBJModel1165 implements IMultipartModelGeometry1165<OBJModel1165> {
    private final Map<String, ModelGroup> parts = new LinkedHashMap<>();
    private final Set<String> rootComponentNames;
    private Set<String> allComponentNames;
    private final List<Vector3f> positions;
    private final List<Vec2> texCoords;
    private final List<Vector3f> normals;
    private final List<Vector4f> colors;

    public final boolean detectCullableFaces;
    public final boolean diffuseLighting;
    public final boolean flipV;
    public final boolean ambientToFullbright;
    public final ResourceLocation modelLocation;
    @Nullable
    public final String materialLibraryOverrideLocation;

    /** The NeoForge model this one was read as: its {@code makeQuad} makes the quads (it reads the same lists). */
    private final ObjModel parsed;

    OBJModel1165(ObjModel parsed, ModelSettings settings) {
        this.parsed = parsed;
        this.detectCullableFaces = settings.detectCullableFaces;
        this.diffuseLighting = settings.diffuseLighting;
        this.flipV = settings.flipV;
        this.ambientToFullbright = settings.ambientToFullbright;
        this.modelLocation = settings.modelLocation;
        this.materialLibraryOverrideLocation = settings.materialLibraryOverrideLocation;
        this.positions = read(POSITIONS, parsed);
        this.texCoords = read(TEX_COORDS, parsed);
        this.normals = read(NORMALS, parsed);
        this.colors = read(COLORS, parsed);
        this.rootComponentNames = Collections.unmodifiableSet(new LinkedHashSet<>(parsed.getRootComponentNames()));
        Multimap<String, ?> groups = read(PARTS, parsed);
        if (groups != null) {
            for (Map.Entry<String, ?> e : groups.entries()) {
                ModelGroup group = parts.computeIfAbsent(e.getKey(), ModelGroup::new);
                group.copyFrom(e.getValue());
            }
        }
    }

    ObjModel parsed() {
        return parsed;
    }

    // ---- Forge 36's public API

    @Override
    public Collection<? extends IModelGeometryPart1182> getParts() {
        return parts.values();
    }

    @Override
    public Optional<? extends IModelGeometryPart1182> getPart(String name) {
        return Optional.ofNullable(parts.get(name));
    }

    public Set<String> getRootComponentNames() {
        return rootComponentNames;
    }

    public Set<String> getConfigurableComponentNames() {
        if (allComponentNames == null) {
            Set<String> names = new LinkedHashSet<>();
            for (ModelGroup group : parts.values()) group.addNamesRecursively(names);
            allComponentNames = Collections.unmodifiableSet(names);
        }
        return allComponentNames;
    }

    // Forge 36's public parsers of an OBJ line split at spaces (the keyword first); mods with OBJ readers of their own call them. Missing values are 0
    // (w: 1), as in Forge 36 and NeoForge.

    public static Vector3f parseVector4To3(String[] line) {
        Vector4f v = parseVector4(line);
        return new Vector3f(v.x() / v.w(), v.y() / v.w(), v.z() / v.w());
    }

    public static Vec2 parseVector2(String[] line) {
        return switch (line.length) {
            case 1 -> new Vec2(0, 0);
            case 2 -> new Vec2(Float.parseFloat(line[1]), 0);
            default -> new Vec2(Float.parseFloat(line[1]), Float.parseFloat(line[2]));
        };
    }

    public static Vector3f parseVector3(String[] line) {
        return switch (line.length) {
            case 1 -> new Vector3f();
            case 2 -> new Vector3f(Float.parseFloat(line[1]), 0, 0);
            case 3 -> new Vector3f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), 0);
            default -> new Vector3f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), Float.parseFloat(line[3]));
        };
    }

    public static Vector4f parseVector4(String[] line) {
        return switch (line.length) {
            case 1 -> new Vector4f(0, 0, 0, 1);
            case 2 -> new Vector4f(Float.parseFloat(line[1]), 0, 0, 1);
            case 3 -> new Vector4f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), 0, 1);
            case 4 -> new Vector4f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), Float.parseFloat(line[3]), 1);
            default -> new Vector4f(Float.parseFloat(line[1]), Float.parseFloat(line[2]), Float.parseFloat(line[3]), Float.parseFloat(line[4]));
        };
    }

    /** Forge 36's private quad maker (mods call it by reflection): NeoForge's, on the same model. */
    private org.apache.commons.lang3.tuple.Pair<BakedQuad, Direction> makeQuad(int[][] indices, int tintIndex, Vector4f colorTint, Vector4f ambientColor,
            TextureAtlasSprite texture, Transformation transform) {
        try {
            @SuppressWarnings("unchecked")
            var quad = (org.apache.commons.lang3.tuple.Pair<BakedQuad, Direction>) MAKE_QUAD.invoke(parsed, indices, tintIndex, colorTint, ambientColor, texture,
                    transform);
            return quad;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("NeoForge's OBJ model cannot make a quad", e);
        }
    }

    // ---- parts

    /** Forge 36's {@code OBJModel.ModelObject}: a named object of the file and its meshes. */
    public class ModelObject implements IModelGeometryPart1182 {
        public final String name;
        List<ModelMesh> meshes = new ArrayList<>();

        ModelObject(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public void addQuads(IModelConfiguration1182 owner, IModelBuilder<?> modelBuilder, ModelBakery bakery,
                Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelTransform, ResourceLocation modelLocation) {
            for (ModelMesh mesh : meshes) mesh.addQuads(owner, modelBuilder, spriteGetter, modelTransform);
        }

        @Override
        public Collection<Material> getTextures(IModelConfiguration1182 owner, Function<ResourceLocation, UnbakedModel> modelGetter,
                Set<Pair<String, String>> missingTextureErrors) {
            Set<Material> textures = new LinkedHashSet<>();
            for (ModelMesh mesh : meshes) {
                if (mesh.mat != null) textures.add(ModelLoaderRegistry1182.resolveTexture(mesh.mat.diffuseColorMap, owner));
            }
            return textures;
        }

        void addNamesRecursively(Set<String> names) {
            names.add(name);
        }

        /** The meshes of NeoForge's object, as Forge 36's. */
        void copyMeshes(Object neoObject) {
            List<?> neoMeshes = read(OBJECT_MESHES, neoObject);
            if (neoMeshes == null) return;
            for (Object m : neoMeshes) {
                ModelMesh mesh = new ModelMesh(read(MESH_MAT, m), read(MESH_SMOOTHING, m));
                List<int[][]> faces = read(MESH_FACES, m);
                if (faces != null) mesh.faces.addAll(faces);
                meshes.add(mesh);
            }
        }
    }

    /** Forge 36's {@code OBJModel.ModelGroup}: a group of the file, with its own meshes and its objects. */
    public class ModelGroup extends ModelObject {
        final Map<String, ModelObject> parts = new LinkedHashMap<>();

        ModelGroup(String name) {
            super(name);
        }

        public Collection<? extends IModelGeometryPart1182> getParts() {
            return parts.values();
        }

        @Override
        public void addQuads(IModelConfiguration1182 owner, IModelBuilder<?> modelBuilder, ModelBakery bakery,
                Function<Material, TextureAtlasSprite> spriteGetter, ModelState modelTransform, ResourceLocation modelLocation) {
            super.addQuads(owner, modelBuilder, bakery, spriteGetter, modelTransform, modelLocation);
            for (ModelObject part : parts.values()) {
                if (owner.getPartVisibility(part)) part.addQuads(owner, modelBuilder, bakery, spriteGetter, modelTransform, modelLocation);
            }
        }

        @Override
        public Collection<Material> getTextures(IModelConfiguration1182 owner, Function<ResourceLocation, UnbakedModel> modelGetter,
                Set<Pair<String, String>> missingTextureErrors) {
            Set<Material> combined = new LinkedHashSet<>(super.getTextures(owner, modelGetter, missingTextureErrors));
            for (ModelObject part : parts.values()) combined.addAll(part.getTextures(owner, modelGetter, missingTextureErrors));
            return combined;
        }

        @Override
        void addNamesRecursively(Set<String> names) {
            super.addNamesRecursively(names);
            for (ModelObject part : parts.values()) part.addNamesRecursively(names);
        }

        void copyFrom(Object neoGroup) {
            copyMeshes(neoGroup);
            Multimap<String, ?> objects = read(GROUP_PARTS, neoGroup);
            if (objects == null) return;
            for (Map.Entry<String, ?> e : objects.entries()) {
                ModelObject object = parts.computeIfAbsent(e.getKey(), ModelObject::new);
                object.copyMeshes(e.getValue());
            }
        }
    }

    /** Forge 36's private {@code OBJModel.ModelMesh}: faces of one material. */
    private class ModelMesh {
        @Nullable
        public ObjMaterialLibrary.Material mat;
        @Nullable
        public String smoothingGroup;
        public final List<int[][]> faces = new ArrayList<>();

        ModelMesh(@Nullable ObjMaterialLibrary.Material currentMat, @Nullable String currentSmoothingGroup) {
            this.mat = currentMat;
            this.smoothingGroup = currentSmoothingGroup;
        }

        void addQuads(IModelConfiguration1182 owner, IModelBuilder<?> modelBuilder, Function<Material, TextureAtlasSprite> spriteGetter,
                ModelState modelTransform) {
            if (mat == null) return;
            TextureAtlasSprite texture = spriteGetter.apply(ModelLoaderRegistry1182.resolveTexture(mat.diffuseColorMap, owner));
            int tintIndex = mat.diffuseTintIndex;
            Vector4f colorTint = mat.diffuseColor;
            for (int[][] face : faces) {
                var quad = makeQuad(face, tintIndex, colorTint, mat.ambientColor, texture, modelTransform.getRotation());
                if (quad.getRight() == null) modelBuilder.addUnculledFace(quad.getLeft());
                else modelBuilder.addCulledFace(quad.getRight(), quad.getLeft());
            }
        }
    }

    /** Forge 36's {@code OBJModel.ModelSettings}: what a model file asks of the loader. */
    public static class ModelSettings {
        public final ResourceLocation modelLocation;
        public final boolean detectCullableFaces;
        public final boolean diffuseLighting;
        public final boolean flipV;
        public final boolean ambientToFullbright;
        @Nullable
        public final String materialLibraryOverrideLocation;

        public ModelSettings(ResourceLocation modelLocation, boolean detectCullableFaces, boolean diffuseLighting, boolean flipV, boolean ambientToFullbright,
                @Nullable String materialLibraryOverrideLocation) {
            this.modelLocation = modelLocation;
            this.detectCullableFaces = detectCullableFaces;
            this.diffuseLighting = diffuseLighting;
            this.flipV = flipV;
            this.ambientToFullbright = ambientToFullbright;
            this.materialLibraryOverrideLocation = materialLibraryOverrideLocation;
        }

        /** The same request as NeoForge's loader names it. */
        ObjModel.ModelSettings neo() {
            return new ObjModel.ModelSettings(modelLocation, detectCullableFaces, diffuseLighting, flipV, ambientToFullbright,
                    materialLibraryOverrideLocation);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ModelSettings that)) return false;
            return detectCullableFaces == that.detectCullableFaces && diffuseLighting == that.diffuseLighting && flipV == that.flipV
                    && ambientToFullbright == that.ambientToFullbright && modelLocation.equals(that.modelLocation)
                    && Objects.equals(materialLibraryOverrideLocation, that.materialLibraryOverrideLocation);
        }

        @Override
        public int hashCode() {
            return Objects.hash(modelLocation, detectCullableFaces, diffuseLighting, flipV, ambientToFullbright, materialLibraryOverrideLocation);
        }
    }

    // ---- NeoForge's model, read by reflection (its fields are private or package-private)

    private static final Field PARTS = field(ObjModel.class, "parts");
    private static final Field POSITIONS = field(ObjModel.class, "positions");
    private static final Field TEX_COORDS = field(ObjModel.class, "texCoords");
    private static final Field NORMALS = field(ObjModel.class, "normals");
    private static final Field COLORS = field(ObjModel.class, "colors");
    private static final Field GROUP_PARTS = field(ObjModel.ModelGroup.class, "parts");
    private static final Field OBJECT_MESHES = field(ObjModel.ModelObject.class, "meshes");
    private static final Class<?> NEO_MESH = nestedClass("ModelMesh");
    private static final Field MESH_MAT = field(NEO_MESH, "mat");
    private static final Field MESH_SMOOTHING = field(NEO_MESH, "smoothingGroup");
    private static final Field MESH_FACES = field(NEO_MESH, "faces");
    private static final Method MAKE_QUAD = makeQuadMethod();

    private static Class<?> nestedClass(String simpleName) {
        for (Class<?> c : ObjModel.class.getDeclaredClasses()) if (c.getSimpleName().equals(simpleName)) return c;
        throw new IllegalStateException("NeoForge's ObjModel has no nested class " + simpleName);
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("NeoForge's OBJ model has no field " + owner.getSimpleName() + "." + name, e);
        }
    }

    private static Method makeQuadMethod() {
        try {
            Method m = ObjModel.class.getDeclaredMethod("makeQuad", int[][].class, int.class, Vector4f.class, Vector4f.class, TextureAtlasSprite.class,
                    Transformation.class);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("NeoForge's OBJ model has no makeQuad", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T read(Field f, Object owner) {
        try {
            return (T) f.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read NeoForge's OBJ model field " + f.getName(), e);
        }
    }
}
