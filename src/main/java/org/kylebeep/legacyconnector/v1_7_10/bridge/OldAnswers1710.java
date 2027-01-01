package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import org.kylebeep.legacyconnector.core.commands.OldAnswers;

/** {@link OldAnswers} of 1.7.10. */
final class OldAnswers1710 extends OldAnswers<IChatComponent> {
    private static final Map<String, Old> OWN = new HashMap<>();

    static {
        key(OWN, "kill.success.single", "kill.success");
        OWN.put("argument.entity.notfound.player", new Old("commands.generic.player.notFound"));
    }

    private static final Set<String> USAGE = Set.of("setblock", "give", "clear", "kill", "tp", "time", "weather", "gamemode", "gamerule", "difficulty", "enchant",
            "effect", "summon", "xp", "spawnpoint", "setworldspawn", "playsound");
    private static final Set<String> OUT_OF_WORLD = Set.of("setblock", "summon");

    /** The answers of this line, as the mod wrote it. */
    OldAnswers1710(String line) {
        super(line);
    }

    @Override
    protected Map<String, Old> own() {
        return OWN;
    }

    @Override
    protected Set<String> withUsage() {
        return USAGE;
    }

    @Override
    protected Set<String> outOfWorld() {
        return OUT_OF_WORLD;
    }

    @Override
    protected IChatComponent text(String key, boolean failed, Object... arguments) {
        var text = new ChatComponentTranslation(key, arguments);
        if (failed) text.getChatStyle().setColor(EnumChatFormatting.RED);
        return text;
    }

    @Override
    protected IChatComponent asItIs(Component message) {
        return IChatComponent.mcc$fromModern(message);
    }

    /** Players and sounds were names, only items and effects texts. */
    @Override
    protected Object argument(String key, Component argument) {
        return argument.getContents() instanceof PlainTextContents ? argument.getString() : IChatComponent.mcc$fromModern(argument);
    }

    /** The level of one that has a single level was named too. */
    @Override
    protected String enchantment(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment, int level) {
        return enchantment.value().description().getString() + " " + Component.translatable("enchantment.level." + level).getString();
    }

    @Override
    protected int effect(String word) {
        return word.matches("\\d{1,3}") ? Integer.parseInt(word) : -1;
    }
}
