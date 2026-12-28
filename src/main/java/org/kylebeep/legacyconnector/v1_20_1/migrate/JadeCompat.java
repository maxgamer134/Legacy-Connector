package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/**
 * Jade 11 (1.20.1) calls against Jade 15 (1.21.1).
 *
 * <p>Jade 11 let a plugin register several providers with the same uid for one class and ran all of them; Jade 15 refuses that
 * when loading completes ("Duplicate UID"), which stops the game. Legacy registrations therefore go through {@link #register}: per
 * registration, lookup kind, class and uid the first provider registers a merged provider that calls every provider registered
 * under that key in registration order, as Jade 11 did.
 */
public final class JadeCompat {
    private JadeCompat() {
    }

    /** Jade 11's storage providers were asked for blocks only: the condition of a hook moved to Jade 15's method, which entities share. */
    public static boolean isBlockAccessor(Accessor<?> accessor) {
        return accessor instanceof BlockAccessor;
    }

    public static BlockAccessor blockAccessor(Accessor<?> accessor) {
        return (BlockAccessor) accessor;
    }

    /** {@code ITooltip.getElementHelper()} became the static {@code IElementHelper.get()}. */
    public static IElementHelper elementHelper(ITooltip tooltip) {
        return IElementHelper.get();
    }

    /** {@code ITooltip.remove(Identifier)} returned nothing; the new one reports whether a line was removed. */
    public static void remove(ITooltip tooltip, Identifier tag) {
        tooltip.remove(tag);
    }

    /**
     * {@code IWailaClientRegistration.addConfig(key, default)} of a 1.20.1 plugin. Jade 11 added the option at once, so a component provider of the
     * same uid registered afterwards found it and added none of its own. Jade 15 collects both in a session and adds the providers' options first:
     * a plugin that names an option like its provider (most do, to set the default) failed with a duplicate key and lost every tooltip it
     * registers. Added at once here, as Jade 15 itself does outside a session; a key that is already there is left as it is.
     */
    public static void addConfig(snownee.jade.api.IWailaClientRegistration reg, Identifier key, boolean defaultValue) {
        try {
            snownee.jade.impl.config.PluginConfig config = snownee.jade.impl.config.PluginConfig.INSTANCE;
            if (config != null) {
                if (!config.containsKey(key)) config.addConfig(new snownee.jade.impl.config.entry.BooleanConfigEntry(key, defaultValue));
                return;
            }
        } catch (LinkageError differentJade) {
            // another Jade build: its own registration
        }
        reg.addConfig(key, defaultValue);
    }

    public static void registerBlockDataProvider(IWailaCommonRegistration reg, IServerDataProvider<BlockAccessor> provider, Class<?> target) {
        register(reg, "blockData", target, provider, (uid, first) -> new MergedData<BlockAccessor>(uid, first), m -> reg.registerBlockDataProvider(m, target));
    }

    @SuppressWarnings("unchecked")
    public static void registerEntityDataProvider(IWailaCommonRegistration reg, IServerDataProvider<EntityAccessor> provider, Class<?> target) {
        Class<? extends Entity> entity = (Class<? extends Entity>) target;
        register(reg, "entityData", target, provider, (uid, first) -> new MergedData<EntityAccessor>(uid, first), m -> reg.registerEntityDataProvider(m, entity));
    }

    @SuppressWarnings("unchecked")
    public static void registerBlockComponent(IWailaClientRegistration reg, IBlockComponentProvider provider, Class<?> target) {
        Class<? extends Block> block = (Class<? extends Block>) target;
        IComponentProvider<BlockAccessor> typed = provider;
        register(reg, "blockComponent", target, typed, (uid, first) -> new MergedComponent<BlockAccessor>(uid, first), m -> reg.registerBlockComponent(m, block));
    }

    @SuppressWarnings("unchecked")
    public static void registerBlockIcon(IWailaClientRegistration reg, IBlockComponentProvider provider, Class<?> target) {
        Class<? extends Block> block = (Class<? extends Block>) target;
        IComponentProvider<BlockAccessor> typed = provider;
        register(reg, "blockIcon", target, typed, (uid, first) -> new MergedComponent<BlockAccessor>(uid, first), m -> reg.registerBlockIcon(m, block));
    }

