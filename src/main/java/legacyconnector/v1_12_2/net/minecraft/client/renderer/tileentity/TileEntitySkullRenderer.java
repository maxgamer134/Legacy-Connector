package legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import net.minecraft.client.model.SkullModelBase;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.world.level.block.SkullBlock;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2 skull renderer ({@link #instance}): mob heads and player heads drawn by the modern skull renderer and models at the legacy
 * matrix (mods draw heads on graves, pedestals and mimics with {@link #renderSkull}, or a skull tile entity with {@link #render}).
 */
public class TileEntitySkullRenderer extends TileEntitySpecialRenderer<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull> {
    public static TileEntitySkullRenderer instance = new TileEntitySkullRenderer();
    private static Map<SkullBlock.Type, SkullModelBase> models;

    @Override
    public void setRendererDispatcher(TileEntityRendererDispatcher rendererDispatcherIn) {
        super.setRendererDispatcher(rendererDispatcherIn);
        instance = this;
    }

    @Override
    public void render(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull te, double x, double y, double z, float partialTicks, int destroyStage,
            float alpha) {
        EnumFacing facing = mcc$facing(te);
        float animation = te.getAnimationProgress(partialTicks);
        renderSkull((float) x, (float) y, (float) z, facing, (float) (te.getSkullRotation() * 360) / 16.0F, te.getSkullType(), te.getPlayerProfile(),
                destroyStage, animation);
    }

    /** The wall a skull hangs on (its modern block's facing), or UP for a floor skull; a mod's skull keeps 1.12's metadata facing. */
    private static EnumFacing mcc$facing(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull te) {
        net.minecraft.world.level.block.state.BlockState state = null;
        if (te.mcc$host instanceof net.minecraft.world.level.block.entity.SkullBlockEntity skull) state = skull.getBlockState();
        else if (te.getWorld() != null && te.getPos() != null && te.getWorld().mcc$level() != null) {
            var p = te.getPos();
            state = te.getWorld().mcc$level().getBlockState(new net.minecraft.core.BlockPos(p.getX(), p.getY(), p.getZ()));
        }
        if (state != null && state.getBlock() instanceof net.minecraft.world.level.block.AbstractSkullBlock) {
            if (state.hasProperty(net.minecraft.world.level.block.WallSkullBlock.FACING)) {
                return EnumFacing.byIndex(state.getValue(net.minecraft.world.level.block.WallSkullBlock.FACING).get3DDataValue());
            }
            return EnumFacing.UP;
        }
        try {
            return EnumFacing.byIndex(te.getBlockMetadata() & 7);
        } catch (RuntimeException e) {
            return EnumFacing.UP;
        }
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.model.ModelHumanoidHead mcc$head;

    /**
     * A player head the game draws, offered to the coremod hooks around 1.12.2's model draw: when one put its own part into the model the head is drawn through it, as
     * 1.12.2 drew every head, and true is answered. The render context's pose is the one before the modern head transform; {@code rotation} counts on the floor only.
     */
    public static boolean mcc$drawHooked(GameProfile profile, net.minecraft.core.Direction wall, float rotation, float animateTicks) {
        var start = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.SKULL_START;
        if (!start.active()) return false;
        if (mcc$head == null) mcc$head = new legacyconnector.v1_12_2.net.minecraft.client.model.ModelHumanoidHead();
        var model = mcc$head;
        RenderContext.bindTexture(legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer.mcc$skin(profile));
        start.fire(model, profile);
        boolean bound = model.skeletonHead != null && model.skeletonHead.getClass() != legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer.class;
        try {
            if (bound) mcc$drawModel(model, wall, rotation, animateTicks);
        } finally {
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.tell(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.SKULL_END, model, profile);
        }
        return bound;
    }

    /** What renderSkull did with the head model, at the block's corner. */
    private static void mcc$drawModel(legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase model, net.minecraft.core.Direction wall, float rotation, float animateTicks) {
        GlStateManager.pushMatrix();
        GlStateManager.disableCull();
        if (wall == null) {
            GlStateManager.translate(0.5F, 0.0F, 0.5F);
        } else {
            switch (wall) {
                case NORTH -> GlStateManager.translate(0.5F, 0.25F, 0.74F);
                case SOUTH -> {
                    GlStateManager.translate(0.5F, 0.25F, 0.26F);
                    rotation = 180.0F;
                }
                case WEST -> {
                    GlStateManager.translate(0.74F, 0.25F, 0.5F);
                    rotation = 270.0F;
                }
                default -> {
                    GlStateManager.translate(0.26F, 0.25F, 0.5F);
                    rotation = 90.0F;
                }
            }
        }
        GlStateManager.enableRescaleNormal();
        GlStateManager.scale(-1.0F, -1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.enableBlendProfile(GlStateManager.Profile.PLAYER_SKIN);
        model.render(null, animateTicks, 0.0F, 0.0F, rotation, 0.0F, 0.0625F);
        GlStateManager.popMatrix();
    }

    /** 1.12 skull types: 0 skeleton, 1 wither skeleton, 2 zombie, 3 player, 4 creeper, 5 dragon. */
    private static SkullBlock.Type type(int skullType) {
        return switch (skullType) {
            case 1 -> SkullBlock.Types.WITHER_SKELETON;
            case 2 -> SkullBlock.Types.ZOMBIE;
            case 3 -> SkullBlock.Types.PLAYER;
            case 4 -> SkullBlock.Types.CREEPER;
            case 5 -> SkullBlock.Types.DRAGON;
            default -> SkullBlock.Types.SKELETON;
        };
    }

    /**
     * A skull at (x, y, z) (the block corner): on the floor turned by {@code rotationIn} degrees, or on the wall facing {@code facing};
     * {@code animateTicks} opens the dragon's jaw.
     */
    public void renderSkull(float x, float y, float z, EnumFacing facing, float rotationIn, int skullType, GameProfile profile, int destroyStage, float animateTicks) {
        var pose = RenderContext.pose();
        var buffers = RenderContext.buffers();
        if (pose == null || buffers == null) return;
        try {
            if (models == null) models = SkullBlockRenderer.createSkullRenderers(net.minecraft.client.Minecraft.getInstance().getEntityModels());
            SkullBlock.Type type = type(skullType);
            SkullModelBase model = models.get(type);
            if (model == null) return;
            var renderType = SkullBlockRenderer.getRenderType(type, profile == null ? null : new net.minecraft.world.item.component.ResolvableProfile(profile));
            net.minecraft.core.Direction direction = facing == null || facing == EnumFacing.UP || facing == EnumFacing.DOWN ? null : facing.mcc$modern();
            pose.pushPose();
            try {
                pose.translate(x, y, z);
                SkullBlockRenderer.renderSkull(direction, rotationIn, animateTicks, pose, buffers, RenderContext.vertexLight(), model, renderType);
            } finally {
                pose.popPose();
            }
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing a skull", e);
        }
    }
}
