package legacyconnector.v1_12_2.mcp.mobius.waila.addons.core;

import java.util.List;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaConfigHandler;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaEntityAccessor;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaEntityProvider;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_12_2.mcp.mobius.waila.config.FormattingConfig;
import legacyconnector.v1_12_2.mcp.mobius.waila.utils.ModIdentification;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityRegistry;

/** Waila's own provider for entities: the name, the health and the mod's name. Mods extend it, and read how much health it writes as hearts. */
public class HUDHandlerEntities implements IWailaEntityProvider {
    /** The hearts in a row. */
    public static int nhearts = 20;
    /** An entity with more health than this has it written as a number. */
    public static float maxhpfortext = 40.0F;

    @Override
    public List<String> getWailaHead(Entity entity, List<String> currenttip, IWailaEntityAccessor accessor, IWailaConfigHandler config) {
        String format = FormattingConfig.entityFormat;
        if (blank(format)) {
            currenttip.add("Unknown");
            return currenttip;
        }
        try {
            currenttip.add("\u00a7r" + String.format(format, entity.getName()));
        } catch (RuntimeException e) {
            currenttip.add("\u00a7r" + String.format(format, "Unknown"));
        }
        return currenttip;
    }

    @Override
    public List<String> getWailaBody(Entity entity, List<String> currenttip, IWailaEntityAccessor accessor, IWailaConfigHandler config) {
        if (!config.getConfig("general.showhp") || !(entity instanceof EntityLivingBase living)) return currenttip;
        if (nhearts <= 0) nhearts = 20;
        float health = living.getHealth(), max = living.getMaxHealth();
        if (max > maxhpfortext) currenttip.add(String.format(healthWord() + ": %.0f / %.0f", health, max));
        else currenttip.add(SpecialChars.getRenderString("waila.health", String.valueOf(nhearts), String.valueOf(health / 2.0F), String.valueOf(max / 2.0F)));
        return currenttip;
    }

    @Override
    public List<String> getWailaTail(Entity entity, List<String> currenttip, IWailaEntityAccessor accessor, IWailaConfigHandler config) {
        if (blank(FormattingConfig.modNameFormat)) return currenttip;
        String mod = modOf(entity);
        if (!blank(mod)) currenttip.add(String.format(FormattingConfig.modNameFormat, mod));
        return currenttip;
    }

    /** Waila's word, which is in the language files of its own jar. */
    private static String healthWord() {
        String word = I18n.translateToLocal("hud.msg.health");
        return word == null || word.equals("hud.msg.health") ? "Health" : word;
    }

    private static String modOf(Entity entity) {
        var entry = EntityRegistry.getEntry(entity.getClass());
        return entry == null || entry.getRegistryName() == null ? "Unknown" : ModIdentification.findModContainer(entry.getRegistryName().getNamespace()).getName();
    }

    private static boolean blank(String text) {
        return text == null || text.isEmpty();
    }
}
