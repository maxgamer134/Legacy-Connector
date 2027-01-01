package org.kylebeep.legacyconnector.compat.top;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import legacyconnector.v1_12_2.mcjty.theoneprobe.TheOneProbe;
import legacyconnector.v1_12_2.mcjty.theoneprobe.Tools;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IElement;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfig;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfigProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeHitData;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeHitEntityData;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfoAccessor;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfoEntityAccessor;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ITheOneProbe;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ProbeMode;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.TextStyleClass;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.ProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.TheOneProbeImp;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementEntity;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementIcon;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementItem;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementItemLabel;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementText;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.EntityStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.IconStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.ProgressStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.config.Config;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms;
import org.kylebeep.legacyconnector.compat.waila.ProviderCalls;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The One Probe (1.12.2) -> Jade bridge, Jade-independent half. Collects what legacy mods register on TOP (the IMC callback
 * {@code sendFunctionMessage("theoneprobe", "getTheOneProbe", "<class>")}, a direct {@code TheOneProbe.theOneProbeImp.register...}, blocks and
 * entities implementing {@code IProbeInfoAccessor}/{@code IProbeInfoEntityAccessor}) and runs them on the server for the block or entity a player looks at,
 * the way TOP did. {@link #buildBlock}/{@link #buildEntity} fill a probe info; {@link #toNode} reduces it to a {@link TopNode} tree that the Jade half
 * ({@code compat.jade.LegacyJadeTop1122}) sends to the client and draws.
 */
public final class TopBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TheOneProbe");
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static boolean done;
    private static final java.util.concurrent.atomic.AtomicInteger FAILURES = new java.util.concurrent.atomic.AtomicInteger();

    private TopBridge1122() {}

    public static TheOneProbeImp probe() {
        return TheOneProbe.theOneProbeImp;
    }

    /** Runs the {@code getTheOneProbe} callbacks queued for the probe; called once after every legacy mod finished postInit. */
    public static synchronized void processRegistrations() {
        if (done) return;
        done = true;
        int calls = 0;
        for (FMLInterModComms.IMCMessage msg : FMLInterModComms.mcc$drain("theoneprobe")) {
            if (!"getTheOneProbe".equalsIgnoreCase(msg.key)) continue;
            try {
                Optional<Function<ITheOneProbe, Void>> function = msg.getFunctionValue(ITheOneProbe.class, Void.class);
                if (function.isEmpty()) {
                    LOG.warn("The One Probe callback of {} is not a function", msg.getSender());
                    continue;
                }
                probe().mcc$apply(function.get(), msg.getSender());
                calls++;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("The One Probe callback of {} failed: {}", msg.getSender(), e.toString());
            }
        }
        report(calls);
    }

    private static void report(int calls) {
        TheOneProbeImp p = probe();
        if (p.mcc$isEmpty() && calls == 0) return;
        Map<String, int[]> perMod = new TreeMap<>();
        for (var e : p.mcc$providers()) perMod.computeIfAbsent(e.owner(), k -> new int[2])[0]++;
        for (var e : p.mcc$entityProviders()) perMod.computeIfAbsent(e.owner(), k -> new int[2])[1]++;
        StringBuilder sb = new StringBuilder();
        perMod.forEach((mod, n) -> sb.append(' ').append(mod).append('=').append(n[0]).append('+').append(n[1]));
        LOG.info("Ran {} The One Probe callback(s): {} block and {} entity providers, {} block and {} entity display overrides, {} config providers; "
                        + "per mod (block+entity):{}", calls, p.mcc$providers().size(), p.mcc$entityProviders().size(), p.mcc$blockOverrides().size(),
                p.mcc$entityOverrides().size(), p.mcc$configProviders().size(), sb);
    }

    /** Providers per owning mod: {@code mod -> [block providers, entity providers]} (the self test prints it). */
    public static Map<String, int[]> providersPerMod() {
        Map<String, int[]> perMod = new TreeMap<>();
        TheOneProbeImp p = probe();
        for (var e : p.mcc$providers()) perMod.computeIfAbsent(e.owner(), k -> new int[2])[0]++;
        for (var e : p.mcc$entityProviders()) perMod.computeIfAbsent(e.owner(), k -> new int[2])[1]++;
        return perMod;
    }

    /** Whether anything could add lines for a block: a provider or override is registered, or the block brings its own. */
    public static boolean appliesToBlock(Block block) {
        TheOneProbeImp p = probe();
        return block instanceof IProbeInfoAccessor || !p.mcc$providers().isEmpty() || !p.mcc$blockOverrides().isEmpty() || !p.mcc$configProviders().isEmpty();
    }

    public static boolean appliesToEntity(Entity entity) {
        TheOneProbeImp p = probe();
        return entity instanceof IProbeInfoEntityAccessor || anyForEntities();
    }

    /** Whether something registered is asked for every entity, the game's own too. */
    public static boolean anyForEntities() {
        TheOneProbeImp p = probe();
        return !p.mcc$entityProviders().isEmpty() || !p.mcc$entityOverrides().isEmpty() || !p.mcc$configProviders().isEmpty();
    }

    // ------------------------------------------------------------------ running the providers

    /** How many provider calls threw so far (the self test checks it stays at what broken fixtures cause). */
    public static int failureCount() {
        return FAILURES.get();
    }

    private static void warnOnce(Object owner, String what, Throwable e) {
        FAILURES.incrementAndGet();
        String key = owner.getClass().getName();
        if (WARNED.add(key)) LOG.warn("The One Probe {} {} failed (reported once): {}", what, key, e.toString());
    }

    /**
     * What a look gave: the box; whether an override wrote the standard part (picture, name and mod) itself; and the settings that mods' config providers
     * turned off for it, named as in {@link #turnedOff}. {@code mods}: for each part of the box the mods it is from, comma separated.
     */
    public record Look(ProbeInfo info, boolean replaced, Set<String> off, Map<IElement, String> mods) {}

    /** The settings of {@code after} that show nothing in this mode and did not come so from {@code before}. */
    static Set<String> turnedOff(IProbeConfig before, IProbeConfig after, ProbeMode mode) {
        Set<String> off = new java.util.TreeSet<>();
        if (after.getRFMode() == 0 && before.getRFMode() != 0) off.add("energy");
        if (after.getTankMode() == 0 && before.getTankMode() != 0) off.add("tank");
        turnedOff(off, "tank", before.getShowTankSetting(), after.getShowTankSetting(), mode);
        turnedOff(off, "lever", before.getShowLeverSetting(), after.getShowLeverSetting(), mode);
        turnedOff(off, "horse", before.getHorseStatSetting(), after.getHorseStatSetting(), mode);
        turnedOff(off, "owner", before.getAnimalOwnerSetting(), after.getAnimalOwnerSetting(), mode);
        turnedOff(off, "brewing", before.getShowBrewStandSetting(), after.getShowBrewStandSetting(), mode);
        turnedOff(off, "mod", before.getShowModName(), after.getShowModName(), mode);
        turnedOff(off, "harvest", before.getShowHarvestLevel(), after.getShowHarvestLevel(), mode);
        turnedOff(off, "crop", before.getShowCropPercentage(), after.getShowCropPercentage(), mode);
        turnedOff(off, "chest", before.getShowChestContents(), after.getShowChestContents(), mode);
        turnedOff(off, "redstone", before.getShowRedstone(), after.getShowRedstone(), mode);
        turnedOff(off, "health", before.getShowMobHealth(), after.getShowMobHealth(), mode);
        turnedOff(off, "growth", before.getShowMobGrowth(), after.getShowMobGrowth(), mode);
        turnedOff(off, "effects", before.getShowMobPotionEffects(), after.getShowMobPotionEffects(), mode);
        return off;
    }

    private static void turnedOff(Set<String> off, String name, IProbeConfig.ConfigMode before, IProbeConfig.ConfigMode after, ProbeMode mode) {
        if (before != after && !Tools.show(mode, after)) off.add(name);
    }

    /** One provider's turn with the box; one that throws leaves TOP's line with its id. */
    private static void ask(ProbeInfo info, Map<IElement, String> mods, Set<String> of, Object provider, String what, java.util.function.Supplier<String> id,
            Runnable turn) {
        try {
            turn.run();
        } catch (RuntimeException | LinkageError ex) {
            warnOnce(provider, what, ex);
            String name;
            try {
                name = id.get();
            } catch (RuntimeException | LinkageError unnamed) {
                name = provider.getClass().getName();
            }
            info.text(TextStyleClass.LABEL + "Error: " + TextStyleClass.ERROR + name);
        }
        for (IElement part : info.getElements()) mods.putIfAbsent(part, String.join(",", of));
    }

    /** The settings for one look: the defaults, changed by the mods' config providers. Providers read them from {@code Config.getRealConfig()}. */
    private static IProbeConfig configured(java.util.function.BiConsumer<IProbeConfigProvider, IProbeConfig> question) {
        IProbeConfig config = probe().createProbeConfig();
        for (var e : probe().mcc$configProviders()) {
            try {
                question.accept(e.value(), config);
            } catch (RuntimeException | LinkageError ex) {
                warnOnce(e.value(), "config provider", ex);
            }
        }
        Config.setRealConfig(config);
        return config;
    }

    /** Runs the block-side providers in TOP's order: config providers, display overrides, the block's own accessor, then the registered providers. */
    public static Look lookAtBlock(ProbeMode mode, EntityPlayer player, World world, IBlockState state, IProbeHitData hit, Block block) {
        TheOneProbeImp p = probe();
        ProbeInfo info = new ProbeInfo();
        IProbeConfig config = configured((provider, c) -> provider.getProbeConfig(c, player, world, state, hit));
        boolean[] replaced = {false};
        Map<IElement, String> mods = new java.util.IdentityHashMap<>();
        // the overrides were asked by TOP's own provider, so an error in one is that provider's; what they write stands for the name and is nobody's line
        ask(info, mods, Set.of(), p, "block display override", () -> "theoneprobe:default", () -> {
            for (var e : p.mcc$blockOverrides()) if (replaced[0] = e.value().overrideStandardInfo(mode, info, player, world, state, hit)) break;
        });
        if (block instanceof IProbeInfoAccessor accessor)
            ask(info, mods, ProviderCalls.modsOf(accessor, null), accessor, "block accessor", () -> "theoneprobe:block", () -> accessor.addProbeInfo(mode, info, player, world, state, hit));
        for (var e : p.mcc$providers())
            ask(info, mods, ProviderCalls.modsOf(e.value(), e.owner()), e.value(), "provider", e.value()::getID,
                    () -> e.value().addProbeInfo(mode, info, player, world, state, hit));
        return new Look(info, replaced[0], turnedOff(Config.getDefaultConfig(), config, mode), mods);
    }

    public static ProbeInfo buildBlock(ProbeMode mode, EntityPlayer player, World world, IBlockState state, IProbeHitData hit, Block block) {
        return lookAtBlock(mode, player, world, state, hit, block).info();
    }

    public static Look lookAtEntity(ProbeMode mode, EntityPlayer player, World world, Entity entity, IProbeHitEntityData hit) {
        TheOneProbeImp p = probe();
        ProbeInfo info = new ProbeInfo();
        IProbeConfig config = configured((provider, c) -> provider.getProbeConfig(c, player, world, entity, hit));
        boolean[] replaced = {false};
        Map<IElement, String> mods = new java.util.IdentityHashMap<>();
        ask(info, mods, Set.of(), p, "entity display override", () -> "theoneprobe:entity.default", () -> {
            for (var e : p.mcc$entityOverrides()) if (replaced[0] = e.value().overrideStandardInfo(mode, info, player, world, entity, hit)) break;
        });
        if (entity instanceof IProbeInfoEntityAccessor accessor)
            ask(info, mods, ProviderCalls.modsOf(accessor, null), accessor, "entity accessor", () -> "theoneprobe:entity.entity",
                    () -> accessor.addProbeInfo(mode, info, player, world, entity, hit));
        for (var e : p.mcc$entityProviders())
            ask(info, mods, ProviderCalls.modsOf(e.value(), e.owner()), e.value(), "entity provider", e.value()::getID,
                    () -> e.value().addProbeEntityInfo(mode, info, player, world, entity, hit));
        return new Look(info, replaced[0], turnedOff(Config.getDefaultConfig(), config, mode), mods);
    }

    public static ProbeInfo buildEntity(ProbeMode mode, EntityPlayer player, World world, Entity entity, IProbeHitEntityData hit) {
        return lookAtEntity(mode, player, world, entity, hit).info();
    }

    // ------------------------------------------------------------------ reducing the tree

    /** Turns a legacy item stack into the NBT the client draws it from (null for an empty stack). */
    public interface StackEncoder {
        net.minecraft.nbt.CompoundTag encode(ItemStack stack);

        /** What the client makes the entity's picture from; null for a player, who is there, and for one it can not make. */
        default net.minecraft.nbt.CompoundTag portrait(Entity entity) {
            return null;
        }

        /** The name to show for an item label. */
        default String name(ItemStack stack) {
            return stack == null ? "" : stack.getDisplayName();
        }
    }

    /** The tree the provider filled as {@link TopNode}s; null when it holds nothing to show. */
    public static TopNode toNode(ProbeInfo info, StackEncoder stacks) {
        TopNode node = convert(info, stacks);
        return node == null || TopNode.isEmpty(node) ? null : node;
    }

    /** The same for a look; {@code mods} gets whose each part of the box is, in the order of the node's children. */
    static TopNode toNode(Look look, StackEncoder stacks, List<String> mods) {
        TopNode node = convert(look.info(), stacks, part -> mods.add(look.mods().getOrDefault(part, "")));
        return TopNode.isEmpty(node) ? null : node;
    }

    private static TopNode convert(IElement element, StackEncoder stacks) {
        return convert(element, stacks, part -> { });
    }

    /** {@code kept} hears of each part of a layout that became a node. */
    private static TopNode convert(IElement element, StackEncoder stacks, java.util.function.Consumer<IElement> kept) {
        if (element instanceof ProbeInfo layout) {
            List<TopNode> children = new ArrayList<>();
            for (IElement child : layout.getElements()) {
                TopNode n = convert(child, stacks);
                if (n == null) continue;
                children.add(n);
                kept.accept(child);
            }
            var s = layout.getStyle();
            return new TopNode.Layout(layout.isVertical(), s.getSpacing(), s.getAlignment() == null ? 0 : s.getAlignment().ordinal(), s.getBorderColor(), children);
        }
        if (element instanceof ElementText t) return new TopNode.Text(t.getText());
        if (element instanceof ElementItem i) {
            var tag = stacks.encode(i.getStack());
            if (tag == null) return null;
            var s = i.getStyle();
            return new TopNode.Item(tag, i.getStack().getCount(), s == null ? 20 : s.getWidth(), s == null ? 20 : s.getHeight());
        }
        if (element instanceof ElementItemLabel i) {
            var tag = stacks.encode(i.getStack());
            return tag == null ? null : new TopNode.ItemLabel(tag);
        }
        if (element instanceof ElementProgress p) {
            var s = p.getStyle() == null ? new ProgressStyle() : p.getStyle();
            return new TopNode.Progress(p.getCurrent(), p.getMax(), s.getFilledColor(), s.getAlternatefilledColor(), s.getBorderColor(), s.getBackgroundColor(),
                    s.isShowText(), s.getNumberFormat() == null ? 0 : s.getNumberFormat().ordinal(), s.getPrefix() == null ? "" : s.getPrefix(),
                    s.getSuffix() == null ? "" : s.getSuffix(), s.isLifeBar(), s.isArmorBar(), s.getWidth(), s.getHeight());
        }
        if (element instanceof ElementEntity e) {
            var s = e.getStyle() == null ? new EntityStyle() : e.getStyle();
            var shown = stacks.portrait(e.getEntity());
            String name = e.getEntity() != null ? String.valueOf(e.getEntity().getName()) : e.getEntityName();
            return name == null || name.isBlank() ? null : new TopNode.Entity(name, shown == null ? new net.minecraft.nbt.CompoundTag() : shown,
                    e.getEntity() instanceof EntityPlayer player ? player.getEntityId() : -1, s.getScale(), s.getWidth(), s.getHeight());
        }
        if (element instanceof ElementIcon i) {
            var s = i.getStyle() == null ? new IconStyle() : i.getStyle();
            return i.getIcon() == null ? null : new TopNode.Icon(i.getIcon().toString(), i.getU(), i.getV(), i.getW(), i.getH(), s.getWidth(), s.getHeight(),
                    s.getTextureWidth(), s.getTextureHeight());
        }
        return custom(element);
    }

    /** A mod's own element, in the bytes it writes for its factory on the client; null for TOP's own kinds and for one nobody can make again. */
    private static TopNode custom(IElement element) {
        if (element == null || probe().getElementFactory(element.getID()) == null) return null;
        var buf = io.netty.buffer.Unpooled.buffer();
        try {
            element.toBytes(buf);
            if (buf.readableBytes() > TopNode.MAX_CUSTOM) return null;
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return new TopNode.Custom(element.getID(), data);
        } catch (RuntimeException | LinkageError e) {
            return null; // the element is left out, the rest of the tooltip stays
        } finally {
            buf.release();
        }
    }

    /** The element {@code node} stands for, made by the factory its mod registered; null when that is not there or fails. */
    public static IElement restore(TopNode.Custom node) {
        var factory = probe().getElementFactory(node.id());
        if (factory == null) return null;
        try {
            return factory.createElement(io.netty.buffer.Unpooled.wrappedBuffer(node.data()));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The lines the tree amounts to (for the self test and logs): text only, bars as "[cur/max]", items as their name. */
    public static List<String> describe(TopNode node, StackEncoder stacks) {
        List<String> lines = new ArrayList<>();
        describe(node, lines, new StringBuilder(), true);
        return lines;
    }

    private static void describe(TopNode node, List<String> lines, StringBuilder line, boolean vertical) {
        if (node instanceof TopNode.Layout l) {
            if (l.vertical()) {
                flush(lines, line);
                for (TopNode c : l.children()) {
                    describe(c, lines, line, true);
                    flush(lines, line);
                }
            } else {
                for (TopNode c : l.children()) describe(c, lines, line, false);
            }
            return;
        }
        if (line.length() > 0) line.append(' ');
        if (node instanceof TopNode.Text t) line.append(t.text());
        else if (node instanceof TopNode.Progress p) line.append('[').append(p.prefix()).append(p.current()).append('/').append(p.max()).append(p.suffix()).append(']');
        else if (node instanceof TopNode.Entity e) line.append(e.name());
        else if (node instanceof TopNode.Icon i) line.append("<icon ").append(i.icon()).append('>');
        else if (node instanceof TopNode.Custom c) line.append("<element ").append(c.id()).append('>');
        else if (node instanceof TopNode.Item i) line.append("<item ").append(i.stack().getString("id")).append('>');
        else if (node instanceof TopNode.ItemLabel i) line.append("<label ").append(i.stack().getString("id")).append('>');
    }

    private static void flush(List<String> lines, StringBuilder line) {
        if (line.length() > 0) lines.add(line.toString());
        line.setLength(0);
    }
}
