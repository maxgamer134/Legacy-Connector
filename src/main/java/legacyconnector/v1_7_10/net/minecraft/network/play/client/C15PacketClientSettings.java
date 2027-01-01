package legacyconnector.v1_7_10.net.minecraft.network.play.client;

import java.io.IOException;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;

/** The client's settings a server knows: language, view distance, chat, cape. */
public class C15PacketClientSettings extends Packet {
    private String lang;
    private int view;
    private EntityPlayer.EnumChatVisibility chatVisibility;
    private boolean enableColors;
    private EnumDifficulty difficulty;
    private boolean showCape;

    public C15PacketClientSettings() {
    }

    public C15PacketClientSettings(String language, int view, EntityPlayer.EnumChatVisibility chat, boolean colours, EnumDifficulty difficulty, boolean cape) {
        this.lang = language;
        this.view = view;
        this.chatVisibility = chat;
        this.enableColors = colours;
        this.difficulty = difficulty;
        this.showCape = cape;
    }

    @Override
    public void readPacketData(PacketBuffer data) throws IOException {
        lang = data.readStringFromBuffer(7);
        view = data.readByte();
        chatVisibility = EntityPlayer.EnumChatVisibility.getEnumChatVisibility(data.readByte());
        enableColors = data.readBoolean();
        difficulty = EnumDifficulty.getDifficultyEnum(data.readByte());
        showCape = data.readBoolean();
    }

    @Override
    public void writePacketData(PacketBuffer data) throws IOException {
        data.writeStringToBuffer(lang);
        data.writeByte(view);
        data.writeByte(chatVisibility.getChatVisibility());
        data.writeBoolean(enableColors);
        data.writeByte(difficulty.getDifficultyId());
        data.writeBoolean(showCape);
    }

    /** The language. */
    public String getLang() {
        return lang;
    }

    /** The view distance. */
    public int getView() {
        return view;
    }

    public EntityPlayer.EnumChatVisibility getChatVisibility() {
        return chatVisibility;
    }

    /** Whether the chat has colours. */
    public boolean isColorsEnabled() {
        return enableColors;
    }

    public EnumDifficulty getDifficulty() {
        return difficulty;
    }

    /** Whether the cape is shown. */
    public boolean isShowCape() {
        return showCape;
    }

    /** Goes out as the game's own settings with this one's language, view distance and chat. */
    @Override
    public void mcc$sendToServer() {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientNetwork1710.settings(lang, view, chatVisibility.getChatVisibility(), enableColors);
    }
}
