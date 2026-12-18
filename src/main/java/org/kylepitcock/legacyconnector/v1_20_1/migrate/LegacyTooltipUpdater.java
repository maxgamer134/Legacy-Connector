package org.kylepitcock.legacyconnector.v1_20_1.migrate;

/**
 * Implemented by a mod widget class that overrides 1.20.1's {@code AbstractWidget.updateTooltip()} (private there, widened by mods that override it;
 * the {@code mc-bridges.tsv} {@code mark:} row). 1.20.1's {@code render} called it after {@code renderWidget} while the widget was visible; 1.21.1 has
 * no such method, so the layer calls it at the same place ({@code AbstractWidgetLegacyTooltipMixin}).
 */
public interface LegacyTooltipUpdater {
    void updateTooltip();
}
