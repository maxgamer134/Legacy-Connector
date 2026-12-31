package legacyconnector.vb1_7_3.net.minecraft.client;

import java.io.File;

import legacyconnector.vb1_7_3.net.minecraft.client.font.TextRenderer;
import legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.Screen;
import legacyconnector.vb1_7_3.net.minecraft.client.texture.TextureManager;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import org.kylebeep.legacyconnector.vb1_7_3.MenusB173;

/**
 * Beta 1.7.3 {@code Minecraft}: the static directory helpers and one instance ({@code ModLoader.getMinecraftInstance()}). A ModLoader mod
 * ran on one world, the client's; here its code runs on the server's and the client's level, so {@link #world} is the legacy view of the
 * level of the callback being run (IndustrialCraft 2 decides by {@code mc.theWorld.isRemote} whether it simulates). GUIs find the texture
 * manager and the font here and open screens with {@link #setScreen}; the player, renderer and settings fields are synthesized for now.
 */
public class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();
    private static final ThreadLocal<Minecraft> SCOPED=new ThreadLocal<>();
    /**
     * What a mod reading the private instance field by reflection ({@code Minecraft.class.getDeclaredField("a").get(null)}) gets: the
     * instance of the hook running on the reading thread, else the base instance. Reflective reads go to {@link #mcc$get$mcc$reflect$INSTANCE}
     * ({@code ReflectionCompat.get} prefers an accessor), so a hook scoped on the server thread never shows through to the client's screens.
     */
    private static final Minecraft mcc$reflect$INSTANCE=INSTANCE;
    public static Minecraft mcc$get$mcc$reflect$INSTANCE(){return mcc$instance();}
    public static void mcc$scope(Minecraft minecraft,Runnable callback){
        Minecraft previous=SCOPED.get();SCOPED.set(minecraft);
        try{callback.run();}finally{if(previous==null)SCOPED.remove();else SCOPED.set(previous);}
    }

    /**
     * Beta's {@code theWorld}, a virtual field ({@link #mcc$get$world}). Beta ran every mod on one thread and one world. Here the shared
     * instance ({@code ModLoader.getMinecraftInstance()}, cached by mods) is used by the client's render thread and the server's threads at
     * once, so it keeps one world per side: what the server thread set for a block callback never shows through to a client screen, and
     * the reverse. A per-call instance (a hook's, a screen's) is used on one thread and keeps one world. Inside a {@link #mcc$scope}, the
     * shared instance answers for the scoped one, as {@link #mcc$get$player} does.
     */
    private World mcc$world;
    private volatile World mcc$clientWorld, mcc$serverWorld;
    static {
        // mods keep the shared instance for good, and with it the last world a callback ran on
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(()->{
            INSTANCE.mcc$serverWorld=null;
            INSTANCE.cameraEntity=null;
        });
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(()->{
            INSTANCE.mcc$clientWorld=null;
            INSTANCE.clientCamera=null;
        });
    }
    /** True on the client's render thread; tests substitute it ({@link #mcc$clientThreadCheck}). */
    private static volatile java.util.function.BooleanSupplier CLIENT_THREAD=Minecraft::mcc$renderThread;
    private static boolean mcc$renderThread(){
        var dist=net.neoforged.fml.loading.FMLEnvironment.dist;if(dist==null||!dist.isClient())return false;
        try{var game=net.minecraft.client.Minecraft.getInstance();return game!=null&&game.isSameThread();}
        catch(RuntimeException|LinkageError error){return false;}
    }
    /** For tests: which threads count as the client's render thread (null restores the real check). */
    public static void mcc$clientThreadCheck(java.util.function.BooleanSupplier check){CLIENT_THREAD=check==null?Minecraft::mcc$renderThread:check;}
    private static Minecraft mcc$active(Minecraft minecraft){Minecraft scoped=SCOPED.get();return scoped==null?minecraft:scoped;}
    public static World mcc$get$world(Minecraft minecraft){
        Minecraft active=mcc$active(minecraft);
        if(active!=INSTANCE)return active.mcc$world;
        if(!CLIENT_THREAD.getAsBoolean())return active.mcc$serverWorld;
        World world=active.mcc$clientWorld;
        return world!=null?world:mcc$clientLevel();
    }
    /**
     * On the client, Beta's theWorld was always the client's world: until a hook sets one, the client's current level answers. The lookup
     * lives in a client-only class (typed as a plain Level here), so this class still verifies on a dedicated server.
     */
    private static World mcc$clientLevel(){
        try{var level=org.kylebeep.legacyconnector.vb1_7_3.client.ClientLevelB173.current();return level==null?null:World.mcc$wrap(level);}
        catch(RuntimeException|LinkageError error){return null;}
    }
    public static void mcc$set$world(Minecraft minecraft,World world){
        Minecraft active=mcc$active(minecraft);
        if(active!=INSTANCE)active.mcc$world=world;
        else if(CLIENT_THREAD.getAsBoolean())active.mcc$clientWorld=world;
        else active.mcc$serverWorld=world;
    }
    /** Reflective reads of {@code theWorld} by its Beta name go through the same per-thread accessor. */
    private World mcc$reflect$world;
    public static World mcc$get$mcc$reflect$world(Minecraft minecraft){return mcc$get$world(minecraft);}
    public static void mcc$set$mcc$reflect$world(Minecraft minecraft,World world){mcc$set$world(minecraft,world);}
    /** Beta single player ran the server in-process: a client world is remote only when it is not the integrated server's. */
    public boolean isWorldRemote(){World world=mcc$get$world(this);return world!=null&&world.isRemote;}
    public legacyconnector.vb1_7_3.net.minecraft.client.util.Session session=legacyconnector.vb1_7_3.net.minecraft.client.util.Session.mcc$current();
    private legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity explicitPlayer;
    private record Context(World world,legacyconnector.vb1_7_3.net.minecraft.entity.Entity focus){}
    private static final ThreadLocal<Context> CONTEXT = new org.kylebeep.legacyconnector.core.WorldLocal<>(null, true);
    private static final ThreadLocal<legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity> PLAYER_OVERRIDE = new org.kylebeep.legacyconnector.core.WorldLocal<>(null, true);
    public legacyconnector.vb1_7_3.net.minecraft.client.gui.hud.InGameHud inGameHud=new legacyconnector.vb1_7_3.net.minecraft.client.gui.hud.InGameHud();
    public legacyconnector.vb1_7_3.net.minecraft.client.option.GameOptions options=new legacyconnector.vb1_7_3.net.minecraft.client.option.GameOptions();
    public InteractionManager interactionManager = new InteractionManager(this);
    public boolean focused;
    /** Beta's clock; a mod that puts its own here changes the game's speed ({@code TimerB173}). */
    private legacyconnector.vb1_7_3.net.minecraft.client.util.Timer timer=new legacyconnector.vb1_7_3.net.minecraft.client.util.Timer(20.0F);
    public legacyconnector.vb1_7_3.net.minecraft.client.gui.hud.toast.AchievementToast toast=new legacyconnector.vb1_7_3.net.minecraft.client.gui.hud.toast.AchievementToast(this);
    public legacyconnector.vb1_7_3.net.minecraft.stat.PlayerStats stats=new legacyconnector.vb1_7_3.net.minecraft.stat.PlayerStats();
    // Preserve the legacy ThreadLocal field descriptors while using generation-aware writes internally.
    private static <T> org.kylebeep.legacyconnector.core.WorldLocal<T> mcc$slot(ThreadLocal<T> local){
        return (org.kylebeep.legacyconnector.core.WorldLocal<T>)local;
    }
    public static final class ContextScope implements AutoCloseable {
        private final long contextGeneration=mcc$slot(CONTEXT).generation(),playerGeneration=mcc$slot(PLAYER_OVERRIDE).generation();
        private void restore(){
            mcc$slot(CONTEXT).setIfCurrent(contextGeneration,previous);
            mcc$slot(PLAYER_OVERRIDE).setIfCurrent(playerGeneration,override);
        }
        private final Context previous;private final legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity override;
        private final org.kylebeep.legacyconnector.vb1_7_3.HookActorStateB173.Scope actor;
        private ContextScope(World world,legacyconnector.vb1_7_3.net.minecraft.entity.Entity focus){
            previous=CONTEXT.get();override=PLAYER_OVERRIDE.get();World previousWorld=mcc$get$world(mcc$instance());
            mcc$slot(CONTEXT).setIfCurrent(contextGeneration,new Context(world,focus));
            if(world!=null&&contextGeneration==mcc$slot(CONTEXT).generation())mcc$set$world(mcc$instance(),world);
            mcc$slot(PLAYER_OVERRIDE).setIfCurrent(playerGeneration,null);
            try{actor=org.kylebeep.legacyconnector.vb1_7_3.HookActorStateB173.forContext(world,focus);}
            catch(RuntimeException|Error error){
                if(contextGeneration==mcc$slot(CONTEXT).generation())mcc$set$world(mcc$instance(),previousWorld);
                restore();throw error;
            }
        }
        @Override public void close(){try{actor.close();}finally{restore();}}
    }
    public static ContextScope mcc$context(World world,legacyconnector.vb1_7_3.net.minecraft.entity.Entity focus){return new ContextScope(world,focus);}
    /** Existing callback actor only: directory lookup must never refresh a player view midway through a callback. */
    public static legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity mcc$currentPlayerContext(){
        Context context=CONTEXT.get();
        if(context!=null&&context.focus instanceof legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity player)return player;
        var overridden=PLAYER_OVERRIDE.get();if(overridden!=null)return overridden;
        Minecraft active=SCOPED.get();return active==null?null:active.explicitPlayer;
    }
    /** Phantom field accessor: cached Minecraft references resolve the actor of this callback, rather than another world's player. */
    public static legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity mcc$get$player(Minecraft minecraft){
        return org.kylebeep.legacyconnector.vb1_7_3.PlayerClassOverridesB173.present(mcc$basePlayer(minecraft));
    }
    private static legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity mcc$basePlayer(Minecraft minecraft){
        Minecraft active=SCOPED.get()==null?minecraft:SCOPED.get();
        if(active.explicitPlayer!=null)return active.explicitPlayer;
        var overridden=PLAYER_OVERRIDE.get();if(overridden!=null)return overridden;
        var actor=MenusB173.currentActor();
        if(actor!=null)return (legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity)org.kylebeep.legacyconnector.vb1_7_3.EntityViewsB173.wrap(actor);
        Context context=CONTEXT.get();World world=context==null?mcc$get$world(active):context.world;
        if(world!=null&&world.mcc$level()!=null&&!world.isRemote){
            if(context!=null&&context.focus instanceof legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity player)return player;
            net.minecraft.world.entity.player.Player closest=mcc$contextPlayer(world.mcc$level().players(),
                    ()->world.mcc$level() instanceof net.minecraft.server.level.ServerLevel level
                            ?mcc$connected(level.getServer()):java.util.List.of(),
                    player->player.level()==world.mcc$level(),
                    player->context==null||context.focus==null?0:player.distanceToSqr(context.focus.x,context.focus.y,context.focus.z));
            return closest==null?null:(legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity)org.kylebeep.legacyconnector.vb1_7_3.EntityViewsB173.wrap(closest);
        }
        var local=MenusB173.localPlayer();return local==null?null:(legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity)org.kylebeep.legacyconnector.vb1_7_3.EntityViewsB173.wrap(local);
    }
    /** The connected players; none while the server has no player list yet. */
    private static java.util.List<net.minecraft.server.level.ServerPlayer> mcc$connected(net.minecraft.server.MinecraftServer server){
        var list=server==null?null:server.getPlayerList();return list==null?java.util.List.of():list.getPlayers();
    }
    /** Beta keeps Minecraft.player during the death screen, after level membership ends. */
    static <P> P mcc$contextPlayer(Iterable<? extends P> levelPlayers,
            java.util.function.Supplier<? extends Iterable<? extends P>> registeredPlayers,
            java.util.function.Predicate<? super P> sameLevel,java.util.function.ToDoubleFunction<? super P> distance){
        P closest=null;double best=Double.POSITIVE_INFINITY;
        for(P player:levelPlayers)if(sameLevel.test(player)){double value=distance.applyAsDouble(player);if(value<best){best=value;closest=player;}}
        if(closest!=null)return closest;
        // The server's connected-player registry retains the real death-screen actor.
        // Do not cache it beyond logout or borrow an actor from another dimension.
        for(P player:registeredPlayers.get())if(sameLevel.test(player)){double value=distance.applyAsDouble(player);if(value<best){best=value;closest=player;}}
        return closest;
    }
    /** Beta's {@code renderViewEntity}: the entity the camera follows, the player unless a mod set another. */
    public static legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity mcc$get$camera(Minecraft minecraft){
        Minecraft active=mcc$active(minecraft);
        var camera=active!=INSTANCE?active.cameraEntity:CLIENT_THREAD.getAsBoolean()?active.clientCamera:active.cameraEntity;
        return camera!=null?camera:mcc$get$player(minecraft);
    }
    public static void mcc$set$camera(Minecraft minecraft,legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity camera){
        Minecraft active=mcc$active(minecraft);
        if(active==INSTANCE&&CLIENT_THREAD.getAsBoolean())active.clientCamera=camera;else active.cameraEntity=camera;
    }
    /** The camera entity a mod set; on the shared instance, the server threads' (the client's render thread keeps {@link #clientCamera}). */
    private volatile legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity cameraEntity,clientCamera;
    /** Beta's {@code objectMouseOver}: what the player's crosshair points at (blocks within the survival reach; null for nothing). */
    public static legacyconnector.vb1_7_3.net.minecraft.util.hit.HitResult mcc$get$crosshairTarget(Minecraft minecraft){
        var player=mcc$get$player(minecraft);
        return player==null||player.world==null?null:player.raycast(5.0,1.0F);
    }
    /** Beta's {@code running}: false once the game was asked to stop. */
    public volatile boolean running=true;
    public java.awt.Canvas canvas;
    public legacyconnector.vb1_7_3.net.minecraft.client.render.WorldRenderer worldRenderer=legacyconnector.vb1_7_3.net.minecraft.client.render.WorldRenderer.mcc$instance();
    public legacyconnector.vb1_7_3.net.minecraft.client.resource.pack.TexturePacks texturePacks=new legacyconnector.vb1_7_3.net.minecraft.client.resource.pack.TexturePacks();
    public static void mcc$set$player(Minecraft minecraft,legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity player){
        Minecraft active=SCOPED.get()==null?minecraft:SCOPED.get();
        if(active!=INSTANCE)active.explicitPlayer=player;else if(player==null)PLAYER_OVERRIDE.remove();else PLAYER_OVERRIDE.set(player);
    }
    public int displayWidth = 854;
    public int displayHeight = 480;
    public volatile boolean paused;
    public TextureManager textureManager = TextureManager.mcc$instance();
    public legacyconnector.vb1_7_3.net.minecraft.client.particle.ParticleManager particleManager=new legacyconnector.vb1_7_3.net.minecraft.client.particle.ParticleManager();
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            var particles = mcc$instance().particleManager;
            if (particles != null) particles.setWorld(null);
        });
    }
    public TextRenderer textRenderer = TextRenderer.mcc$instance();
    public legacyconnector.vb1_7_3.net.minecraft.client.sound.SoundManager soundManager = new legacyconnector.vb1_7_3.net.minecraft.client.sound.SoundManager();
    /** The legacy screen shown, if any. */
    public Screen currentScreen;

    protected Minecraft() {}

    /**
     * Beta's {@code Minecraft.changeWorld(World, String, EntityPlayer)}: a mod that makes the player an instance of its own subclass of the
     * client player (a different gravity, a suit) hands it over here. The subclass's overrides then run for the player of this callback; a
     * plain client player puts the native behaviour back.
     */
    public void setWorld(World world,String message,legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity player){
        org.kylebeep.legacyconnector.vb1_7_3.PlayerClassOverridesB173.hand(player);
    }

    /** Beta's {@code changeWorld1(World)} / {@code changeWorld(World, String)}: the client switches to another world view. */
    public void setWorld(World world){if(world!=null)mcc$set$world(this,world);}
    public void setWorld(World world,String message){setWorld(world);}

    /** Beta's {@code usePortal()}: the player goes through a portal, between the overworld and the Nether (the Nether's dimension id is -1). */
    public void changeDimension(){
        var player=mcc$get$player(this);
        if(player!=null)org.kylebeep.legacyconnector.vb1_7_3.DimensionsB173.usePortal(player.dimensionId==-1?0:-1);
    }
    /** Beta's {@code setIngameFocus()}: closes any screen and gives the mouse back to the game. */
    public void lockMouse(){setScreen(null);}
    /** Beta's {@code setIngameNotInFocus()}: the mouse is free, as while a screen is open. */
    public void unlockMouse(){MenusB173.unlockMouse();}

    /** The one instance mods keep ({@code ModLoader.getMinecraftInstance()} in a constructor), whichever a hook is scoped to. */
    public static Minecraft mcc$shared() { return INSTANCE; }

    public static Minecraft mcc$instance() {
        Minecraft scoped=SCOPED.get();return scoped==null?INSTANCE:scoped;
    }

    /**
     * The world legacy code is about to run on (set before a block callback or a mod's tick). The acting entity of the current context
     * stays when the world is the same: a block callback inside a player's action (placing a block) still sees that player as
     * {@code thePlayer}, as Beta's single player did.
     */
    public static void mcc$use(World world) {
        if (world != null){Context current=CONTEXT.get();mcc$set$world(mcc$instance(),world);CONTEXT.set(new Context(world,current!=null&&current.world==world?current.focus:null));}
    }
    public static void mcc$use(World world,legacyconnector.vb1_7_3.net.minecraft.entity.Entity focus){
        if(world!=null){mcc$set$world(mcc$instance(),world);CONTEXT.set(new Context(world,focus));}
    }

    /**
     * Beta's smooth-lighting switch. A mod's world renderer is captured into the native chunk mesh, which applies the player's smooth
     * lighting and ambient occlusion itself; baking the mod's own on top would darken twice, so mods draw flat-lit as they did with it off.
     */
    /** Beta's F3 profiler switch: renderers that draw debug output with it on draw none. */
    public static boolean isDebugProfilerEnabled() {
        return false;
    }

    public static boolean isAmbientOcclusionEnabled() {
        return false;
    }

    /** Beta's {@code getSendQueue}: the client's connection to the server, which carries a mod's registered packets. */
    public legacyconnector.vb1_7_3.net.minecraft.client.network.ClientNetworkHandler getNetworkHandler() {
        return legacyconnector.vb1_7_3.net.minecraft.client.network.ClientNetworkHandler.mcc$instance();
    }

    /** MCP {@code displayGuiScreen}: shows a legacy screen on the client (null closes it). */
    /** Beta's {@code isMultiplayerWorld}: the loaded world is a client view of a remote server. */
    public void setScreen(Screen screen) {
        MenusB173.setScreen(screen);
    }

    /** MCP {@code getMinecraftDir()}: the game directory. */
    public static File getRunDirectory() {
        return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile();
    }

    /** MCP {@code getAppDir(String)}: resolve the old minecraft prefix within the active instance. */
    public static File getApplicationDirectory(String name) {
        String path=name.replace('\\','/');
        if(path.equals("minecraft")||path.equals(".minecraft"))return getRunDirectory();
        if(path.startsWith("minecraft/"))path=path.substring("minecraft/".length());
        else if(path.startsWith(".minecraft/"))path=path.substring(".minecraft/".length());
        return getRunDirectory().toPath().resolve(path).normalize().toFile();
    }
    public void loadResource(String name,File file){
        String path=name.replace('\\','/');int slash=path.indexOf('/');if(slash<0)return;
        String kind=path.substring(0,slash),entry=path.substring(slash+1);
        switch(kind){case "sound","newsound"->soundManager.loadSound(entry,file);case "streaming"->soundManager.loadStreaming(entry,file);case "music","newmusic"->soundManager.loadMusic(entry,file);default->{}}
    }
}
