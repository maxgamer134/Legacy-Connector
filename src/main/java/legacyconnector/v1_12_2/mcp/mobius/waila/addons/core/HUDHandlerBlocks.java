package legacyconnector.v1_12_2.mcp.mobius.waila.addons.core;

import java.util.List;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaConfigHandler;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaDataAccessor;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ConfigHandler;
import legacyconnector.v1_12_2.mcp.mobius.waila.config.FormattingConfig;
import legacyconnector.v1_12_2.mcp.mobius.waila.overlay.DisplayUtil;
import legacyconnector.v1_12_2.mcp.mobius.waila.utils.Constants;
import legacyconnector.v1_12_2.mcp.mobius.waila.utils.ModIdentification;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyBool;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;

/** Waila's own provider for blocks: the name, the id with the metadata, the states and the mod's name. Mods extend it for their blocks. */
public class HUDHandlerBlocks implements IWailaDataProvider {
    @Override
    public List<String> getWailaHead(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
        if (accessor.getBlockState().getMaterial().isLiquid()) return currenttip;
        String shown = DisplayUtil.itemDisplayNameShort(itemStack);
        String name = shown != null && !shown.endsWith("Unnamed") ? shown : null;
        if (name != null) currenttip.add(name);
        if (itemStack.getItem() == Items.REDSTONE) {
            String power = "" + accessor.getMetadata();
            currenttip.set(currenttip.size() - 1, name + " " + (power.length() < 2 ? " " + power : power));
        }
        if (currenttip.isEmpty()) {
            currenttip.add("\u00a7r" + String.format(FormattingConfig.blockFormat, "< Unnamed >"));
        } else if (ConfigHandler.instance().getConfig("general", Constants.CFG_WAILA_METADATA, true) && !blank(FormattingConfig.metaFormat)) {
            currenttip.add("\u00a7r" + String.format(FormattingConfig.metaFormat, String.valueOf(accessor.getBlock().getRegistryName()), accessor.getMetadata()));
        }
        return currenttip;
    }

    @Override
    public List<String> getWailaBody(ItemStack itemStack, List<String> tooltip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
        if (!config.getConfig("general.showstates")) return tooltip;
        IBlockState actual = accessor.getBlock().getActualState(accessor.getBlockState(), accessor.getWorld(), accessor.getPosition());
        for (IProperty<?> property : accessor.getBlock().getBlockState().getProperties()) {
            Comparable<?> value = actual.getValue(property);
            tooltip.add(property.getName() + ": " + (property instanceof PropertyBool ? Boolean.TRUE.equals(value) ? TextFormatting.GREEN : TextFormatting.RED : "") + value);
        }
        return tooltip;
    }

    @Override
    public List<String> getWailaTail(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
        if (!accessor.getBlockState().getMaterial().isLiquid() && !blank(FormattingConfig.modNameFormat))
            currenttip.add(String.format(FormattingConfig.modNameFormat, ModIdentification.nameFromStack(itemStack)));
        return currenttip;
    }

    private static boolean blank(String format) {
        return format == null || format.isEmpty();
    }
}
