package org.kylebeep.legacyconnector.compat.jade;

import java.util.List;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.compat.top.TopNode;
import org.kylebeep.legacyconnector.compat.top.TopServer1122;
import org.kylebeep.legacyconnector.compat.top.TopText1122;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/**
 * The One Probe (1.12.2) -> Jade bridge, Jade half: the providers legacy mods registered on TOP run on the server for the legacy block or entity the
 * player looks at ({@link TopServer1122}), their probe info travels in Jade's server data and is drawn here as tooltip lines: text with TOP's style
 * classes, item icons, progress bars. TOP shows extended information while the player sneaks; so does the server side here.
 */
final class LegacyJadeTop1122 {
    private static final ResourceLocation BLOCKS = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_top_blocks_1122");
    private static final ResourceLocation ENTITIES = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_top_entities_1122");
    private static final ResourceLocation BLOCK_DATA = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_top_block_data_1122");
    private static final ResourceLocation ENTITY_DATA = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_top_entity_data_1122");

    private LegacyJadeTop1122() {}

    static void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(new Blocks(), net.minecraft.world.level.block.Block.class);
        registration.registerEntityComponent(new Entities(), net.minecraft.world.entity.Entity.class);
    }

    static void registerCommon(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(new BlockData(), net.minecraft.world.level.block.entity.BlockEntity.class);
        registration.registerEntityDataProvider(new EntityData(), net.minecraft.world.entity.Entity.class);
    }

    private static final class BlockData implements IServerDataProvider<BlockAccessor> {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            CompoundTag tree = TopServer1122.blockData(accessor.getPlayer(), accessor.getLevel(), accessor.getPosition(), accessor.getBlockState(),
                    accessor.getSide(), accessor.getHitResult().getLocation(), pick(accessor));
            if (tree != null) data.put(TopServer1122.KEY, tree);
        }

        private static ItemStack pick(BlockAccessor accessor) {
            try {
                return accessor.getPickedResult();
            } catch (RuntimeException e) {
                return ItemStack.EMPTY;
            }
        }

        @Override
        public boolean shouldRequestData(BlockAccessor accessor) {
            return TopServer1122.appliesToBlock(accessor.getBlockState());
        }

        @Override
        public ResourceLocation getUid() {
            return BLOCK_DATA;
        }
    }

    private static final class EntityData implements IServerDataProvider<EntityAccessor> {
        @Override
        public void appendServerData(CompoundTag data, EntityAccessor accessor) {
            CompoundTag tree = TopServer1122.entityData(accessor.getPlayer(), accessor.getLevel(), accessor.getEntity(), accessor.getHitResult().getLocation());
            if (tree != null) data.put(TopServer1122.KEY, tree);
        }

        @Override
        public boolean shouldRequestData(EntityAccessor accessor) {
            return TopServer1122.appliesToEntity(accessor.getEntity());
        }

        @Override
        public ResourceLocation getUid() {
            return ENTITY_DATA;
        }
    }

    private static final class Blocks implements IBlockComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            draw(tooltip, accessor.getServerData(), accessor.getLevel().registryAccess());
        }

        @Override
        public ResourceLocation getUid() {
            return BLOCKS;
        }
    }

    private static final class Entities implements IEntityComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            draw(tooltip, accessor.getServerData(), accessor.getLevel().registryAccess());
        }

        @Override
        public ResourceLocation getUid() {
            return ENTITIES;
        }
    }

    private static String translate(String key) {
        return legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(key);
    }

    private static void draw(ITooltip tooltip, CompoundTag serverData, HolderLookup.Provider registries) {
        if (serverData == null || !serverData.contains(TopServer1122.KEY)) return;
        try {
            TopNode root = TopNode.decode(serverData.getCompound(TopServer1122.KEY));
            IElementHelper helper = IElementHelper.get();
            for (List<TopNode> line : TopText1122.flatten(root)) {
                boolean first = true;
                for (TopNode leaf : line) {
                    IElement element = element(helper, leaf, registries);
                    if (element == null) continue;
                    if (first) {
                        tooltip.add(element);
                        first = false;
                    } else {
                        tooltip.append(helper.spacer(3, 0));
                        tooltip.append(element);
                    }
                }
            }
        } catch (RuntimeException e) {
            // a malformed tree draws nothing
        }
    }

    private static IElement element(IElementHelper helper, TopNode node, HolderLookup.Provider registries) {
        if (node instanceof TopNode.Text t) {
            Component c = TopText1122.component(t.text(), LegacyJadeTop1122::translate);
            return c.getString().isBlank() ? null : helper.text(c);
        }
        if (node instanceof TopNode.Entity e) return helper.text(Component.literal(e.name()));
        if (node instanceof TopNode.Item i) {
            ItemStack stack = ItemStack.parse(registries, i.stack()).orElse(ItemStack.EMPTY);
            return stack.isEmpty() ? null : helper.smallItem(stack);
        }
        if (node instanceof TopNode.ItemLabel i) {
            ItemStack stack = ItemStack.parse(registries, i.stack()).orElse(ItemStack.EMPTY);
            return stack.isEmpty() ? null : helper.text(stack.getHoverName());
        }
        if (node instanceof TopNode.Progress p) {
            float ratio = p.max() <= 0 ? 0f : (float) Math.max(0.0, Math.min(1.0, (double) p.current() / p.max()));
            Component text = p.showText() ? Component.literal(progressText(p)) : Component.empty();
            var style = helper.progressStyle().color(p.filled(), p.alternate());
            return helper.progress(ratio, text, style, BoxStyle.getNestedBox(), false);
        }
        if (node instanceof TopNode.Custom c) {
            var own = org.kylebeep.legacyconnector.compat.top.TopBridge1122.restore(c);
            return own == null ? null : new LegacyElement1122(() -> new java.awt.Dimension(own.getWidth(), own.getHeight()), () -> own.render(0, 0));
        }
        return null;
    }

    /** The text TOP printed on a bar: prefix, the current value (and the maximum) in the bar's number format, suffix. */
    static String progressText(TopNode.Progress p) {
        NumberFormat[] formats = NumberFormat.values();
        NumberFormat format = p.format() >= 0 && p.format() < formats.length ? formats[p.format()] : NumberFormat.FULL;
        if (format == NumberFormat.NONE) return p.prefix() + p.suffix();
        String text = p.prefix() + ElementProgress.format(p.current(), format, "");
        if (p.max() > 0 && !p.life() && !p.armor()) text += " / " + ElementProgress.format(p.max(), format, "");
        return text + p.suffix();
    }
}
