package org.kylebeep.legacyconnector.v1_16_5.client;

import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Minecraft 1.16's {@code NarratorChatListener} (the narrator; 1.19: {@link GameNarrator}, owned by the game). Forward stage A1 renames the class
 * here; {@code INSTANCE} and {@code NO_TITLE} keep their names and the calls reach the game's narrator.
 */
public class NarratorChatListener1165 {
    public static final Component NO_TITLE = GameNarrator.NO_TITLE;
    public static final NarratorChatListener1165 INSTANCE = new NarratorChatListener1165();

    public void sayNow(String text) {
        GameNarrator narrator = Minecraft.getInstance().getNarrator();
        if (narrator != null) narrator.saySystemNow(text);
    }

    /** 1.17's and 1.18's form for a component: its text. */
    public void sayNow(Component text) {
        sayNow(text.getString());
    }

    public void clear() {
        GameNarrator narrator = Minecraft.getInstance().getNarrator();
        if (narrator != null) narrator.clear();
    }

    /**
     * 1.16's {@code handle(type, message, sender)}: chat as chat, system messages as system messages, the action bar only when the narrator reads
     * everything (as 1.16 decided by the narrator setting).
     */
    public void handle(org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182 type, Component message, java.util.UUID sender) {
        GameNarrator narrator = Minecraft.getInstance().getNarrator();
        if (narrator == null || type == null || message == null) return;
        switch (type) {
            case CHAT -> narrator.sayChat(message);
            case SYSTEM -> narrator.narrateNotInterruptingMessage(message);
            case GAME_INFO -> {
                if (Minecraft.getInstance().options.narrator().get() == net.minecraft.client.NarratorStatus.ALL) narrator.narrateNotInterruptingMessage(message);
            }
        }
    }

    public boolean isActive() {
        GameNarrator narrator = Minecraft.getInstance().getNarrator();
        return narrator != null && narrator.isActive();
    }

    private static volatile java.lang.reflect.Field textToSpeech;

    /**
     * 1.16-1.18's field {@code narrator} (the platform text-to-speech, widened by mods that speak their own text): the game narrator's, which 1.19
     * moved into {@link GameNarrator}; {@code Narrator.EMPTY} before the game has one (forward/1.20.1/mc-calls.tsv, {@code $get$narrator}).
     */
    public static com.mojang.text2speech.Narrator narrator(NarratorChatListener1165 self) {
        Minecraft mc = Minecraft.getInstance();
        GameNarrator game = mc == null ? null : mc.getNarrator();
        if (game == null) return com.mojang.text2speech.Narrator.EMPTY;
        try {
            java.lang.reflect.Field f = textToSpeech;
            if (f == null) {
                f = GameNarrator.class.getDeclaredField("narrator");
                f.setAccessible(true);
                textToSpeech = f;
            }
            Object value = f.get(game);
            return value instanceof com.mojang.text2speech.Narrator n ? n : com.mojang.text2speech.Narrator.EMPTY;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return com.mojang.text2speech.Narrator.EMPTY;
        }
    }
}
