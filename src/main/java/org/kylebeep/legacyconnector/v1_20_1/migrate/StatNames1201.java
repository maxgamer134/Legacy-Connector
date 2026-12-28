package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.StatType;
import net.minecraft.util.FormattedCharSequence;

/**
 * The display name of a statistic kind a mod made with {@code new StatType(registry)}: until 1.20.1 {@code getDisplayName()} made it up from the id the
 * kind was registered under ({@code stat_type.<namespace>.<path>}). The id is not known in the constructor, so the name looks it up when it is read.
 */
public final class StatNames1201 {
    private StatNames1201() {}

    /** {@code =args} token of {@code new StatType(registry)}. */
    public static Component name() {
        return new Name();
    }

    private static final class Name implements Component {
        private ComponentContents contents;

        @Override
        public ComponentContents getContents() {
            if (contents == null) {
                for (StatType<?> type : BuiltInRegistries.STAT_TYPE) {
                    if (type.getDisplayName() != this) continue;
                    Identifier id = BuiltInRegistries.STAT_TYPE.getKey(type);
                    if (id != null) contents = new TranslatableContents(id.toLanguageKey("stat_type"), null, TranslatableContents.NO_ARGS);
                    break;
                }
            }
            return contents != null ? contents : PlainTextContents.EMPTY; // not registered yet
        }

        @Override
        public Style getStyle() {
            return Style.EMPTY;
        }

        @Override
        public List<Component> getSiblings() {
            return List.of();
        }

        @Override
        public FormattedCharSequence getVisualOrderText() {
            return Language.getInstance().getVisualOrder(this);
        }
    }
}
