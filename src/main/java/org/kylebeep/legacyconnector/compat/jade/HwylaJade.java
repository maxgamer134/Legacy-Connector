package org.kylebeep.legacyconnector.compat.jade;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.compat.hwyla.HwylaAccessor;
import org.kylebeep.legacyconnector.compat.hwyla.HwylaRegistrar;
import org.kylebeep.legacyconnector.compat.hwyla.IPluginConfig;
import org.kylebeep.legacyconnector.compat.hwyla.ITaggableList;
import org.kylebeep.legacyconnector.compat.hwyla.RenderContext;
import org.kylebeep.legacyconnector.compat.hwyla.RenderableTextComponent;
import org.kylebeep.legacyconnector.compat.hwyla.TooltipPosition;
import org.kylebeep.legacyconnector.compat.hwyla.Waila;
import org.kylebeep.legacyconnector.compat.hwyla.WailaRenderEvent;
import org.kylebeep.legacyconnector.compat.hwyla.WailaTooltipEvent;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.JadeCompat;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.JadeIds;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/** The client half of the Waila plugins of 1.13.2 to 1.16.5 mods: their lines, items and entity overrides in Jade's tooltip ({@link HwylaRegistrar}). */
final class HwylaJade {
    private static final Identifier BLOCKS = Identifier.fromNamespaceAndPath("legacyconnector", "hwyla_blocks");
    private static final Identifier ENTITIES = Identifier.fromNamespaceAndPath("legacyconnector", "hwyla_entities");

    private HwylaJade() {}

    static void register(IWailaClientRegistration registration) {
        HwylaRegistrar.runPlugins();
        HwylaRegistrar.INSTANCE.config().forEach((key, value) -> JadeCompat.addConfig(registration, key, value));
        Blocks blocks = new Blocks();
        registration.registerBlockComponent(blocks, Block.class);
        registration.registerBlockIcon(blocks, Block.class);
        Entities entities = new Entities();
        registration.registerEntityComponent(entities, Entity.class);
        registration.registerEntityIcon(entities, Entity.class);
        registration.addRayTraceCallback((hit, accessor, original) -> {
            if (!(accessor instanceof EntityAccessor e) || e.getEntity() == null || !HwylaRegistrar.INSTANCE.concerns(e.getEntity())) return accessor;
            Entity shown = HwylaRegistrar.INSTANCE.shownFor(of(e), new Config(null));
            return shown == e.getEntity() ? accessor : LegacyConnectorJadeClient.looksAt(registration, e, shown, hit);
        });
        registration.addBeforeRenderCallback((box, rect, graphics, accessor) -> {
            if (!Waila.CONFIG.get().getGeneral().shouldDisplayTooltip()) return true;
            HwylaAccessor legacy = HwylaRegistrar.INSTANCE.used() ? of(accessor) : null;
            return legacy != null && NeoForge.EVENT_BUS.post(new WailaRenderEvent.Pre(legacy, rectangle(rect))).isCanceled();
        });
        registration.addAfterRenderCallback((box, rect, graphics, accessor) -> {
            if (HwylaRegistrar.INSTANCE.used()) NeoForge.EVENT_BUS.post(new WailaRenderEvent.Post(rectangle(rect)));
        });
    }

    private static Rectangle rectangle(snownee.jade.api.ui.TooltipRect rect) {
        var r = rect.rect;
        return new Rectangle(r.getX(), r.getY(), r.getWidth(), r.getHeight());
    }

    private static HwylaAccessor of(Accessor<?> accessor) {
        return accessor instanceof BlockAccessor b ? of(b) : accessor instanceof EntityAccessor e ? of(e) : null;
    }

    static HwylaAccessor of(BlockAccessor jade) {
        return new HwylaAccessor(jade.getLevel(), jade.getPlayer(), jade.getBlockState(), jade.getBlockEntity(), null, jade.getHitResult(), jade.getPosition(),
                jade.getSide(), jade.getPickedResult(), synced(jade), Vec3.atLowerCornerOf(jade.getPosition()).subtract(viewer(jade)), partialTick());
    }

    static HwylaAccessor of(EntityAccessor jade) {
        Entity entity = jade.getEntity();
        return new HwylaAccessor(jade.getLevel(), jade.getPlayer(), null, null, entity, jade.getHitResult(), null, null, ItemStack.EMPTY, synced(jade),
                entity.position().subtract(viewer(jade)), partialTick());
    }

    private static net.minecraft.nbt.CompoundTag synced(Accessor<?> jade) {
        var data = jade.getServerData();
        return data != null && data.contains(HwylaJadeData.DATA_KEY) ? data.getCompoundOrEmpty(HwylaJadeData.DATA_KEY) : null;
    }

    private static Vec3 viewer(Accessor<?> jade) {
        Entity view = Minecraft.getInstance().getCameraEntity();
        return (view == null ? jade.getPlayer() : view).getPosition(partialTick());
    }

    private static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** The plugins' options: Jade's settings hold them; without those (outside a tooltip) the defaults the plugins gave. */
    private record Config(snownee.jade.api.config.IPluginConfig jade) implements IPluginConfig {
        @Override
        public Set<Identifier> getKeys(String namespace) {
            return getKeys().stream().filter(k -> k.getNamespace().equals(namespace)).collect(Collectors.toSet());
        }

        @Override
        public Set<Identifier> getKeys() {
            return HwylaRegistrar.INSTANCE.config().keySet();
        }

        @Override
        public boolean get(Identifier key, boolean defaultValue) {
            Boolean own = HwylaRegistrar.INSTANCE.config().get(key);
            if (own == null) return defaultValue;
            if (jade == null) return own;
            try {
                return jade.get(key);
            } catch (RuntimeException e) {
                return own;
            }
        }
    }

