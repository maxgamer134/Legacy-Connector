package legacyconnector.v1_12_2.net.minecraft.stats;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;

/**
 * 1.11.2's achievement (1.12 dropped them for advancements). Mods' achievements become generated advancements and are awarded when the
 * legacy code earns them ({@code Achievements1112}); this class keeps 1.11.2's API for the mod's own code.
 */
public class Achievement extends StatBase {
    public final int displayColumn;
    public final int displayRow;
    public final Achievement parentAchievement;
    private final String achievementDescription;
    private IStatStringFormat statStringFormatter;
    public final ItemStack icon;
    private boolean special;
    /** Whether any achievement was made (a 1.11.2 mod used the API): otherwise nothing is generated. */
    public static volatile boolean mcc$used;

    public Achievement(String statIdIn, String unlocalizedName, int column, int row, Item itemIn, Achievement parent) {
        this(statIdIn, unlocalizedName, column, row, new ItemStack(itemIn), parent);
    }

    public Achievement(String statIdIn, String unlocalizedName, int column, int row, Block blockIn, Achievement parent) {
        this(statIdIn, unlocalizedName, column, row, new ItemStack(blockIn), parent);
    }

    public Achievement(String statIdIn, String unlocalizedName, int column, int row, ItemStack stack, Achievement parent) {
        super(statIdIn, new TextComponentTranslation("achievement." + unlocalizedName));
        this.icon = stack;
        this.achievementDescription = "achievement." + unlocalizedName + ".desc";
        this.displayColumn = column;
        this.displayRow = row;
        if (column < AchievementList.minDisplayColumn) AchievementList.minDisplayColumn = column;
        if (row < AchievementList.minDisplayRow) AchievementList.minDisplayRow = row;
        if (column > AchievementList.maxDisplayColumn) AchievementList.maxDisplayColumn = column;
        if (row > AchievementList.maxDisplayRow) AchievementList.maxDisplayRow = row;
        this.parentAchievement = parent;
        mcc$used = true;
    }

    @Override
    public Achievement initIndependentStat() {
        this.isIndependent = true;
        return this;
    }

    public Achievement setSpecial() {
        this.special = true;
        return this;
    }

    @Override
    public Achievement registerStat() {
        super.registerStat();
        AchievementList.ACHIEVEMENTS.add(this);
        return this;
    }

    public boolean isAchievement() {
        return true;
    }

    @Override
    public ITextComponent getStatName() {
        ITextComponent name = super.getStatName();
        name.getStyle().setColor(getSpecial() ? TextFormatting.DARK_PURPLE : TextFormatting.GREEN);
        return name;
    }

    /** 1.11.2's progress type of the statistic; kept for the mod, the record is the advancement. */
    public Achievement setSerializableClazz(Class<?> clazz) {
        return this;
    }

    public String getDescription() {
        String text = I18n.translateToLocal(achievementDescription);
        return statStringFormatter != null ? statStringFormatter.formatString(text) : text;
    }

    public Achievement setStatStringFormatter(IStatStringFormat formatter) {
        this.statStringFormatter = formatter;
        return this;
    }

    public boolean getSpecial() {
        return special;
    }

    /** The translation key of the description (the title's is the stat name's). */
    public String mcc$descriptionKey() {
        return achievementDescription;
    }

    /** The translation key of the title. */
    public String mcc$titleKey() {
        return super.getStatName() instanceof TextComponentTranslation t ? t.getKey() : null;
    }
}
