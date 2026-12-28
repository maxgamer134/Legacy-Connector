package org.kylebeep.legacyconnector.compat.hwyla;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the Waila plugins of 1.13.2 to 1.16.5 mods registered, and how it answers for a block or an entity. Knows nothing of Jade, which shows it
 * ({@code compat.jade.HwylaJade}, {@code HwylaJadeData}). A provider is registered for a class: a block's, its block entity's or an interface of either.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class HwylaRegistrar implements IRegistrar {
    public static final HwylaRegistrar INSTANCE = new HwylaRegistrar();
    /** The line of the head that holds the block's or entity's name. */
    public static final Identifier NAME = Identifier.fromNamespaceAndPath("waila", "object_name");
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Waila");

    private record Registration<P>(Class<?> target, P provider) {}

    private final Map<Identifier, Boolean> config = new ConcurrentHashMap<>();
    private final Map<TooltipPosition, List<Registration<IComponentProvider>>> blocks = lists();
    private final Map<TooltipPosition, List<Registration<IEntityComponentProvider>>> entities = lists();
    private final List<Registration<IComponentProvider>> blockStacks = new CopyOnWriteArrayList<>();
    private final List<Registration<IEntityComponentProvider>> entityStacks = new CopyOnWriteArrayList<>();
    private final List<Registration<IEntityComponentProvider>> entityOverrides = new CopyOnWriteArrayList<>();
    private final List<Registration<IServerDataProvider<BlockEntity>>> blockData = new CopyOnWriteArrayList<>();
    private final List<Registration<IServerDataProvider<Entity>>> entityData = new CopyOnWriteArrayList<>();
    private final Map<Identifier, ITooltipRenderer> renderers = new ConcurrentHashMap<>();
    private final Set<String> failed = ConcurrentHashMap.newKeySet();

    HwylaRegistrar() {}

    private static <P> Map<TooltipPosition, List<Registration<P>>> lists() {
        Map<TooltipPosition, List<Registration<P>>> out = new EnumMap<>(TooltipPosition.class);
        for (TooltipPosition p : TooltipPosition.values()) out.put(p, new CopyOnWriteArrayList<>());
        return out;
    }

    // ------------------------------------------------------------------ what plugins call

    @Override
    public void addConfig(Identifier key, boolean defaultValue) {
        config.putIfAbsent(key, defaultValue);
    }

    @Override
    public void addSyncedConfig(Identifier key, boolean defaultValue) {
        addConfig(key, defaultValue);
    }

    @Override
    public void registerStackProvider(IComponentProvider provider, Class block) {
        blockStacks.add(new Registration<>(block, provider));
    }

    @Override
    public void registerComponentProvider(IComponentProvider provider, TooltipPosition position, Class block) {
        blocks.get(position).add(new Registration<>(block, provider));
    }

    @Override
    public void registerBlockDataProvider(IServerDataProvider<BlockEntity> provider, Class block) {
        blockData.add(new Registration<>(block, provider));
    }

    @Override
    public void registerOverrideEntityProvider(IEntityComponentProvider provider, Class entity) {
        entityOverrides.add(new Registration<>(entity, provider));
    }

    @Override
    public void registerEntityStackProvider(IEntityComponentProvider provider, Class entity) {
        entityStacks.add(new Registration<>(entity, provider));
    }

    @Override
    public void registerComponentProvider(IEntityComponentProvider provider, TooltipPosition position, Class entity) {
        entities.get(position).add(new Registration<>(entity, provider));
    }

    @Override
    public void registerEntityDataProvider(IServerDataProvider<Entity> provider, Class entity) {
        entityData.add(new Registration<>(entity, provider));
    }

    /** Waila's in-world block decorations have no place in Jade; no mod seen registers one. */
    @Override
    public void registerDecorator(IBlockDecorator decorator, Class block) {}

    @Override
    public void registerTooltipRenderer(Identifier id, ITooltipRenderer renderer) {
        renderers.putIfAbsent(id, renderer);
    }

    // ------------------------------------------------------------------ what the host asks

    public ITooltipRenderer renderer(Identifier id) {
        return renderers.get(id);
    }

    public Map<Identifier, Boolean> config() {
        return config;
    }

    /** Whether any mod has a Waila plugin: without one nothing of this costs a tooltip anything. */
    public boolean used() {
        return used;
    }

    /** Whether any plugin has something for this block or its block entity: its data is asked from the server then. */
    public boolean concerns(Object block, Object blockEntity) {
        for (var list : blocks.values()) if (any(list, block, blockEntity)) return true;
        return any(blockStacks, block, blockEntity) || any(blockData, block, blockEntity);
    }

    public boolean concerns(Entity entity) {
        for (var list : entities.values()) if (any(list, entity, null)) return true;
        return any(entityStacks, entity, null) || any(entityOverrides, entity, null) || any(entityData, entity, null);
    }

    private static <P> boolean any(List<Registration<P>> list, Object a, Object b) {
        for (var r : list) if (r.target.isInstance(a) || r.target.isInstance(b)) return true;
        return false;
    }

    /** The providers for a block and its block entity: those of the block first, as Waila asked them. */
    private static <P> List<P> providers(List<Registration<P>> list, Object block, Object blockEntity) {
        if (list.isEmpty()) return List.of();
        List<P> out = new ArrayList<>();
        for (var r : list) if (r.target.isInstance(block)) out.add(r.provider);
        for (var r : list) if (!r.target.isInstance(block) && r.target.isInstance(blockEntity)) out.add(r.provider);
        return out;
    }

    /** The lines of a block's tooltip. The head starts with the name, tagged {@link #NAME}; the other parts start empty. */
    public ITaggableList<Identifier, Component> blockLines(TooltipPosition position, Component name, IDataAccessor accessor, IPluginConfig config) {
        ITaggableList<Identifier, Component> out = start(position, name);
        for (var p : providers(blocks.get(position), accessor.getBlock(), accessor.getTileEntity())) {
            run(p, () -> {
                switch (position) {
                    case HEAD -> p.appendHead(out, accessor, config);
                    case BODY -> p.appendBody(out, accessor, config);
                    case TAIL -> p.appendTail(out, accessor, config);
                }
            });
        }
        return out;
    }

    public ITaggableList<Identifier, Component> entityLines(TooltipPosition position, Component name, IEntityAccessor accessor, IPluginConfig config) {
        ITaggableList<Identifier, Component> out = start(position, name);
        for (var p : providers(entities.get(position), accessor.getEntity(), null)) {
            run(p, () -> {
                switch (position) {
                    case HEAD -> p.appendHead(out, accessor, config);
                    case BODY -> p.appendBody(out, accessor, config);
                    case TAIL -> p.appendTail(out, accessor, config);
                }
            });
        }
        return out;
    }

    private static ITaggableList<Identifier, Component> start(TooltipPosition position, Component name) {
        ITaggableList<Identifier, Component> out = new TaggableList<>();
        if (position == TooltipPosition.HEAD && name != null) out.setTag(NAME, name);
        return out;
    }

    /** The item a plugin shows for the block, or an empty stack: the first that names one, as in Waila. */
    public ItemStack blockStack(IDataAccessor accessor, IPluginConfig config) {
        ItemStack[] out = {ItemStack.EMPTY};
        for (var p : providers(blockStacks, accessor.getBlock(), accessor.getTileEntity())) {
            run(p, () -> out[0] = orEmpty(p.getStack(accessor, config)));
            if (!out[0].isEmpty()) break;
        }
        return out[0];
    }

    public ItemStack entityStack(IEntityAccessor accessor, IPluginConfig config) {
        ItemStack[] out = {ItemStack.EMPTY};
        for (var p : providers(entityStacks, accessor.getEntity(), null)) {
            run(p, () -> out[0] = orEmpty(p.getDisplayItem(accessor, config)));
            if (!out[0].isEmpty()) break;
        }
        return out[0];
    }

    private static ItemStack orEmpty(ItemStack stack) {
        return stack == null ? ItemStack.EMPTY : stack;
    }

    /** The entity a plugin shows in place of the one looked at, or that one. */
    public Entity shownFor(IEntityAccessor accessor, IPluginConfig config) {
        Entity seen = accessor.getEntity();
        Entity[] out = {null};
        for (var p : providers(entityOverrides, seen, null)) {
            run(p, () -> out[0] = p.getOverride(accessor, config));
            if (out[0] != null) return out[0];
        }
        return seen;
    }

    /** Runs the server data providers of a block entity; without one the block entity's whole data is sent, as Waila did. */
    public CompoundTag blockData(ServerPlayer player, Level level, Object block, BlockEntity be) {
        CompoundTag tag = new CompoundTag();
        var providers = providers(blockData, block, be);
        if (providers.isEmpty()) {
            CompoundTag own = be.saveWithoutMetadata(level.registryAccess());
            if (own != null) tag = own;
        }
        CompoundTag data = tag;
        for (var p : providers) run(p, () -> p.appendServerData(data, player, level, be));
        tag.putInt("x", be.getBlockPos().getX());
        tag.putInt("y", be.getBlockPos().getY());
        tag.putInt("z", be.getBlockPos().getZ());
        tag.putString("id", String.valueOf(BlockEntityType.getKey(be.getType())));
        return tag;
    }

    public CompoundTag entityData(ServerPlayer player, Level level, Entity entity) {
        CompoundTag tag = new CompoundTag();
        var providers = providers(entityData, entity, null);
        if (providers.isEmpty()) entity.saveWithoutId(tag);
        for (var p : providers) run(p, () -> p.appendServerData(tag, player, level, entity));
        tag.putInt("WailaEntityID", entity.getId());
        return tag;
    }

    /** A provider that throws loses its lines, not the tooltip; it is logged once. */
    private void run(Object provider, Runnable call) {
        try {
            call.run();
        } catch (RuntimeException | LinkageError e) {
            if (failed.add(provider.getClass().getName())) LOG.warn("Waila provider {} failed", provider.getClass().getName(), e);
        }
    }

    // ------------------------------------------------------------------ the plugins

    private static boolean ran;
    private volatile boolean used;

    /** Runs every mod's {@link WailaPlugin} once. Called when Jade collects its plugins: after all mods are loaded, as Waila did it, on both sides. */
    public static synchronized void runPlugins() {
        if (ran) return;
        ran = true;
        String desc = org.objectweb.asm.Type.getDescriptor(WailaPlugin.class);
        int n = 0;
        for (var file : ModList.get().getModFiles()) {
            var scan = file.getFile().getScanResult();
            if (scan == null) continue;
            for (var a : scan.getAnnotations()) {
                if (!a.annotationType().getDescriptor().equals(desc)) continue;
                String name = a.clazz().getClassName();
                try {
                    if (a.annotationData().get("value") instanceof String id && !id.isEmpty() && !ModList.get().isLoaded(id)) continue;
                    var constructor = Class.forName(name, true, Thread.currentThread().getContextClassLoader()).getDeclaredConstructor();
                    constructor.setAccessible(true);
                    ((IWailaPlugin) constructor.newInstance()).register(INSTANCE);
                    n++;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.warn("Waila plugin {} failed", name, e);
                }
            }
        }
        INSTANCE.used = n > 0;
        if (n > 0) LOG.info("Ran {} Waila plugin(s) of 1.13.2 to 1.16.5 mods: {} block and {} entity tooltip providers, {} data providers", n,
                INSTANCE.blocks.values().stream().mapToInt(List::size).sum(), INSTANCE.entities.values().stream().mapToInt(List::size).sum(),
                INSTANCE.blockData.size() + INSTANCE.entityData.size());
    }
}
