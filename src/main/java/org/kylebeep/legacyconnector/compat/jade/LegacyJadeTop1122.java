package org.kylebeep.legacyconnector.compat.jade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.LeverBlock;
import org.kylebeep.legacyconnector.compat.top.TopNode;
import org.kylebeep.legacyconnector.compat.top.TopServer1122;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.JadeIds;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElement;

/**
 * The One Probe (1.12.2) -> Jade bridge, Jade half: the providers legacy mods registered on TOP run on the server for the legacy block or entity the
 * player looks at ({@link TopServer1122}), their probe info travels in Jade's server data and is drawn here in Jade's tooltip
 * ({@link TopElements1122}). TOP shows extended information while the player sneaks; so does the server side here.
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
        registration.addTooltipCollectedCallback((box, accessor) -> leaveOut(box.getTooltip(), accessor));
    }

    static void registerCommon(IWailaCommonRegistration registration) {
        // for the block, not the block entity: Jade asks these also where there is no block entity, and The One Probe asked for every block
        registration.registerBlockDataProvider(new BlockData(), net.minecraft.world.level.block.Block.class);
        registration.registerEntityDataProvider(new EntityData(), net.minecraft.world.entity.Entity.class);
    }

    private static final class BlockData implements IServerDataProvider<BlockAccessor> {
        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            CompoundTag look = TopServer1122.blockData(accessor.getPlayer(), accessor.getLevel(), accessor.getPosition(), accessor.getBlockState(),
                    accessor.getSide(), accessor.getHitResult().getLocation(), pick(accessor));
            if (look != null) data.merge(look);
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
            CompoundTag look = TopServer1122.entityData(accessor.getPlayer(), accessor.getLevel(), accessor.getEntity(), accessor.getHitResult().getLocation());
            if (look != null) data.merge(look);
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
            draw(tooltip, accessor.getServerData(), accessor.getLevel().registryAccess(), () -> LegacyJade1122.said(accessor, config));
        }

        @Override
        public ResourceLocation getUid() {
            return BLOCKS;
        }
    }

    private static final class Entities implements IEntityComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            draw(tooltip, accessor.getServerData(), accessor.getLevel().registryAccess(), () -> LegacyJade1122.said(accessor, config));
        }

        @Override
        public ResourceLocation getUid() {
            return ENTITIES;
        }
    }

    private static void draw(ITooltip tooltip, CompoundTag serverData, HolderLookup.Provider registries, Supplier<WailaSaid1122> said) {
        if (serverData == null || !serverData.contains(TopServer1122.KEY)) return;
        try {
            // the box itself is a column: each of its parts is a line
            if (!(TopNode.decode(serverData.getCompound(TopServer1122.KEY)) instanceof TopNode.Layout root)) return;
            for (TopNode part : notSaid(root, serverData.getList(TopServer1122.MODS, Tag.TAG_STRING), said, node -> TopElements1122.words(node, registries))) {
                IElement element = TopElements1122.of(part, registries);
                if (element != null) tooltip.add(element);
            }
        } catch (RuntimeException e) {
            // a malformed tree draws nothing
        }
    }

    /** The parts of the box without what the mod that wrote them gave Waila in the same words. {@code mods}: whose each part is. */
    static List<TopNode> notSaid(TopNode.Layout box, ListTag mods, Supplier<WailaSaid1122> said, Function<TopNode, String> text) {
        List<TopNode> left = new ArrayList<>();
        WailaSaid1122 waila = null;
        for (int i = 0; i < box.children().size(); i++) {
            TopNode part = box.children().get(i);
            String of = mods.getString(i);
            if (!of.isEmpty()) {
                if (waila == null) waila = said.get();
                part = waila.without(part, new HashSet<>(Arrays.asList(of.split(","))), text);
            }
            if (part != null) left.add(part);
        }
        return left;
    }

    /** Takes Jade's lines away that stand for what The One Probe would not have shown here. */
    private static void leaveOut(ITooltip tooltip, Accessor<?> accessor) {
        CompoundTag data = accessor.getServerData();
        if (data == null || !data.contains(TopServer1122.REPLACED) && !data.contains(TopServer1122.OFF)) return;
        boolean lever = accessor instanceof BlockAccessor b && (b.getBlock() instanceof LeverBlock || b.getBlock() instanceof DiodeBlock);
        for (ResourceLocation line : linesOf(data.getBoolean(TopServer1122.REPLACED), data.getString(TopServer1122.OFF), lever)) tooltip.remove(line);
    }

    /** Jade's lines for the standard part (the name and the mod) and for the settings that are off. */
    static Set<ResourceLocation> linesOf(boolean replaced, String off, boolean lever) {
        Set<ResourceLocation> lines = new LinkedHashSet<>();
        if (replaced) {
            lines.add(JadeIds.CORE_OBJECT_NAME);
            lines.add(JadeIds.CORE_MOD_NAME);
        }
        for (String setting : off.split(",")) {
            switch (setting) {
                case "energy" -> lines.add(JadeIds.UNIVERSAL_ENERGY_STORAGE);
                case "tank" -> lines.add(JadeIds.UNIVERSAL_FLUID_STORAGE);
                case "chest" -> lines.add(JadeIds.UNIVERSAL_ITEM_STORAGE);
                case "mod" -> lines.add(JadeIds.CORE_MOD_NAME);
                case "harvest" -> lines.add(JadeIds.MC_HARVEST_TOOL);
                case "crop" -> lines.add(JadeIds.MC_CROP_PROGRESS);
                case "brewing" -> lines.add(JadeIds.MC_BREWING_STAND);
                // Jade has one line for the setting of a lever, a repeater or a comparator and for the power of other blocks
                case "lever" -> {
                    if (lever) lines.add(JadeIds.MC_REDSTONE);
                }
                case "redstone" -> {
                    if (!lever) lines.add(JadeIds.MC_REDSTONE);
                }
                case "health" -> {
                    lines.add(JadeIds.MC_ENTITY_HEALTH);
                    lines.add(JadeIds.MC_ENTITY_ARMOR);
                }
                case "growth" -> lines.add(JadeIds.MC_MOB_GROWTH);
                case "effects" -> lines.add(JadeIds.MC_POTION_EFFECTS);
                case "owner" -> lines.add(JadeIds.MC_ANIMAL_OWNER);
                case "horse" -> lines.add(JadeIds.MC_HORSE_STATS);
                default -> { }
            }
        }
        return lines;
    }
}
