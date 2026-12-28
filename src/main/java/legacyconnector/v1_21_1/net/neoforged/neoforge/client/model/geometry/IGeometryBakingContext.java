package legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry;

import com.mojang.math.Transformation;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeGroup;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** What a custom model geometry of NeoForge for Minecraft 1.21.1 knows about its model file. */
public interface IGeometryBakingContext {
    String getModelName();

    boolean hasMaterial(String name);

    SpriteId getMaterial(String name);

    boolean isGui3d();

    boolean useBlockLight();

    boolean useAmbientOcclusion();

    ItemTransforms getTransforms();

    Transformation getRootTransform();

    @Nullable
    Identifier getRenderTypeHint();

    boolean isComponentVisible(String component, boolean fallback);

    default RenderTypeGroup getRenderType(Identifier name) {
        return RenderTypeHelper.byName(name);
    }
}
