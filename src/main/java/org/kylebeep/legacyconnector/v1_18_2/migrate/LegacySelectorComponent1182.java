package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.Optional;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.SelectorContents;

/** Minecraft 1.18.2's {@code SelectorComponent} ({@code new SelectorComponent("@a", separator)}; 1.19 has {@code Component.selector}). */
public class LegacySelectorComponent1182 extends LegacyBaseComponent1182 {
    /** Up to 1.16: no separator. */
    public LegacySelectorComponent1182(String pattern) {
        this(pattern, Optional.empty());
    }

    public LegacySelectorComponent1182(String pattern, Optional<Component> separator) {
        super(new SelectorContents(pattern, separator));
    }

    public String getPattern() {
        return ((SelectorContents) getContents()).getPattern();
    }

    /** {@code SelectorComponent.getSelector()}, null when the pattern does not parse. */
    public EntitySelector getSelector() {
        return ((SelectorContents) getContents()).getSelector();
    }

    public Optional<Component> getSeparator() {
        return ((SelectorContents) getContents()).separator();
    }

    @Override
    public LegacySelectorComponent1182 plainCopy() {
        return new LegacySelectorComponent1182(getPattern(), getSeparator());
    }
}
