package legacyconnector.v1_7_10.net.minecraft.stats;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;

public class Achievement extends StatBase {
    public final int displayColumn;
    public final int displayRow;
    public final Achievement parentAchievement;
    private final String achievementDescription;
    private IStatStringFormat statStringFormatter;
    public final ItemStack theItemStack;
    private boolean isSpecial;
    /**
     * Set when this achievement stands for an advancement of another version's mod (1.12 replaced achievements with advancements): it is
     * unlocked when the player has that advancement ({@code Achievements1710.ofAdvancement}).
     */
    public net.minecraft.resources.Identifier mcc$advancement;

    public Achievement(String id, String name, int column, int row, Item icon, Achievement parent) {
        this(id, name, column, row, new ItemStack(icon), parent);
    }

    public Achievement(String id, String name, int column, int row, Block icon, Achievement parent) {
        this(id, name, column, row, new ItemStack(icon), parent);
    }

    public Achievement(String id, String name, int column, int row, ItemStack icon, Achievement parent) {
        super(id, new ChatComponentTranslation("achievement." + name));
        this.theItemStack = icon;
        this.achievementDescription = "achievement." + name + ".desc";
        this.displayColumn = column;
        this.displayRow = row;
        if (column < AchievementList.minDisplayColumn) AchievementList.minDisplayColumn = column;
        if (row < AchievementList.minDisplayRow) AchievementList.minDisplayRow = row;
        if (column > AchievementList.maxDisplayColumn) AchievementList.maxDisplayColumn = column;
        if (row > AchievementList.maxDisplayRow) AchievementList.maxDisplayRow = row;
        this.parentAchievement = parent;
    }

    @Override
    public Achievement initIndependentStat() {
        this.isIndependent = true;
        return this;
    }

    public Achievement setSpecial() {
        this.isSpecial = true;
        return this;
    }

    @Override
    public Achievement registerStat() {
        super.registerStat();
        AchievementList.achievementList.add(this);
        return this;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IChatComponent getStatName() {
        var name = super.getStatName();
        if (name != null) name.getChatStyle().setColor(getSpecial() ? legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.DARK_PURPLE
                : legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.GREEN);
        return name;
    }

    @Override
    public boolean isAchievement() {
        return true;
    }

    /** The description for the modern tooltip: as its key, so each player reads it in their own language; a formatter's words are made here. */
    public net.minecraft.network.chat.Component mcc$description() {
        return statStringFormatter != null ? net.minecraft.network.chat.Component.literal(getDescription()) : net.minecraft.network.chat.Component.translatable(achievementDescription);
    }

    public String getDescription() {
        return statStringFormatter != null ? statStringFormatter.formatString(StatCollector.translateToLocal(achievementDescription))
                : StatCollector.translateToLocal(achievementDescription);
    }

    public Achievement setStatStringFormatter(IStatStringFormat formatter) {
        this.statStringFormatter = formatter;
        return this;
    }

    /** The translation key of the description (the name's key is the stat name's). */
    public String mcc$descriptionKey() {
        return achievementDescription;
    }

    public boolean getSpecial() {
        return isSpecial;
    }

    @Override
    public Achievement func_150953_b(Class<?> cls) {
        super.func_150953_b(cls);
        return this;
    }
}