    @SuppressWarnings("unchecked")
    public static void registerEntityComponent(IWailaClientRegistration reg, IEntityComponentProvider provider, Class<?> target) {
        Class<? extends Entity> entity = (Class<? extends Entity>) target;
        IComponentProvider<EntityAccessor> typed = provider;
        register(reg, "entityComponent", target, typed, (uid, first) -> new MergedComponent<EntityAccessor>(uid, first), m -> reg.registerEntityComponent(m, entity));
    }

    @SuppressWarnings("unchecked")
    public static void registerEntityIcon(IWailaClientRegistration reg, IEntityComponentProvider provider, Class<?> target) {
        Class<? extends Entity> entity = (Class<? extends Entity>) target;
        IComponentProvider<EntityAccessor> typed = provider;
        register(reg, "entityIcon", target, typed, (uid, first) -> new MergedComponent<EntityAccessor>(uid, first), m -> reg.registerEntityIcon(m, entity));
    }

    /** Merged providers per registration object (Jade may build a new one when it reloads plugins), keyed by kind, class and uid. */
    private static final Map<Object, Map<List<Object>, Merged<?>>> MERGED = new IdentityHashMap<>();

    interface Merged<P> {
        void add(P provider);
    }

    @SuppressWarnings("unchecked")
    static <P extends snownee.jade.api.IJadeProvider, M extends Merged<P>> void register(Object registration, String kind, Class<?> target,
            P provider, java.util.function.BiFunction<Identifier, P, M> create, Consumer<M> registerNative) {
        Identifier uid = provider.getUid();
        M created;
        synchronized (MERGED) {
            Map<List<Object>, Merged<?>> byKey = MERGED.computeIfAbsent(registration, r -> new HashMap<>());
            List<Object> key = List.of(kind, target, String.valueOf(uid));
            Merged<?> existing = byKey.get(key);
            if (existing != null) {
                ((Merged<P>) existing).add(provider);
                return;
            }
            created = create.apply(uid, provider);
            byKey.put(key, created);
        }
        registerNative.accept(created);
    }

    /** Server data providers sharing a uid: each appends to the same tag, as each did under Jade 11. */
    static final class MergedData<A extends Accessor<?>> implements IServerDataProvider<A>, Merged<IServerDataProvider<A>> {
        private final Identifier uid;
        final List<IServerDataProvider<A>> parts = new CopyOnWriteArrayList<>();

        MergedData(Identifier uid, IServerDataProvider<A> first) {
            this.uid = uid;
            parts.add(first);
        }

        @Override
        public void add(IServerDataProvider<A> provider) {
            parts.add(provider);
        }

        @Override
        public Identifier getUid() {
            return uid;
        }

        @Override
        public int getDefaultPriority() {
            return parts.get(0).getDefaultPriority();
        }

        @Override
        public void appendServerData(CompoundTag data, A accessor) {
            for (IServerDataProvider<A> p : parts) {
                if (p.shouldRequestData(accessor)) p.appendServerData(data, accessor);
            }
        }

        @Override
        public boolean shouldRequestData(A accessor) {
            for (IServerDataProvider<A> p : parts) {
                if (p.shouldRequestData(accessor)) return true;
            }
            return false;
        }
    }

    /** Tooltip or icon providers sharing a uid: tooltips append in registration order; icons chain through each provider. */
    static final class MergedComponent<A extends Accessor<?>> implements IComponentProvider<A>, Merged<IComponentProvider<A>> {
        private final Identifier uid;
        final List<IComponentProvider<A>> parts = new CopyOnWriteArrayList<>();

        MergedComponent(Identifier uid, IComponentProvider<A> first) {
            this.uid = uid;
            parts.add(first);
        }

        @Override
        public void add(IComponentProvider<A> provider) {
            parts.add(provider);
        }

        @Override
        public Identifier getUid() {
            return uid;
        }

