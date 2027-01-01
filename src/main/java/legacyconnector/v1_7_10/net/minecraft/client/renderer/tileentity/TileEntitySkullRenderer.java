package legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity;

import com.mojang.authlib.GameProfile;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelSkeletonHead;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.7.10's mob head renderer. Mods draw heads with it on their own models (player heads on robots and mannequins, trophies)
 * through {@link #field_147536_b}, and extend it for their own skulls. Types: 0 skeleton, 1 wither skeleton, 2 zombie,
 * 3 player (skin of the profile), 4 creeper.
 */
public class TileEntitySkullRenderer extends TileEntitySpecialRenderer {
    private static final ResourceLocation field_147537_c = new ResourceLocation("textures/entity/skeleton/skeleton.png");
    private static final ResourceLocation field_147532_f = new ResourceLocation("textures/entity/skeleton/wither_skeleton.png");
    private static final ResourceLocation field_147535_e = new ResourceLocation("textures/entity/zombie/zombie.png");
    private static final ResourceLocation field_147534_d = new ResourceLocation("textures/entity/creeper/creeper.png");
    private final ModelSkeletonHead field_147533_g = new ModelSkeletonHead(0, 0, 64, 32);
    private final ModelSkeletonHead field_147538_h = new ModelSkeletonHead(0, 0, 64, 64);
    /**
     * The registered instance: vanilla's until a mod binds its own skull renderer (the dispatcher hands it the dispatcher,
     * see {@link #func_147497_a}).
     */
    public static TileEntitySkullRenderer field_147536_b = new TileEntitySkullRenderer();

    public void renderTileEntityAt(TileEntitySkull skull, double x, double y, double z, float partialTicks) {
        func_152674_a((float) x, (float) y, (float) z, skull.getBlockMetadata() & 7, skull.func_145906_b() * 360 / 16.0F, skull.getSkullType(),
                mcc$owner(skull));
    }

    @Override
    public void renderTileEntityAt(TileEntity te, double x, double y, double z, float partialTicks) {
        if (te instanceof TileEntitySkull skull) renderTileEntityAt(skull, x, y, z, partialTicks);
    }

    @Override
    public void func_147497_a(TileEntityRendererDispatcher dispatcher) {
        super.func_147497_a(dispatcher);
        field_147536_b = this;
    }

    /**
     * Draws a head with its bottom centre at (x, y, z) + (0.5, 0, 0.5) on the floor ({@code face} 1, turned by {@code rotation}
     * degrees), or against the wall of side {@code face} 2-5.
     */
    public void func_152674_a(float x, float y, float z, int face, float rotation, int type, GameProfile profile) {
        ModelSkeletonHead model = field_147533_g;
        switch (type) {
            case 1 -> bindTexture(field_147532_f);
            case 2 -> {
                bindTexture(field_147535_e);
                model = field_147538_h;
            }
            case 3 -> {
                model = field_147538_h;
                RenderContext.bindTexture(mcc$skin(profile));
            }
            case 4 -> bindTexture(field_147534_d);
            default -> bindTexture(field_147537_c);
        }
        var before = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SKULL_MODEL;
        if (before.active()) before.fire(model, profile, x, y, z, face, mcc$rotation(face, rotation), type);
        mcc$drawModel(model, x, y, z, face, rotation);
        var end = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SKULL_END;
        if (end.active()) end.fire(model, profile, x, y, z, face, mcc$rotation(face, rotation), type);
    }

    /** The head's turn: a wall head faces away from its wall (face 3 south, 4 west, 5 east; face 2 keeps the given one), a floor head is turned by it. */
    private static float mcc$rotation(int face, float rotation) {
        return switch (face) {
            case 3 -> 180.0F;
            case 4 -> 270.0F;
            case 5 -> 90.0F;
            default -> rotation;
        };
    }

    /** {@link #func_152674_a}'s placement and draw of the head model (the texture is bound). */
    private void mcc$drawModel(ModelSkeletonHead model, float x, float y, float z, int face, float rotation) {
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_CULL_FACE);
        switch (face) {
            case 1 -> GL11.glTranslatef(x + 0.5F, y, z + 0.5F);
            case 2 -> GL11.glTranslatef(x + 0.5F, y + 0.25F, z + 0.74F);
            case 3 -> GL11.glTranslatef(x + 0.5F, y + 0.25F, z + 0.26F);
            case 4 -> GL11.glTranslatef(x + 0.74F, y + 0.25F, z + 0.5F);
            default -> GL11.glTranslatef(x + 0.26F, y + 0.25F, z + 0.5F);
        }
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        model.render(null, 0.0F, 0.0F, 0.0F, mcc$rotation(face, rotation), 0.0F, 0.0625F);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPopMatrix();
    }

    /**
     * A player head the modern skull renderer is about to draw ({@code SkullRenderCoremodHookMixin}), offered to the coremod hooks of
     * {@link #func_152674_a} with the legacy head model: when a hook put a part of its own in the model's head (a player-model mod binds the owner's
     * custom head there), the head is drawn here through that part, as 1.7.10 drew every head, and true is answered (the modern draw is left out).
     * The pose of the current render context is the modern one before its head transform; {@code face} 1 is the floor, 2-5 the walls.
     */
    public static boolean mcc$drawHooked(GameProfile profile, int face, float rotation) {
        var before = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SKULL_MODEL;
        var end = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.SKULL_END;
        if (!before.active()) return false;
        TileEntitySkullRenderer renderer = field_147536_b;
        ModelSkeletonHead model = renderer.field_147538_h;
        RenderContext.bindTexture(mcc$skin(profile));
        before.fire(model, profile, 0.0F, 0.0F, 0.0F, face, rotation, 3);
        boolean bound = model.skeletonHead != null && model.skeletonHead.getClass() != legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer.class;
        try {
            if (bound) renderer.mcc$drawModel(model, 0.0F, 0.0F, 0.0F, face, rotation);
        } finally {
            if (end.active()) end.fire(model, profile, 0.0F, 0.0F, 0.0F, face, rotation, 3);
        }
        return bound;
    }

    /**
     * The skin of a profile; Steve while it has none (no skin downloaded: offline, or not loaded yet), as 1.7.10's skull renderer and the legacy
     * player renderer draw it, rather than the modern default skin the profile's id picks.
     */
    private static net.minecraft.resources.ResourceLocation mcc$skin(GameProfile profile) {
        if (profile != null) {
            try {
                var skin = net.minecraft.client.Minecraft.getInstance().getSkinManager().getInsecureSkin(profile);
                if (skin.textureUrl() != null) return skin.texture();
            } catch (RuntimeException e) {
                // fall back to the default skin
            }
        }
        return net.minecraft.client.resources.DefaultPlayerSkin.getDefaultTexture();
    }

    /** The owner the tile holds, as in 1.7.10; while it has no skin yet, the player of that name the client knows. */
    private static GameProfile mcc$owner(TileEntitySkull skull) {
        GameProfile owner = skull.mcc$drawnProfile();
        if (owner == null || owner.getProperties().containsKey("textures")) return owner;
        GameProfile online = mcc$profile(owner.getName());
        return online != null ? online : owner;
    }

    /** A head with an owner name: the profile of that player as the client knows it (null when unknown). */
    public static GameProfile mcc$profile(String owner) {
        if (owner == null || owner.isEmpty()) return null;
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        if (connection != null) {
            for (var info : connection.getOnlinePlayers()) {
                if (owner.equalsIgnoreCase(info.getProfile().getName())) return info.getProfile();
            }
        }
        return null;
    }
}
