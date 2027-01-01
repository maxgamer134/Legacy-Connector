package legacyconnector.vb1_7_3.org.lwjgl.input;

/** LWJGL2 repeat preference; native screen input already forwards repeated key events. */
public final class Keyboard {
    private static final ThreadLocal<Boolean> REPEAT=ThreadLocal.withInitial(()->false);
    private static volatile java.util.function.IntPredicate KEYS=key->false;
    public static void mcc$keys(java.util.function.IntPredicate keys){KEYS=keys;}
    public static boolean isKeyDown(int code){
        var minecraft=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$instance();
        var player=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$get$player(minecraft);
        if(player!=null&&player.mcc$modern instanceof net.minecraft.server.level.ServerPlayer nativePlayer&&code==legacyconnector.vb1_7_3.net.minecraft.client.option.KeyBinding.mcc$get$code(minecraft.options.jumpKey))return org.kylebeep.legacyconnector.vb1_7_3.EntityFieldsB173.jumpInput(nativePlayer);
        // a server-side tick of a player (a mod's OnTickInGame for that player) reads the keys that player's client reports
        if(player!=null&&player.mcc$modern instanceof net.minecraft.server.level.ServerPlayer nativePlayer)
            return org.kylebeep.legacyconnector.vb1_7_3.KeyBindingsB173.rawHeld(nativePlayer,code);
        return KEYS.test(code);
    }
    private Keyboard(){}
    public static void enableRepeatEvents(boolean enabled){REPEAT.set(enabled);}
    public static boolean areRepeatEventsEnabled(){return REPEAT.get();}

    // ---- LWJGL2 event state: legacy screens and handlers read the key event being dispatched (the layer dispatches one event at a time)
    private static final ThreadLocal<int[]> EVENT=ThreadLocal.withInitial(()->new int[]{0,0,0});
    private static final ThreadLocal<java.util.ArrayDeque<int[]>> QUEUE=ThreadLocal.withInitial(java.util.ArrayDeque::new);
    /** LWJGL2 key name of a code ({@code null} when the code names no key), as {@code Keyboard.getKeyName}. */
    public static String getKeyName(int key){return org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.name(key);}
    public static int getKeyIndex(String name){return org.kylebeep.legacyconnector.v1_7_10.client.KeyCodes.index(name);}
    public static int getKeyCount(){return 256;}
    public static boolean isCreated(){return true;}
    public static void create(){}
    public static void destroy(){}
    public static void poll(){}
    /** Sets the event {@code getEventKey/getEventKeyState/getEventCharacter} report (what one LWJGL2 event looked like to the code handling it). */
    public static void mcc$setEvent(int key,boolean state,char character){var e=EVENT.get();e[0]=key;e[1]=state?1:0;e[2]=character;}
    /** Queues an event for {@link #next()}: a mod loop {@code while(Keyboard.next())} then reads exactly the events fed to it. */
    public static void mcc$queueEvent(int key,boolean state,char character){QUEUE.get().add(new int[]{key,state?1:0,character});}
    private static final ThreadLocal<boolean[]> POLLED=new ThreadLocal<>();
    /** Runs a mod's per-frame hook over the queued events; true when it polled ({@code HookInputB173}). What it leaves is dropped. */
    public static boolean mcc$turn(Runnable hook){
        boolean[] before=POLLED.get(),polled={false};POLLED.set(polled);
        try{hook.run();}finally{QUEUE.get().clear();if(before==null)POLLED.remove();else POLLED.set(before);}
        return polled[0];
    }
    public static boolean next(){var turn=POLLED.get();if(turn!=null)turn[0]=true;var event=QUEUE.get().poll();if(event==null)return false;System.arraycopy(event,0,EVENT.get(),0,3);return true;}
    public static int getNumKeyboardEvents(){return QUEUE.get().size();}
    public static int getEventKey(){return EVENT.get()[0];}
    public static boolean getEventKeyState(){return EVENT.get()[1]!=0;}
    public static char getEventCharacter(){return (char)EVENT.get()[2];}
    public static long getEventNanoseconds(){return System.nanoTime();}
    public static boolean isRepeatEvent(){return false;}
}