        @Override
        public int getDefaultPriority() {
            return parts.get(0).getDefaultPriority();
        }

        @Override
        public boolean isRequired() {
            for (IComponentProvider<A> p : parts) {
                if (p.isRequired()) return true;
            }
            return false;
        }

        @Override
        public boolean enabledByDefault() {
            return parts.get(0).enabledByDefault();
        }

        @Override
        public void appendTooltip(ITooltip tooltip, A accessor, IPluginConfig config) {
            for (IComponentProvider<A> p : parts) p.appendTooltip(tooltip, accessor, config);
        }

        @Override
        public IElement getIcon(A accessor, IPluginConfig config, IElement current) {
            IElement icon = current;
            for (IComponentProvider<A> p : parts) icon = p.getIcon(accessor, config, icon);
            return icon;
        }
    }

    /** For tests: the providers merged under one key, or an empty list. */
    static List<?> mergedParts(Object registration, String kind, Class<?> target, Identifier uid) {
        synchronized (MERGED) {
            Merged<?> m = MERGED.getOrDefault(registration, Map.of()).get(List.of(kind, target, String.valueOf(uid)));
            if (m instanceof MergedData<?> d) return new ArrayList<>(d.parts);
            if (m instanceof MergedComponent<?> c) return new ArrayList<>(c.parts);
            return List.of();
        }
    }

    /**
     * Jade 11 (1.20.1) handed {@code JadeTooltipCollectedCallback.onTooltipCollected} the collected tooltip; Jade 15 (1.21.1) hands the box element that
     * holds it. A 1.20.1 callback (a lambda: lib-lambdas.tsv; an implementing class: lib-bridges.tsv) gets the box's tooltip, the one Jade 11 passed.
     * Without it Jade's client tick threw AbstractMethodError on the first looked-at block and the game crashed.
     */
    public static ITooltip boxTooltip(snownee.jade.api.ui.IBoxElement box) {
        return box == null ? null : box.getTooltip();
    }

    /**
     * Jade 11's {@code JadeBeforeRenderCallback.beforeRender(tooltip, rect, graphics, accessor, colorSetting)} is Jade 15's
     * {@code beforeRender(box, tooltipRect, graphics, accessor)} (lib-lambdas.tsv, lib-bridges.tsv): the tooltip is the box's, the rectangle the
     * tooltip rectangle's own, and the colour setting a fresh {@link JadeColorSetting1201} with the current theme (see there for what is lost).
     */
    public static net.minecraft.client.renderer.Rect2i tooltipRect(snownee.jade.api.ui.TooltipRect rect) {
        return rect == null ? null : rect.rect;
    }

    @SuppressWarnings("unchecked")
    public static JadeColorSetting1201 colorSetting(snownee.jade.api.ui.IBoxElement box) {
        JadeColorSetting1201 setting = new JadeColorSetting1201();
        try {
            setting.theme.setValue(snownee.jade.api.config.IWailaConfig.get().getOverlay().getTheme());
        } catch (RuntimeException | LinkageError e) {
            // no config yet: the theme stays empty
        }
        return setting;
    }

    /**
     * Jade 11's {@code new SimpleToolHandler(name, blockTag, tools...)}, as a Jade 15 handler that answers as Jade 11's did: only a block in the tag
     * (or one Jade adds to the handler) gets a tool, the first of the tools that is correct for its drops. The uid is the name in the registering mod's
     * namespace (a name with a namespace keeps it).
     */
    public static snownee.jade.addon.harvest.SimpleToolHandler newSimpleToolHandler(String name,
            net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> blocks, net.minecraft.world.item.Item... tools) {
        net.minecraft.resources.Identifier uid = name.indexOf(':') >= 0 ? net.minecraft.resources.Identifier.parse(name)
                : net.minecraft.resources.Identifier.fromNamespaceAndPath(legacyconnector.v1_20_1.ForgeApiTail1201.activeNamespace(net.neoforged.fml.ModLoadingContext.get()), name);
        if (tools.length == 0) {
            // a tool kind none of whose items exist in this game: Jade 15 refuses an empty handler, and the throw in a plugin's static initializer
            // took the whole plugin down; a handler that names no tool keeps the plugin's other providers
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Jade").warn("Jade tool handler {} has no tools in this game; it names no tool", uid);
            return new NoTools(uid);
        }
        java.util.List<net.minecraft.world.item.ItemStack> stacks = new java.util.ArrayList<>(tools.length);
        for (net.minecraft.world.item.Item tool : tools) stacks.add(tool.getDefaultInstance());
        return new TagGated(uid, blocks, stacks);
    }

