package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.kylebeep.legacyconnector.v1_16_5.client.KeptRenderers1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 36's {@code net.minecraftforge.fml.client.registry.ClientRegistry} (the loader renames it to this class, {@code forward/1.16.5/forge-classes.tsv}).
 * Key bindings and entity shaders go to the later Forge's {@code ClientRegistry} of the layer; a block entity renderer bound with its dispatcher factory
 * becomes a 1.17+ provider in vanilla's {@code BlockEntityRenderers}, the dispatcher taken from the provider context (the factory is called once, as in
 * Forge 36, and its renderer kept across resource reloads); bound after the dispatcher built its
 * renderers, it also goes into the live dispatcher ({@link LateRenderers1165}).
 */
public final class ClientRegistry1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();
    private static final BlockEntityRenderer<BlockEntity> NOOP_BER = (BlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) -> {};

    private ClientRegistry1165() {}

    public static void registerKeyBinding(KeyMapping key) {
        legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry.registerKeyBinding(key);
    }

    public static void registerEntityShader(Class<?> entityClass, Identifier shader) {
        legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry.registerEntityShader(entityClass, shader);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends BlockEntity> void bindTileEntityRenderer(BlockEntityType<T> type,
            Function<? super BlockEntityRenderDispatcher, ? extends BlockEntityRenderer<? super T>> factory) {
        KeptRenderers1165.Slot<BlockEntityRenderer> kept = new KeptRenderers1165.Slot<>();
        BlockEntityRendererProvider<BlockEntity> provider = context -> {
            try {
                BlockEntityRenderer renderer = kept.get(() -> (BlockEntityRenderer) factory.apply(context.getBlockEntityRenderDispatcher()));
                if (renderer != null) return renderer;
            } catch (Throwable t) {
                String key = type + ":" + t.getClass().getName();
                if (LOGGED.add(key)) {
                    LOG.error("Legacy 1.16.5 block entity renderer factory for {} failed; using empty fallback so resource reload can finish", type, t);
                }
            }
            return NOOP_BER;
        };
        legacyconnector.v1_20_1.ForgeApiTailClient1201.registerBlockEntityProvider(type, provider);
        LateRenderers1165.blockEntity(type, provider);
    }

    /** Block entity class of each type, made once from the type's factory (null: the factory failed); see {@link #bindTileEntitySpecialRenderer}. */
    private static final java.util.Map<BlockEntityType<?>, Class<?>> TYPE_CLASSES = new ConcurrentHashMap<>();

    /**
     * Forge 28's (1.14.4) {@code bindTileEntitySpecialRenderer(blockEntityClass, renderer)}: 1.14 looked renderers up by the block entity's class (and its
     * super classes). The renderer is bound to every registered type whose block entity is of that class or a subclass of it, unless a nearer class has a
     * renderer of its own; the type's class is learnt by making one block entity with the type's factory (as the game does for an item's renderer).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void bindTileEntitySpecialRenderer(Class<?> blockEntityClass, BlockEntityRenderer renderer) {
        if (blockEntityClass == null || renderer == null) return;
        synchronized (BOUND_BY_CLASS) {
            BOUND_BY_CLASS.put(blockEntityClass, renderer);
        }
        BlockEntityRenderDispatcher game = net.minecraft.client.Minecraft.getInstance().getBlockEntityRenderDispatcher();
        if (renderer instanceof BlockEntityRenderer1165<?> old) old.init(game);
        else if (renderer instanceof BlockEntityRenderer1165.OldInit old) old.init(game);
        for (BlockEntityType<?> type : net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            Class<?> made = TYPE_CLASSES.computeIfAbsent(type, ClientRegistry1165::classOf);
            if (made == Void.class || !blockEntityClass.isAssignableFrom(made)) continue;
            if (nearestBound(made) != blockEntityClass) continue;
            bindTileEntityRenderer((BlockEntityType) type, dispatcher -> renderer);
        }
    }

    private static final java.util.Map<Class<?>, BlockEntityRenderer<?>> BOUND_BY_CLASS = new java.util.HashMap<>();

    /** The nearest class of {@code c}'s chain that has a renderer bound by class, or null. */
    private static Class<?> nearestBound(Class<?> c) {
        synchronized (BOUND_BY_CLASS) {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) if (BOUND_BY_CLASS.containsKey(k)) return k;
        }
        return null;
    }

    private static Class<?> classOf(BlockEntityType<?> type) {
        try {
            BlockEntity be = BlockEntity1165.create(type);
            return be != null ? be.getClass() : Void.class;
        } catch (Throwable t) {
            return Void.class;
        }
    }

    /** 1.14's {@code dispatcher.getRenderer(blockEntityClass)}: by class, the superclasses' for a class without one. */
    public static BlockEntityRenderer<?> rendererOf(BlockEntityRenderDispatcher dispatcher, Class<?> blockEntityClass) {
        for (Class<?> c = blockEntityClass; c != null && c != BlockEntity.class && c != Object.class; c = c.getSuperclass()) {
            BlockEntityRenderer<?> bound;
            synchronized (BOUND_BY_CLASS) {
                bound = BOUND_BY_CLASS.get(c);
            }
            if (bound != null) return bound;
            for (var e : dispatcher.renderers.entrySet()) {
                if (TYPE_CLASSES.computeIfAbsent(e.getKey(), ClientRegistry1165::classOf) == c) return e.getValue();
            }
        }
        return null;
    }
}
