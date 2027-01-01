package legacyconnector.v1_12_2.net.minecraftforge.client.model.animation;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverride;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.BakedModelWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.IModel;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelStateComposition;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.CapabilityAnimation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IAnimationStateMachine;

/**
 * Forge 1.12.2: the item overrides of a json model. A stack with an animation state machine is drawn as the model baked again in the pose the
 * machine gives at this time; its events are not delivered. Any other stack gets the model's own overrides.
 */
public final class AnimationItemOverrideList extends ItemOverrideList {
    private final IModel model;
    private final IModelState state;
    private final VertexFormat format;
    private final Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter;
    /** The overrides of the model this list stands over, asked in place of its own for a stack without a machine; null: its own. */
    private final ItemOverrideList still;

    public AnimationItemOverrideList(IModel model, IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter,
            ItemOverrideList overrides) {
        this(model, state, format, bakedTextureGetter, overrides.getOverrides().reverse());
    }

    public AnimationItemOverrideList(IModel model, IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter,
            List<ItemOverride> overrides) {
        this(model, state, format, bakedTextureGetter, overrides, null);
    }

    private AnimationItemOverrideList(IModel model, IModelState state, VertexFormat format, Function<ResourceLocation, TextureAtlasSprite> bakedTextureGetter,
            List<ItemOverride> overrides, ItemOverrideList still) {
        super(overrides);
        this.model = model;
        this.state = state;
        this.format = format;
        this.bakedTextureGetter = bakedTextureGetter;
        this.still = still;
    }

    /**
     * The list over a model baked elsewhere: a stack without a machine gets what {@code still} answers, a moved one keeps the display transforms
     * of the model asked.
     */
    public static AnimationItemOverrideList mcc$over(IModel model, IModelState state, VertexFormat format,
            Function<ResourceLocation, TextureAtlasSprite> getter, ItemOverrideList still) {
        return new AnimationItemOverrideList(model, state, format, getter, still.getOverrides().reverse(), still);
    }

    @Override
    public IBakedModel handleItemState(IBakedModel originalModel, ItemStack stack, World world, EntityLivingBase entity) {
        IBakedModel moved = mcc$moved(stack, world, entity);
        if (moved == null) {
            return still != null ? still.handleItemState(originalModel, stack, world, entity) : super.handleItemState(originalModel, stack, world, entity);
        }
        return still == null ? moved : new Moved(originalModel, moved);
    }

    /** The model in the pose of the stack's machine, or null for a stack without one. */
    public IBakedModel mcc$moved(ItemStack stack, World world, EntityLivingBase entity) {
        // without joints nothing of a json model moves: its stacks are not even asked
        if (stack == null || model instanceof ModelLoader.VanillaModelWrapper json && !json.mcc$jointed()) return null;
        IAnimationStateMachine asm = stack.getCapability(CapabilityAnimation.ANIMATION_CAPABILITY, null);
        if (asm == null) return null;
        World in = mcc$first(world, () -> entity == null ? null : Entity.mcc$get$world(entity), AnimationItemOverrideList::clientWorld);
        IModelState by = asm.apply(Animation.getWorldTime(in, Animation.getPartialTickTime())).getLeft();
        return model.bake(new ModelStateComposition(by, state), format, bakedTextureGetter);
    }

    /** Forge's order of the world whose time is used: the one given, else the entity's, else the client's. */
    static <T> T mcc$first(T given, Supplier<T> entitys, Supplier<T> clients) {
        if (given != null) return given;
        T found = entitys.get();
        return found != null ? found : clients.get();
    }

    private static World clientWorld() {
        try {
            Minecraft mc = Minecraft.getMinecraft();
            return mc == null ? null : Minecraft.mcc$get$world(mc);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The moved quads with everything else, the display transforms too, of the model asked. */
    private static final class Moved extends BakedModelWrapper<IBakedModel> {
        private final IBakedModel moved;

        Moved(IBakedModel asked, IBakedModel moved) {
            super(asked);
            this.moved = moved;
        }

        @Override
        public List<BakedQuad> getQuads(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, EnumFacing side, long rand) {
            return moved.getQuads(state, side, rand);
        }

        @Override
        public ItemOverrideList getOverrides() {
            return ItemOverrideList.NONE;
        }
    }
}