    /** Jade 11's tool handler: the block tag decides whether the handler applies, the tools' own rules which tool it shows. */
    static final class TagGated extends snownee.jade.addon.harvest.SimpleToolHandler {
        private final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag;

        TagGated(net.minecraft.resources.Identifier uid, net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag,
                java.util.List<net.minecraft.world.item.ItemStack> tools) {
            super(uid, tools, false);
            this.tag = tag;
        }

        boolean matchesBlock(net.minecraft.world.level.block.state.BlockState state) {
            return (tag != null && state.is(tag)) || extraBlocks.contains(state.getBlock());
        }

        @Override
        public net.minecraft.world.item.ItemStack test(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
                net.minecraft.core.BlockPos pos) {
            return test(state);
        }

        @Override
        protected net.minecraft.world.item.ItemStack test(net.minecraft.world.level.block.state.BlockState state) {
            if (!matchesBlock(state)) return net.minecraft.world.item.ItemStack.EMPTY;
            for (net.minecraft.world.item.ItemStack tool : tools) if (tool.isCorrectToolForDrops(state)) return tool;
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    /** A Jade tool handler with no tools: matches no block, shows no tool. */
    static final class NoTools extends snownee.jade.addon.harvest.SimpleToolHandler {
        NoTools(net.minecraft.resources.Identifier uid) {
            super(uid, java.util.List.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)), true);
        }

        @Override
        public net.minecraft.world.item.ItemStack test(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
                net.minecraft.core.BlockPos pos) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        protected net.minecraft.world.item.ItemStack test(net.minecraft.world.level.block.state.BlockState state) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        public java.util.List<net.minecraft.world.item.ItemStack> getTools() {
            return java.util.List.of();
        }
    }

    // ---- Jade 11 progress bars and box styles (lib-classes.tsv: IProgressStyle -> ProgressStyle, BoxStyle/IBoxStyle -> JadeBoxStyle1201)

    /** {@code IElementHelper.progress(progress, text, style, boxStyle, align)} with a Jade 11 box style. */
    public static IElement progress(IElementHelper helper, float progress, net.minecraft.network.chat.Component text, snownee.jade.api.ui.ProgressStyle style,
            JadeBoxStyle1201 box, boolean align) {
        return helper.progress(progress, text, style, JadeBoxStyle1201.toJade(box), align);
    }

    /** {@code IElementHelper.box(tooltip, boxStyle)} with a Jade 11 box style. */
    public static snownee.jade.api.ui.IBoxElement box(IElementHelper helper, ITooltip tooltip, JadeBoxStyle1201 box) {
        return helper.box(tooltip, JadeBoxStyle1201.toJade(box));
    }

    /** Jade 11's {@code IProgressStyle.vertical(true)} filled from the bottom up; Jade 15 names the direction. */
    public static snownee.jade.api.ui.ProgressStyle vertical(snownee.jade.api.ui.ProgressStyle style, boolean vertical) {
        return style.direction(vertical ? snownee.jade.api.ui.ScreenDirection.UP : snownee.jade.api.ui.ScreenDirection.RIGHT);
    }

    /** {@code new ProgressArrowElement(progress)}: Jade 11's furnace arrow is Jade 15's {@code IElementHelper.progress(progress)} (same 22x16 sprite). */
    public static IElement newProgressArrow(float progress) {
        return IElementHelper.get().progress(progress);
    }

    // ---- Jade 11 storage extensions (lib-bridges.tsv, lib-calls.tsv, lib-fields.tsv)

