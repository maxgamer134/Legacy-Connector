package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.network.chat.contents.ScoreContents;

/** Minecraft 1.18.2's {@code ScoreComponent} ({@code new ScoreComponent("name", "objective")}; 1.19 has {@code Component.score}). */
public class LegacyScoreComponent1182 extends LegacyBaseComponent1182 {
    public LegacyScoreComponent1182(String name, String objective) {
        super(new ScoreContents(name, objective));
    }

    public String getName() {
        return ((ScoreContents) getContents()).getName();
    }

    public String getObjective() {
        return ((ScoreContents) getContents()).objective();
    }

    /** {@code ScoreComponent.getSelector()}, null when the name is not a selector. */
    public EntitySelector getSelector() {
        return ((ScoreContents) getContents()).getSelector();
    }

    @Override
    public LegacyScoreComponent1182 plainCopy() {
        return new LegacyScoreComponent1182(getName(), getObjective());
    }
}
