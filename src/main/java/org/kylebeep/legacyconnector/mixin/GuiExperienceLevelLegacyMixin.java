package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.20.1 {@code Gui.renderExperienceBar} drew the bar and then the level's number; 1.21.1 draws the number in {@code renderExperienceLevel}. Hooks at
 * the old read of the level and at the old end run in these two methods, around the number and only when the bar shows (S rows of mixin-targets.tsv).
 */
@Mixin(value = Gui.class, priority = 100)
public abstract class GuiExperienceLevelLegacyMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private boolean isExperienceBarVisible() {
        throw new AssertionError();
    }

    @Unique
    private GuiGraphicsExtractor legacyconnector$graphics;
    @Unique
    private Runnable legacyconnector$number;
    /** The level the hooks answered, while {@link #legacyconnector$number} is set. */
    @Unique
    private int legacyconnector$level;

    @WrapMethod(method = "renderExperienceLevel")
    private void legacyconnector$aroundTheNumber(GuiGraphicsExtractor graphics, DeltaTracker delta, Operation<Void> original) {
        if (this.minecraft.player == null || !this.isExperienceBarVisible()) {
            original.call(graphics, delta);
            return;
        }
        this.legacyconnector$graphics = graphics;
        this.legacyconnector$number = () -> original.call(graphics, delta);
        this.legacyconnector$level = legacyconnector$playerLevel();
        try {
            this.lc$experienceLevel(Gui1192.pose(graphics), graphics.guiWidth() / 2 - 91);
        } finally {
            this.legacyconnector$graphics = null;
            this.legacyconnector$number = null;
        }
    }

    /**
     * The second half of {@code renderExperienceBar(PoseStack, int)}, 1.16 to 1.19.2. The two reads of the level are the hooks' points: the first decided
     * whether a number is drawn, the second was its text.
     */
    public void lc$experienceLevel(PoseStack pose, int x) {
        int level = 0;
        if (this.minecraft.player.experienceLevel > 0) level = this.minecraft.player.experienceLevel;
        this.legacyconnector$level = level;
        this.lc$experienceLevel(this.legacyconnector$graphics, x);
    }

    /** The second half of 1.20.1's {@code renderExperienceBar(GuiGraphicsExtractor, int)}, with the same two reads. */
    public void lc$experienceLevel(GuiGraphicsExtractor graphics, int x) {
        int level = 0;
        if (this.minecraft.player.experienceLevel > 0) level = this.minecraft.player.experienceLevel;
        // what a hook of this shape left alone keeps the answer of the hooks of the other shape
        if (level != Math.max(0, legacyconnector$playerLevel())) this.legacyconnector$level = level;
        this.legacyconnector$number.run();
    }

    @Unique
    private int legacyconnector$playerLevel() {
        return this.minecraft.player.experienceLevel;
    }

    /**
     * The number 1.21.1 draws is the one the hooks answered; it draws none for 0 or less, as the old method. When they left the player's level as it is,
     * the read's own answer stays: a native mod may have changed it.
     */
    @ModifyExpressionValue(method = "renderExperienceLevel", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/LocalPlayer;experienceLevel:I", opcode = Opcodes.GETFIELD))
    private int legacyconnector$askedLevel(int level) {
        return this.legacyconnector$number == null ? level : Gui1192.shownLevel(level, this.legacyconnector$level, legacyconnector$playerLevel());
    }
}