    /** The accessor Jade 15 asked a legacy extension provider with, while that provider answers (its fallback to Jade's defaults needs it). */
    private static final ThreadLocal<Accessor<?>> SERVER_ACCESSOR = new ThreadLocal<>();

    /**
     * Jade 15's {@code IServerExtensionProvider.getGroups(accessor)} for a plugin written against Jade 11: its own {@code getGroups(player, level, target,
     * showDetails)}, with the accessor remembered for the plugin's calls of Jade's default providers. The accessor comes as Object: the {@code self:}
     * bridge passes types of the library itself that way.
     */
    @SuppressWarnings("rawtypes")
    public static List serverGroups(Object self, Object accessorObject) {
        Accessor<?> accessor = (Accessor<?>) accessorObject;
        Accessor<?> before = SERVER_ACCESSOR.get();
        SERVER_ACCESSOR.set(accessor);
        try {
            net.minecraft.server.level.ServerPlayer player = accessor.getPlayer() instanceof net.minecraft.server.level.ServerPlayer p ? p : null;
            net.minecraft.server.level.ServerLevel level = accessor.getLevel() instanceof net.minecraft.server.level.ServerLevel l ? l : null;
            return ((JadeServerExtension1201) self).getGroups(player, level, accessor.getTarget(), accessor.showDetails());
        } finally {
            if (before == null) SERVER_ACCESSOR.remove();
            else SERVER_ACCESSOR.set(before);
        }
    }

