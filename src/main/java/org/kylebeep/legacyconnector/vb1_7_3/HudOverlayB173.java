package org.kylebeep.legacyconnector.vb1_7_3;

import java.util.function.Consumer;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.core.network.*;

/** Actor-owned original record text uses the native timed, tinted overlay without replaying audio. */
public final class HudOverlayB173 {
    private static final String FAMILY="b1.7.3-overlay";
    private static final int MAX_BYTES=16384;
    private static volatile Consumer<String> client;
    private HudOverlayB173(){}
    /** What an achievement box shows. {@code inventoryHint}: the game's own "open your inventory" hint, whose text the client has with its key. */
    public record Achievement(boolean tutorial,boolean inventoryHint,String name,String description,net.minecraft.resources.Identifier icon){}
    private static volatile Runnable clearChat;
    private static volatile Consumer<Achievement> achievements;
    /** How often a hint that is set again every tick is sent to a remote player; the client keeps it for half a second. */
    private static final long HINT_INTERVAL_MS=250;
    private record Hint(Achievement achievement,long at){}
    private static final java.util.Map<ServerPlayer,Hint> HINTS=new java.util.WeakHashMap<>();
    public static void installClient(Consumer<String> sink){client=sink;}
    public static void installChat(Runnable clear){clearChat=clear;}
    public static void installAchievements(Consumer<Achievement> sink){achievements=sink;}
    public static void install(){LegacyNetwork.registerReceiver(FAMILY,(payload,context)->{
        if(!context.flow().isClientbound())return;
        if(payload.discriminator()==1){context.enqueueWork(()->{var clear=clearChat;if(clear!=null)clear.run();});return;}
        if(payload.discriminator()==2){
            var shown=decodeAchievement(payload.data());
            if(shown!=null)context.enqueueWork(()->{var sink=achievements;if(sink!=null)sink.accept(shown);});
            return;
        }
        if(payload.discriminator()!=0)return;
        String text=decode(payload.data());if(text==null)return;
        context.enqueueWork(()->{var sink=client;if(sink!=null)sink.accept(text);});
    });}
    static String text(String name){return "Now playing: "+name;}
    static byte[] encode(String text){byte[] bytes=text.getBytes(StandardCharsets.UTF_8);return bytes.length<=MAX_BYTES?bytes:null;}
    static String decode(byte[] bytes){return bytes.length<=MAX_BYTES?new String(bytes,StandardCharsets.UTF_8):null;}
    static void dispatch(Player actor,boolean clientSide,String text,Consumer<ServerPlayer> remote,Consumer<String> local){
        if(actor instanceof ServerPlayer server)remote.accept(server);
        else if(actor!=null&&clientSide)local.accept(text);
    }
    public static void record(String name){
        String text=text(name);byte[] bytes=encode(text);if(bytes==null)return;
        var actor=MenusB173.currentActor();
        var view=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$currentPlayerContext();
        Player player=actor!=null?actor:view!=null&&view.mcc$modern instanceof Player p?p:null;
        dispatch(player,view!=null&&view.world!=null&&view.world.isRemote,text,
                server->send(server,"record",0,bytes),value->{var sink=client;if(sink!=null)sink.accept(value);});
    }
    /** To the screen of the player {@code Minecraft.player} is for this callback, as {@code InGameHud.addChatMessage} picks its one. */
    private static void toPlayer(legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity view,String channel,int discriminator,byte[] bytes,Runnable local){
        if(view==null||!(view.mcc$modern instanceof Player player))return;
        dispatch(player,player.level().isClientSide(),"",server->send(server,channel,discriminator,bytes),ignored->local.run());
    }
    private static legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity player(){
        return legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$get$player(legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$instance());
    }
    private static void send(ServerPlayer server,String channel,int discriminator,byte[] bytes){
        if(server.connection!=null&&server.connection.hasChannel(LegacyPayload.TYPE))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(server,new LegacyPayload(FAMILY,channel,discriminator,bytes));
    }
    /** Beta's {@code clearChatMessages} on the actor's own screen; before what the same callback says next, which goes the same way. */
    public static void clearChat(){
        toPlayer(player(),"chat",1,new byte[0],()->{var clear=clearChat;if(clear!=null)clear.run();});
    }
    /** The achievement box of the actor's screen: got, or a hint how to get it. */
    public static void achievement(legacyconnector.vb1_7_3.net.minecraft.achievement.Achievement achievement,boolean tutorial){
        if(achievement==null)return;
        net.minecraft.resources.Identifier icon=null;
        if(achievement.icon!=null){
            var stack=StacksB173.toModern(achievement.icon);
            if(!stack.isEmpty())icon=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        }
        var shown=new Achievement(tutorial,achievement==legacyconnector.vb1_7_3.net.minecraft.achievement.Achievements.OPEN_INVENTORY,
                achievement.mcc$title!=null?achievement.mcc$title:
                        legacyconnector.vb1_7_3.net.minecraft.client.resource.language.TranslationStorage.getInstance().get(achievement.stringId),String.valueOf(achievement.getTranslatedDescription()),icon);
        byte[] bytes=encodeAchievement(shown);if(bytes==null)return;
        var view=player();
        if(tutorial&&view!=null&&view.mcc$modern instanceof ServerPlayer server&&!hintDue(server,shown,System.currentTimeMillis()))return;
        toPlayer(view,"achievement",2,bytes,()->{var sink=achievements;if(sink!=null)sink.accept(shown);});
    }
    static synchronized boolean hintDue(ServerPlayer player,Achievement shown,long now){
        var last=HINTS.get(player);
        if(last!=null&&last.achievement.equals(shown)&&now-last.at<HINT_INTERVAL_MS&&now>=last.at)return false;
        HINTS.put(player,new Hint(shown,now));return true;
    }
    static byte[] encodeAchievement(Achievement shown){
        var bytes=new java.io.ByteArrayOutputStream();
        try(var out=new java.io.DataOutputStream(bytes)){
            out.writeBoolean(shown.tutorial);out.writeBoolean(shown.inventoryHint);out.writeUTF(shown.name);out.writeUTF(shown.description);
            out.writeUTF(shown.icon==null?"":shown.icon.toString());
        }catch(java.io.IOException tooLong){return null;}
        return bytes.size()<=MAX_BYTES?bytes.toByteArray():null;
    }
    static Achievement decodeAchievement(byte[] bytes){
        if(bytes.length>MAX_BYTES)return null;
        try(var in=new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes))){
            boolean tutorial=in.readBoolean(),hint=in.readBoolean();String name=in.readUTF(),description=in.readUTF(),icon=in.readUTF();
            return new Achievement(tutorial,hint,name,description,icon.isEmpty()?null:net.minecraft.resources.Identifier.tryParse(icon));
        }catch(java.io.IOException broken){return null;}
    }
}
