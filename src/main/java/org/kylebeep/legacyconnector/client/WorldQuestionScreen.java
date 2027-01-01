package org.kylebeep.legacyconnector.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FittingMultiLineTextWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.kylebeep.legacyconnector.core.WorldQuestion;
import org.kylebeep.legacyconnector.core.save.SaveVersion;

/** FML's {@code GuiConfirmation} and {@code GuiNotification} for a world with missing blocks and items: what is gone, and go on (after a backup) or not. */
public final class WorldQuestionScreen extends Screen {
    private final Component message;
    /** Null when there is nothing to choose. */
    private final Runnable open;
    private final Runnable close;
    private final boolean backup;

    private WorldQuestionScreen(Component title, Component message, boolean backup, Runnable open, Runnable close) {
        super(title);
        this.message = message;
        this.backup = backup;
        this.open = open;
        this.close = close;
    }

    public static void ask(WorldQuestion question, LevelStorageSource.LevelStorageAccess world, Runnable open, Runnable close) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean backup = question.backs();
        Runnable confirmed = () -> {
            if (question.next() != null) ask(question.next(), world, open, close);
            else if (!backup || backup(world)) {
                Component closed = SaveVersion.agreed();
                if (closed == null) open.run();
                else minecraft.setScreen(new WorldQuestionScreen(Component.translatableWithFallback("legacyconnector.save.failed.title", "This world cannot be opened"), closed, false, null, close));
            } else minecraft.setScreen(new WorldQuestionScreen(Component.translatable("selectWorld.edit.backupFailed"),
                    Component.translatableWithFallback("legacyconnector.missing.nobackup", "The world stays closed, nothing in it was changed."), false, null, close));
        };
        WorldQuestion.Answer answer = question.preset();
        if (answer == WorldQuestion.Answer.CONFIRM) confirmed.run();
        else if (answer == WorldQuestion.Answer.CANCEL) close.run();
        else minecraft.setScreen(new WorldQuestionScreen(question.title(), question.message(backup), backup && question.next() == null, question.isRefusal() ? null : confirmed, close));
    }

    /** The answer was yes, and the game's method is called once more. */
    private static boolean answered;

    /**
     * Whether "Optimize World" may begin. When not, the question about it comes as the next screen; {@code again} calls the game's method after a yes,
     * {@code close} goes back to the list of worlds.
     */
    public static boolean mayOptimize(LevelStorageSource.LevelStorageAccess world, Runnable again, Runnable close) {
        if (answered) return true;
        if (world.getIconFile().isEmpty()) return true; // the lock is lost: nothing here may be touched, and the game refuses it itself
        WorldQuestion question = WorldQuestion.unopened(SaveVersion.optimizing(world.getLevelDirectory().path()));
        if (question == null) return true;
        // the caller shows what the method returns, so not before that
        Minecraft.getInstance().tell(() -> ask(question, world, () -> {
            answered = true;
            try {
                again.run();
            } finally {
                answered = false;
            }
        }, close));
        return false;
    }

    private static boolean backup(LevelStorageSource.LevelStorageAccess world) {
        try {
            return EditWorldScreen.makeBackupAndShowToast(world);
        } catch (RuntimeException e) { // the backups folder could not be made
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/MissingMappings").error("The world backup couldn't be created", e);
            return false;
        }
    }

    @Override
    protected void init() {
        int wide = Math.min(400, width - 40);
        addRenderableWidget(new FittingMultiLineTextWidget((width - wide) / 2, 32, wide, height - 76, message, font));
        int y = height - 32;
        if (open == null) {
            addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> close.run()).bounds(width / 2 - 100, y, 200, 20).build());
            return;
        }
        addRenderableWidget(Button.builder(backup ? Component.translatableWithFallback("legacyconnector.missing.confirm", "Back up and continue") : CommonComponents.GUI_CONTINUE,
                b -> open.run()).bounds(width / 2 - 154, y, 150, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> close.run()).bounds(width / 2 + 4, y, 150, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        graphics.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        close.run();
    }

    @Override
    public Component getNarrationMessage() {
        return CommonComponents.joinForNarration(super.getNarrationMessage(), message);
    }
}