    private static final class Blocks implements IBlockComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, snownee.jade.api.config.IPluginConfig jade) {
            var reg = HwylaRegistrar.INSTANCE;
            if (!reg.used()) return;
            HwylaAccessor legacy = of(accessor);
            Config config = new Config(jade);
            if (!reg.concerns(accessor.getBlock(), accessor.getBlockEntity())) {
                addLines(tooltip, legacy, new org.kylebeep.legacyconnector.compat.hwyla.TaggableList<>(), null);
                return;
            }
            Component name = Component.literal(tooltip.getMessage(JadeIds.CORE_OBJECT_NAME));
            var head = reg.blockLines(TooltipPosition.HEAD, name, legacy, config);
            head.addAll(reg.blockLines(TooltipPosition.BODY, name, legacy, config));
            head.addAll(reg.blockLines(TooltipPosition.TAIL, name, legacy, config));
            addLines(tooltip, legacy, head, name);
        }

        @Override
        public IElement getIcon(BlockAccessor accessor, snownee.jade.api.config.IPluginConfig jade, IElement current) {
            if (!HwylaRegistrar.INSTANCE.concerns(accessor.getBlock(), accessor.getBlockEntity())) return null;
            return icon(HwylaRegistrar.INSTANCE.blockStack(of(accessor), new Config(jade)));
        }

        @Override
        public Identifier getUid() {
            return BLOCKS;
        }
    }

    private static final class Entities implements IEntityComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, snownee.jade.api.config.IPluginConfig jade) {
            var reg = HwylaRegistrar.INSTANCE;
            if (!reg.used()) return;
            HwylaAccessor legacy = of(accessor);
            Config config = new Config(jade);
            if (!reg.concerns(accessor.getEntity())) {
                addLines(tooltip, legacy, new org.kylebeep.legacyconnector.compat.hwyla.TaggableList<>(), null);
                return;
            }
            Component name = Component.literal(tooltip.getMessage(JadeIds.CORE_OBJECT_NAME));
            var head = reg.entityLines(TooltipPosition.HEAD, name, legacy, config);
            head.addAll(reg.entityLines(TooltipPosition.BODY, name, legacy, config));
            head.addAll(reg.entityLines(TooltipPosition.TAIL, name, legacy, config));
            addLines(tooltip, legacy, head, name);
        }

        @Override
        public IElement getIcon(EntityAccessor accessor, snownee.jade.api.config.IPluginConfig jade, IElement current) {
            if (!HwylaRegistrar.INSTANCE.concerns(accessor.getEntity())) return null;
            return icon(HwylaRegistrar.INSTANCE.entityStack(of(accessor), new Config(jade)));
        }

        @Override
        public Identifier getUid() {
            return ENTITIES;
        }
    }

    /** Null keeps the icon Jade has. */
    private static IElement icon(ItemStack stack) {
        return stack.isEmpty() ? null : IElementHelper.get().item(stack);
    }

    /**
     * Adds the plugins' lines after the listeners of {@link WailaTooltipEvent} saw them. Jade writes the name itself: an unchanged one is left out, one a
     * plugin replaced takes the place of Jade's.
     */
    private static void addLines(ITooltip tooltip, HwylaAccessor accessor, ITaggableList<Identifier, Component> lines, Component name) {
        List<Component> shown = new ArrayList<>(lines);
        NeoForge.EVENT_BUS.post(new WailaTooltipEvent(shown, accessor));
        Component named = lines.getTag(HwylaRegistrar.NAME);
        boolean first = true;
        for (Component line : shown) {
            if (line == null) continue;
            if (first && name != null && (line == name || line == named || lines.get(0) == line)) {
                if (line != name && !line.getString().equals(name.getString())) tooltip.replace(JadeIds.CORE_OBJECT_NAME, line);
            } else {
                add(tooltip, accessor, line);
            }
            first = false;
        }
    }

    private static void add(ITooltip tooltip, HwylaAccessor accessor, Component line) {
        if (!(line instanceof RenderableTextComponent drawn)) {
            if (!line.getString().isEmpty()) tooltip.add(line);
            return;
        }
        List<IElement> row = new ArrayList<>();
        for (var part : drawn.getRenderers()) {
            if (part.text() != null) row.add(IElementHelper.get().text(part.text()));
            else if (part.getRenderer() != null) row.add(new Drawn(part, accessor));
        }
        if (!row.isEmpty()) tooltip.add(row);
    }

    /** A part a plugin's {@code ITooltipRenderer} draws. One that fails to measure gets no room, one that fails to draw is not asked again. */
    private static final class Drawn extends Element {
        private final RenderableTextComponent.RenderContainer part;
        private final HwylaAccessor accessor;
        private final Vec2 measured;
        private boolean broken;

        Drawn(RenderableTextComponent.RenderContainer part, HwylaAccessor accessor) {
            this.part = part;
            this.accessor = accessor;
            Vec2 at = Vec2.ZERO;
            try {
                Dimension d = part.getRenderer().getSize(part.getData(), accessor);
                if (d != null) at = new Vec2(d.width, d.height);
            } catch (RuntimeException | LinkageError e) {
                broken = true;
            }
            this.measured = at;
        }

        @Override
        public Vec2 getSize() {
            return measured;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, float x, float y, float maxX, float maxY) {
            if (broken) return;
            graphics.flush();
            graphics.pose().pushPose();
            try {
                RenderContext.matrixStack = Gui1192.pose(graphics);
                part.getRenderer().draw(part.getData(), accessor, (int) x, (int) y);
            } catch (RuntimeException | LinkageError e) {
                broken = true;
            } finally {
                graphics.pose().popPose();
            }
        }
    }
}
