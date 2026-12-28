package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;

/**
 * Forge 25's and 28's {@code OBJModel}: the model {@code OBJLoader.loadModel} answers, which mods cast to this class, retexture and give custom data
 * ({@code flip-v}, {@code ambient}). From Forge 31 on the class is a geometry inside a model ({@code OBJModel1165}). NeoForge's loader reads the file.
 */
public final class ObjModel1144 extends BlockModel implements Models1144.Retexture, Models1144.Process {
    private final Identifier file;
    private final boolean flip;
    private final Map<String, Either<SpriteId, String>> textures;
    private final Boolean smooth;

    public ObjModel1144(Identifier file) {
        this(file, false, Map.of(), null);
    }

    private ObjModel1144(Identifier file, boolean flip, Map<String, Either<SpriteId, String>> textures, Boolean smooth) {
        super(null, new ArrayList<>(), new HashMap<>(textures), smooth, null, ItemTransforms.NO_TRANSFORMS, List.of());
        this.file = file;
        this.flip = flip;
        this.textures = textures;
        this.smooth = smooth;
        this.name = file.toString();
        this.parent = BlockModel.fromString(json(file, flip).toString());
        this.parent.name = this.name;
    }

    /** The model file NeoForge's loader takes. */
    static JsonObject json(Identifier file, boolean flip) {
        JsonObject model = new JsonObject();
        model.addProperty("loader", "neoforge:obj");
        String path = file.getPath();
        model.addProperty("model", file.getNamespace() + ":" + (path.startsWith("models/") ? path : "models/" + path));
        model.addProperty("automatic_culling", false);
        if (flip) model.addProperty("flip_v", true);
        return model;
    }

    /** A copy with these textures; a material is named {@code #name}, as the texture its library asks for. */
    @Override
    public UnbakedModel retexture(ImmutableMap<String, String> replaced) {
        if (replaced.isEmpty()) return this;
        Map<String, Either<SpriteId, String>> all = new HashMap<>(textures);
        all.putAll(textures(replaced));
        return new ObjModel1144(file, flip, all, smooth);
    }

    static Map<String, Either<SpriteId, String>> textures(Map<String, String> named) {
        Map<String, Either<SpriteId, String>> out = new HashMap<>();
        named.forEach((key, value) -> {
            String name = key.startsWith("#") ? key.substring(1) : key;
            if (value.startsWith("#")) out.put(name, Either.right(value.substring(1)));
            else if (!value.isEmpty()) out.put(name, Either.left(Models1144.blockMaterial(Identifier.parse(value))));
        });
        return out;
    }

    /** A copy with this custom data. */
    @Override
    public UnbakedModel process(ImmutableMap<String, String> customData) {
        String flipped = customData.get("flip-v"), ambient = customData.get("ambient");
        if (flipped == null && ambient == null) return this;
        return new ObjModel1144(file, flipped == null ? flip : Boolean.parseBoolean(flipped), textures, ambient == null ? smooth : Boolean.valueOf(ambient));
    }

    boolean flipped() {
        return flip;
    }

    @Override
    public Collection<Identifier> getDependencies() {
        return parent.getDependencies();
    }

    @Override
    public void resolveParents(Function<Identifier, UnbakedModel> resolver) {
        parent.resolveParents(resolver);
    }
}