    /** The accessor for {@code target}: the one Jade asked with, its target replaced when the plugin asks about another object. */
    private static Accessor<?> accessorFor(Object target) {
        Accessor<?> current = SERVER_ACCESSOR.get();
        if (current == null || current.getTarget() == target) return current;
        return (Accessor<?>) java.lang.reflect.Proxy.newProxyInstance(Accessor.class.getClassLoader(), new Class<?>[] {Accessor.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getTarget") && method.getParameterCount() == 0) return target;
                    try {
                        return method.invoke(current, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /** {@code ItemStorageProvider.INSTANCE} (Jade 11's default item storage provider): Jade 15's block provider holds the type; calls go to the helpers. */
    public static snownee.jade.addon.universal.ItemStorageProvider<?> itemStorageDefault() {
        return snownee.jade.addon.universal.ItemStorageProvider.getBlock();
    }

    /** {@code FluidStorageProvider.INSTANCE}, as {@link #itemStorageDefault}. */
    public static snownee.jade.addon.universal.FluidStorageProvider<?> fluidStorageDefault() {
        return snownee.jade.addon.universal.FluidStorageProvider.getBlock();
    }

    /**
     * Jade 11's {@code ItemStorageProvider.INSTANCE.getGroups(player, level, target, showDetails)}: Jade's default item groups of {@code target}
     * ({@code ItemView.groupOf} in Jade 15). Only answered while Jade asks a legacy provider (the accessor is needed); empty otherwise.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List itemGroups(Object self, net.minecraft.server.level.ServerPlayer player, net.minecraft.server.level.ServerLevel level, Object target,
            boolean showDetails) {
        Accessor<?> accessor = accessorFor(target);
        if (accessor == null) return List.of();
        List groups = snownee.jade.api.view.ItemView.groupOf(target, accessor);
        return groups == null ? List.of() : groups;
    }

    /** Jade 11's {@code FluidStorageProvider.INSTANCE.getGroups(...)}: Jade's default fluid groups of {@code target}, as {@link #itemGroups}. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List fluidGroups(Object self, net.minecraft.server.level.ServerPlayer player, net.minecraft.server.level.ServerLevel level, Object target,
            boolean showDetails) {
        Accessor<?> accessor = accessorFor(target);
        if (accessor == null) return List.of();
        List groups = snownee.jade.util.CommonProxy.wrapFluidStorage(accessor);
        return groups == null ? List.of() : groups;
    }

    /** Jade 11's {@code ItemStorageProvider.INSTANCE.getClientGroups(accessor, groups)}: Jade 15's default item extension. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List itemClientGroups(Object self, Accessor<?> accessor, List groups) {
        return snownee.jade.addon.universal.ItemStorageProvider.Extension.INSTANCE.getClientGroups(accessor, groups);
    }

    /** Jade 11's {@code FluidStorageProvider.INSTANCE.getClientGroups(accessor, groups)}: Jade 15's default fluid extension. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List fluidClientGroups(Object self, Accessor<?> accessor, List groups) {
        return snownee.jade.addon.universal.FluidStorageProvider.Extension.INSTANCE.getClientGroups(accessor, groups);
    }

    /** Jade 11's {@code JadeForgeUtils.fromFluidStack(stack, capacity)}: the fluid tag Jade's fluid view reads ({@code FluidView.writeDefault}). */
    public static CompoundTag fluidTag(net.neoforged.neoforge.fluids.FluidStack stack, long capacity) {
        return snownee.jade.api.view.FluidView.writeDefault(snownee.jade.util.JadeForgeUtils.fromFluidStack(stack), capacity);
    }

    /**
     * Jade 11's {@code JadeForgeUtils.fromItemHandler(handler, maxSize, startIndex)}: the stacks from {@code startIndex} on (at most three times
     * {@code maxSize} slots looked at), equal stacks merged, at most {@code maxSize} entries. Not carried over: Jade 11's filter of stacks hidden by
     * their tag.
     */
    public static snownee.jade.api.view.ViewGroup<net.minecraft.world.item.ItemStack> itemGroup(net.neoforged.neoforge.items.IItemHandler handler,
            int maxSize, int startIndex) {
        List<net.minecraft.world.item.ItemStack> merged = new ArrayList<>();
        int end = handler.getSlots();
        long looked = 0;
        for (int slot = Math.max(0, startIndex); slot < end && looked < maxSize * 3L; slot++, looked++) {
            net.minecraft.world.item.ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            boolean added = false;
            for (net.minecraft.world.item.ItemStack m : merged) {
                if (net.minecraft.world.item.ItemStack.isSameItemSameComponents(m, stack)) {
                    m.grow(stack.getCount());
                    added = true;
                    break;
                }
            }
            if (!added) {
                if (merged.size() >= maxSize) break;
                merged.add(stack.copy());
            }
        }
        return new snownee.jade.api.view.ViewGroup<>(merged);
    }

    /** {@code ClientViewGroup.bgColor}: Jade 15 draws group backgrounds from its theme; the colour a plugin sets is not shown. */
    public static void setGroupBgColor(snownee.jade.api.view.ClientViewGroup<?> group, int color) {
    }

    public static int groupBgColor(snownee.jade.api.view.ClientViewGroup<?> group) {
        return 0;
    }

    /**
     * Jade 11's {@code IConfigFormatting.getModName()}: the mod name line as a format string of legacy formatting codes ending in {@code %s} (default
     * "\u00a79\u00a7o%s"). Jade 15 keeps that format as a {@code Style} ({@code getItemModNameStyle}); its colour (when it is one of the named ones) and
     * flags become the codes again.
     */
    public static String modNameFormat(snownee.jade.api.config.IWailaConfig.IConfigFormatting formatting) {
        net.minecraft.network.chat.Style style = formatting.getItemModNameStyle();
        StringBuilder b = new StringBuilder();
        if (style != null) {
            net.minecraft.network.chat.TextColor color = style.getColor();
            if (color != null) {
                for (net.minecraft.ChatFormatting f : net.minecraft.ChatFormatting.values()) {
                    if (f.isColor() && f.getColor() != null && f.getColor() == color.getValue()) {
                        b.append(f);
                        break;
                    }
                }
            }
            if (style.isBold()) b.append(net.minecraft.ChatFormatting.BOLD);
            if (style.isItalic()) b.append(net.minecraft.ChatFormatting.ITALIC);
            if (style.isUnderlined()) b.append(net.minecraft.ChatFormatting.UNDERLINE);
            if (style.isStrikethrough()) b.append(net.minecraft.ChatFormatting.STRIKETHROUGH);
            if (style.isObfuscated()) b.append(net.minecraft.ChatFormatting.OBFUSCATED);
        }
        return b.append("%s").toString();
    }
}
