package org.kylebeep.legacyconnector.vb1_7_3.client;

import java.util.*;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicBoolean;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.vb1_7_3.*;
import net.minecraft.nbt.*;

/** ModLoader frame callbacks use authoritative integrated-server state and replay immutable HUD commands. */
final class ModTicksClientB173 {
    private static final AtomicBoolean PENDING=new AtomicBoolean();
    /** The drawing of one turn of the hooks: {@code game} under an open window, {@code gui} (OnTickInGUI) over {@code shown}, the window it was made for. */
    private record Drawing(List<Consumer<GuiGraphics>> game,List<Consumer<GuiGraphics>> gui,Object shown){static final Drawing NONE=new Drawing(List.of(),List.of(),null);}
    /** The game hooks' part of the last turn; {@link #over} holds the rest. */
    private static volatile List<Consumer<GuiGraphics>> display=List.of();
    private static volatile Drawing over=Drawing.NONE;
    private static void show(Drawing drawing){display=drawing.game();over=drawing;}
    /** Mouse and key events since the last turn of the hooks, and whether that turn polled for them ({@link HookInputB173}). */
    private static final List<Object> INPUT=new ArrayList<>();
    private static volatile HookInputB173.Polled polled=new HookInputB173.Polled(false,false);
    /** LWJGL 2 sent a key with its character: one that types waits for it, and comes alone when there is none. */
    private static final org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeyPairing KEYS=new org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeyPairing();
    /** Whether the hook has the key that {@link #KEYS} sends, and the window must not. */
    private static boolean keyHeld;
    private static long lastTick=Long.MIN_VALUE;
    private static volatile net.minecraft.world.level.Level previous;
    private static Object remoteConnection;
    private static net.minecraft.world.level.Level remoteLevel;
    private static int remoteSession,helloTicks;
    private static boolean remoteReady;
    private static CompoundTag remoteFrame;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            previous = null;
            display = List.of();
            lastTick = Long.MIN_VALUE;
            clearRemote();
        });
    }

    private static void clearRemote() {
        remoteConnection = null;
        remoteLevel = null;
        remoteReady = false;
        remoteFrame = null;
        helloTicks = 0;
    }
    private static final class TickMinecraft extends legacyconnector.vb1_7_3.net.minecraft.client.Minecraft {}
    private record Options(int width,int height,int guiWidth,int guiHeight,int scale,boolean hide,boolean thirdPerson,
            boolean screen,boolean paused,boolean focused,int[] metrics,HookScreensB173.Window window,List<Object> input){}
    static void install(){
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiEvent.Post event)->frame(event.getGuiGraphics()));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event)->{KEYS.flush(ModTicksClientB173::typed);remoteTick();SkyTexturesB173.tick();});
        installScreens(net.neoforged.neoforge.common.NeoForge.EVENT_BUS);
        GameHookNetworkB173.installClient(new GameHookNetworkB173.Client(){
            public void ready(int session){var mc=Minecraft.getInstance();if(remoteConnection!=null&&remoteLevel!=null&&session==remoteSession&&remoteConnection==mc.getConnection()&&remoteLevel==mc.level){remoteReady=true;remoteFrame=null;}}
            public void frame(int session,CompoundTag frame){if(session==remoteSession&&remoteReady)remoteFrame=frame.copy();}
        });
    }
    static void installScreens(net.neoforged.bus.api.IEventBus bus){
        var first=net.neoforged.bus.api.EventPriority.HIGH;
        bus.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event)->{
            var drawing=over;
            if(drawing.shown()==event.getScreen()&&!drawing.gui().isEmpty())replay(event.getGuiGraphics(),drawing.gui());
        });
        bus.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Opening event)->{synchronized(INPUT){INPUT.clear();}KEYS.clear();polled=new HookInputB173.Polled(false,false);});
        bus.addListener(first,(net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre event)->{if(mouse(event.getMouseX(),event.getMouseY(),event.getButton(),true,0))event.setCanceled(true);});
        bus.addListener(first,(net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonReleased.Pre event)->{if(mouse(event.getMouseX(),event.getMouseY(),event.getButton(),false,0))event.setCanceled(true);});
        bus.addListener(first,(net.neoforged.neoforge.client.event.ScreenEvent.MouseScrolled.Pre event)->{if(mouse(event.getMouseX(),event.getMouseY(),-1,false,(int)Math.round(event.getScrollDeltaY()*120)))event.setCanceled(true);});
        bus.addListener(first,(net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre event)->{
            if(!ContentB173.hasScreenHooks())return;
            KEYS.flush(ModTicksClientB173::typed);keyHeld=polled.keys();
            KeysB173.press(KEYS,event.getKeyCode(),event.getModifiers(),ModTicksClientB173::typed);
            if(keyHeld)event.setCanceled(true);
        });
        bus.addListener(first,(net.neoforged.neoforge.client.event.ScreenEvent.CharacterTyped.Pre event)->{
            if(!ContentB173.hasScreenHooks())return;
            keyHeld=polled.keys();KEYS.character(event.getCodePoint(),ModTicksClientB173::typed);
            if(keyHeld)event.setCanceled(true);
        });
        bus.addListener(first,(net.neoforged.neoforge.client.event.ScreenEvent.KeyReleased.Pre event)->{
            if(!ContentB173.hasScreenHooks())return;
            KEYS.flush(ModTicksClientB173::typed);boolean held=polled.keys();
            input(new HookInputB173.KeyEvent(KeysB173.lwjgl(event.getKeyCode()),false,'\0',held));
            if(held)event.setCanceled(true);
        });
    }
    /** True when the hook has the event and the window must not. */
    private static boolean mouse(double x,double y,int button,boolean state,int wheel){
        if(!ContentB173.hasScreenHooks())return false;
        var window=Minecraft.getInstance().getWindow();double scale=window.getGuiScale();boolean held=polled.mouse();
        input(new HookInputB173.MouseEvent((int)(x*scale),window.getHeight()-(int)(y*scale)-1,button,state,wheel,held));return held;
    }
    private static void typed(char character,int code){input(new HookInputB173.KeyEvent(code,true,character,keyHeld));}
    private static void input(Object event){synchronized(INPUT){if(INPUT.size()>=256)INPUT.remove(0);INPUT.add(event);}}
    static List<Object> takeInput(){synchronized(INPUT){var out=List.copyOf(INPUT);INPUT.clear();return out;}}
    /** The window that is open, as the hooks' original screen is made from it. */
    private static HookScreensB173.Window window(Minecraft mc){
        var screen=mc.screen;if(screen==null)return null;
        int width=mc.getWindow().getGuiScaledWidth(),height=mc.getWindow().getGuiScaledHeight();
        legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.Screen own=screen instanceof LegacyB173PlainScreen plain?plain.legacy():screen instanceof LegacyB173Screen handled?handled.mcc$gui():null;
        return screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container
                ?new HookScreensB173.Window(screen,own,true,width,height,container.getXSize(),container.getYSize()):new HookScreensB173.Window(screen,own,false,width,height,0,0);
    }
    private static void remoteTick(){
        var mc=Minecraft.getInstance();var connection=mc.getConnection();
        if(!ContentB173.hasClientHooks()||connection==null||mc.level==null||mc.player==null||mc.getSingleplayerServer()!=null
                ||!connection.hasChannel(org.kylebeep.legacyconnector.core.network.LegacyPayload.TYPE)){
            if(remoteConnection==connection&&connection!=null&&(remoteReady||helloTicks>0))GameHookNetworkB173.stop(remoteSession);
            clearRemote();return;
        }
        if(remoteConnection!=connection||remoteLevel!=mc.level){
            if(remoteConnection==connection&&(remoteReady||helloTicks>0))GameHookNetworkB173.stop(remoteSession);
            remoteConnection=connection;remoteLevel=mc.level;remoteSession++;remoteReady=false;remoteFrame=null;helloTicks=0;
        }
        int[] metrics=new int[256];for(int i=0;i<metrics.length;i++)metrics[i]=mc.font.width(String.valueOf((char)i));
        var context=new ServerGameHooksB173.Context(mc.getWindow().getWidth(),mc.getWindow().getHeight(),mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight(),mc.options.guiScale().get(),mc.options.hideGui,!mc.options.getCameraType().isFirstPerson(),mc.screen!=null,mc.isPaused(),mc.mouseHandler.isMouseGrabbed()&&mc.isWindowActive(),metrics);
        if(remoteReady)GameHookNetworkB173.sendContext(GameHookNetworkB173.ACTIVE,remoteSession,context);
        else if(helloTicks++%20==0)GameHookNetworkB173.sendContext(GameHookNetworkB173.HELLO,remoteSession,context);
    }
    private static void frame(GuiGraphics graphics){
        if(!ContentB173.hasClientHooks()){show(Drawing.NONE);return;}
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null){show(Drawing.NONE);return;}
        // Original code sizes its own overlays from the Minecraft singleton (new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight)):
        // it must see the real window and GUI scale, not the defaults (auto scale picks a larger factor and the overlay comes out smaller).
        var singleton=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$instance();
        singleton.displayWidth=mc.getWindow().getWidth();singleton.displayHeight=mc.getWindow().getHeight();
        singleton.options.guiScale=mc.options.guiScale().get();
        if(previous!=mc.level){previous=mc.level;show(Drawing.NONE);lastTick=Long.MIN_VALUE;}
        int[] metrics=new int[256];for(int i=0;i<metrics.length;i++)metrics[i]=mc.font.width(String.valueOf((char)i));
        var server=mc.getSingleplayerServer();
        boolean turn=server==null?!remoteReady:PENDING.compareAndSet(false,true);
        var options=!turn?null:new Options(mc.getWindow().getWidth(),mc.getWindow().getHeight(),mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight(),mc.options.guiScale().get(),mc.options.hideGui,!mc.options.getCameraType().isFirstPerson(),mc.screen!=null,mc.isPaused(),mc.mouseHandler.isMouseGrabbed()&&mc.isWindowActive(),metrics,window(mc),takeInput());
        if(server==null){if(turn)show(capture(mc.player,options));}
        else if(turn){
            var uuid=mc.player.getUUID();var level=mc.level;
            server.execute(()->{
                try{var player=server.getPlayerList().getPlayer(uuid);if(player!=null){var next=capture(player,options);if(previous==level)show(next);}}
                catch(RuntimeException|LinkageError error){org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("Beta client frame callback failed",error);}
                finally{PENDING.set(false);}
            });
        }
        if(server!=null||!remoteReady){replay(graphics,display);return;}
        var before=HudState.capture();
        try{graphics.flush();ClientGuiB173.begin(graphics);replayRemote(graphics);}
        finally{try{ClientGuiB173.end();graphics.flush();}finally{before.restore();}}
    }
    private static void replay(GuiGraphics graphics,List<Consumer<GuiGraphics>> commands){
        var before=HudState.capture();
        try{graphics.flush();ClientGuiB173.begin(graphics);for(var command:commands)command.accept(graphics);}
        finally{try{ClientGuiB173.end();graphics.flush();}finally{before.restore();}}
    }
    private static void replayRemote(GuiGraphics graphics){
        var frame=remoteFrame;if(frame==null||!GameHookCanvasB173.balanced(frame))return;var mc=Minecraft.getInstance();
        var scale=GameHookCanvasB173.scale(frame.getInt("width"),frame.getInt("height"),mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());
        var commands=frame.getList("commands",Tag.TAG_COMPOUND);
        graphics.pose().pushPose();int depth=0;
        try{
        graphics.pose().scale(scale.x(),scale.y(),1);
        for(Tag raw:commands){var command=(CompoundTag)raw;int[] v=command.getIntArray("values");switch(command.getString("op")){
            case "quad"->{
                var points=command.getList("vertices",Tag.TAG_COMPOUND);if(points.size()!=4)continue;
                var vertices=new ArrayList<RendererContextB173.Vertex>();for(Tag point:points){var p=(CompoundTag)point;vertices.add(new RendererContextB173.Vertex(p.getDouble("x"),p.getDouble("y"),p.getDouble("z"),p.getDouble("u"),p.getDouble("v"),p.getInt("color"),0,1,0));}
                var state=command.getCompound("style");var style=new RendererContextB173.Style(true,false,state.getBoolean("depthTest"),state.getBoolean("depthWrite"),state.getBoolean("blend"),state.getInt("src"),state.getInt("dst"),state.getInt("depthFunc"),GameHookHudB173.matrix(state,"textureMatrix"));
                var texture=net.minecraft.resources.ResourceLocation.tryParse(command.getString("texture"));if(texture!=null)drawQuad(graphics,vertices,GameHookHudB173.matrix(command,"matrix"),texture,command.getInt("color"),style,1,1);
            }
            case "blit"->{if(v.length==6)GuiDrawB173.blit(v[0],v[1],v[2],v[3],v[4],v[5]);}
            case "fill"->{if(v.length==5)GuiDrawB173.fill(v[0],v[1],v[2],v[3],v[4]);}
            case "gradient"->{if(v.length==6)GuiDrawB173.fillGradient(v[0],v[1],v[2],v[3],v[4],v[5]);}
            case "text"->{if(v.length==4){graphics.pose().pushPose();try{graphics.pose().mulPose(GameHookHudB173.matrix(command,"matrix"));GuiDrawB173.text(command.getString("text"),v[0],v[1],v[2],v[3]!=0);}finally{graphics.pose().popPose();}}}
            case "bind"->GuiDrawB173.bind(GuiDrawB173.textureId(command.getString("path")));
            case "color"->GuiDrawB173.color(command.getFloat("r"),command.getFloat("g"),command.getFloat("b"),command.getFloat("a"));
            case "push"->{GuiDrawB173.push();depth++;}case "pop"->{GuiDrawB173.pop();depth--;}
            case "translate"->GuiDrawB173.translate(command.getFloat("x"),command.getFloat("y"),command.getFloat("z"));
            case "scale"->GuiDrawB173.scale(command.getFloat("x"),command.getFloat("y"),command.getFloat("z"));case "click"->GuiDrawB173.click();default->{}
        }}
        }finally{while(depth>0){graphics.pose().popPose();depth--;}graphics.pose().popPose();}
    }
    private static Drawing capture(net.minecraft.world.entity.player.Player nativePlayer,Options options){
        var game=new ArrayList<Consumer<GuiGraphics>>();var gui=new ArrayList<Consumer<GuiGraphics>>();var original=new TickMinecraft();
        legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$set$world(original,legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$wrap(nativePlayer.level()));
        original.displayWidth=options.width;original.displayHeight=options.height;original.paused=options.paused;
        original.options.hideHud=options.hide;original.options.thirdPerson=options.thirdPerson;original.options.guiScale=options.scale;
        original.focused=options.focused;
        var scaler=new legacyconnector.vb1_7_3.net.minecraft.client.util.ScreenScaler(original.options,options.width,options.height);
        long tick=nativePlayer.level().getGameTime();boolean advanced=tick!=lastTick;lastTick=tick;
        var sink=new GuiCapture(game,options.metrics);
        legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$scope(original,()->{
            try(var views=EntityViewsB173.callbackScope()){
                EntityViewsB173.refreshCached(nativePlayer.level());
                var player=(PlayerViewB173)EntityViewsB173.wrap(nativePlayer);
                legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$set$player(original,player);
                try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(player.world,player);
                        var renderer=RendererContextB173.open(path->MobTexturesB173.resolve(null,path.replace("%blur%","").replace("%clamp%","")),(draw,texture)->{},
                                new RendererContextB173.Extras(){
                                    @Override public void quad(List<RendererContextB173.Vertex> vertices,org.joml.Matrix4f matrix,
                                            net.minecraft.resources.ResourceLocation texture,RendererContextB173.Style style){
                                        var copy=List.copyOf(vertices);var transform=new org.joml.Matrix4f(matrix);int color=RendererContextB173.argb();
                                        sink.add(g->drawQuad(g,copy,transform,texture,color,style,(float)options.guiWidth/scaler.getScaledWidth(),(float)options.guiHeight/scaler.getScaledHeight()));
                                    }
                                    @Override public void text(String text,float x,float y,int color,boolean shadow,org.joml.Matrix4f matrix,RendererContextB173.Style style){
                                        sink.text(text,(int)x,(int)y,color,shadow);
                                    }
                                    @Override public int width(String text){return sink.width(text);}
                                })){
                    original.currentScreen=HookScreensB173.of(options.window,player,original);
                    PlayerInventoryNetworkB173.capture(player,original,options.screen,()->
                        GuiDrawB173.withSink(sink,()->shownScreen(original,()->{
                            ContentB173.clientHooks(original,false,advanced);
                            if(!options.screen)return;
                            sink.over(gui);
                            polled=HookInputB173.run(options.input,()->withCursor(player,nativePlayer,()->ContentB173.clientHooks(original,true,advanced)));
                        })));
                    player.writeBack();
                }
            }finally{EntityViewsB173.flush();BlockEntityViewsB173.flush();}
        });
        return new Drawing(List.copyOf(game),List.copyOf(gui),options.window==null?null:options.window.shown());
    }
    /** A hook that writes {@code currentScreen} itself, on its own Minecraft reference or the shared one, shows that screen, as the field alone did in Beta. */
    private static void shownScreen(legacyconnector.vb1_7_3.net.minecraft.client.Minecraft scoped,Runnable hooks){
        var shared=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$shared();
        var open=scoped.currentScreen;var before=shared.currentScreen;legacyconnector.vb1_7_3.net.minecraft.client.gui.screen.Screen chosen;
        shared.currentScreen=open;
        try{hooks.run();}finally{chosen=scoped.currentScreen!=open?scoped.currentScreen:shared.currentScreen;shared.currentScreen=before;}
        if(chosen!=open)MenusB173.setScreen(chosen);
    }
    /** The stack on the pointer is the open menu's; a hook that takes or changes it (a list that gives items) changes the menu's. */
    private static void withCursor(PlayerViewB173 player,net.minecraft.world.entity.player.Player nativePlayer,Runnable hook){
        var menu=nativePlayer.containerMenu;var held=StacksB173.toLegacy(menu.getCarried());var before=held==null?null:held.copy();
        player.inventory.setCursorStack(held);
        try{hook.run();}
        finally{
            var now=player.inventory.getCursorStack();
            if(nativePlayer.containerMenu==menu&&!nativePlayer.level().isClientSide&&!legacyconnector.vb1_7_3.net.minecraft.item.ItemStack.areEqual(before,now)){
                menu.setCarried(now==null||now.count<=0?net.minecraft.world.item.ItemStack.EMPTY:StacksB173.toModern(now));menu.broadcastChanges();
            }
        }
    }
    private static void drawQuad(GuiGraphics graphics,List<RendererContextB173.Vertex> vertices,org.joml.Matrix4f matrix,
            net.minecraft.resources.ResourceLocation texture,int color,RendererContextB173.Style style,float sx,float sy){
        if(!RawTexturesClientB173.prepare(texture))return;
        double minX=Double.POSITIVE_INFINITY,minY=minX,maxX=Double.NEGATIVE_INFINITY,maxY=maxX,minU=1,minV=1,maxU=0,maxV=0;
        for(var vertex:vertices){var p=matrix.transformPosition(new org.joml.Vector3f((float)vertex.x(),(float)vertex.y(),(float)vertex.z()));
            minX=Math.min(minX,p.x);minY=Math.min(minY,p.y);maxX=Math.max(maxX,p.x);maxY=Math.max(maxY,p.y);
            minU=Math.min(minU,vertex.u());minV=Math.min(minV,vertex.v());maxU=Math.max(maxU,vertex.u());maxV=Math.max(maxV,vertex.v());}
        var before=HudState.capture();
        try{
            graphics.flush();
            if(style.blend())RenderSystem.enableBlend();else RenderSystem.disableBlend();
            RenderSystem.blendFunc(style.blendSrc(),style.blendDst());
            if(style.depthTest())RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            RenderSystem.depthMask(style.depthWrite());RenderSystem.depthFunc(style.depthFunc());
            RenderSystem.setShaderColor((color>>16&255)/255F,(color>>8&255)/255F,(color&255)/255F,(color>>>24)/255F);
            // This immediate blit leaves blending to the captured original GL state, including PNG alpha.
            graphics.blit(texture,(int)(minX*sx),(int)(minY*sy),(int)((maxX-minX)*sx),(int)((maxY-minY)*sy),
                    (float)(minU*256),(float)(minV*256),(int)((maxU-minU)*256),(int)((maxV-minV)*256),256,256);
        }finally{before.restore();}
    }
    /** Native cache snapshots avoid GL queries and keep legacy HUD state from leaking into later GUI draws. */
    private record HudState(boolean blend,int srcRgb,int dstRgb,int srcAlpha,int dstAlpha,
            boolean depthTest,boolean depthWrite,int depthFunc,float[] color,net.minecraft.client.renderer.ShaderInstance shader,int texture){
        static HudState capture(){return new HudState(GlStateManager.BLEND.mode.enabled,GlStateManager.BLEND.srcRgb,GlStateManager.BLEND.dstRgb,
                GlStateManager.BLEND.srcAlpha,GlStateManager.BLEND.dstAlpha,GlStateManager.DEPTH.mode.enabled,GlStateManager.DEPTH.mask,
                GlStateManager.DEPTH.func,RenderSystem.getShaderColor().clone(),RenderSystem.getShader(),RenderSystem.getShaderTexture(0));}
        void restore(){
            RenderSystem.blendFuncSeparate(srcRgb,dstRgb,srcAlpha,dstAlpha);if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
            RenderSystem.depthMask(depthWrite);RenderSystem.depthFunc(depthFunc);if(depthTest)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            RenderSystem.setShaderColor(color[0],color[1],color[2],color[3]);RenderSystem.setShader(()->shader);RenderSystem.setShaderTexture(0,texture);
        }
    }
    private static final class GuiCapture implements GuiDrawB173.Sink {
        private List<Consumer<GuiGraphics>> commands;private boolean over,depth=true;final int[] metrics;final Map<Integer,String> paths=new HashMap<>();
        /** From here on the drawing goes over the open window: there the depth test decides what covers the items (a tooltip is drawn with it off). */
        void over(List<Consumer<GuiGraphics>> commands){this.commands=commands;over=true;}
        void add(Consumer<GuiGraphics> command){
            if(!RendererContextB173.active()){commands.add(command);return;}
            boolean now=RendererContextB173.style().depthTest();
            if(over&&now!=depth){depth=now;commands.add(g->GuiDrawB173.depthTest(now));}
            commands.add(command);
        }
        /** Drawing in the hook's own transform, which its GL calls keep in the renderer context. */
        private void placed(Consumer<GuiGraphics> command){
            var matrix=RendererContextB173.active()?RendererContextB173.matrix():null;
            if(matrix==null||matrix.equals(new org.joml.Matrix4f())){add(command);return;}
            add(g->{g.pose().pushPose();try{g.pose().mulPose(matrix);command.accept(g);}finally{g.pose().popPose();}});
        }
        GuiCapture(List<Consumer<GuiGraphics>> commands,int[] metrics){this.commands=commands;this.metrics=metrics;}
        public void blit(int x,int y,int u,int v,int width,int height){
            if(!RendererContextB173.active()){add(g->GuiDrawB173.blit(x,y,u,v,width,height));return;}
            RendererContextB173.quad(GameHookHudB173.rectangle(x,y,u,v,width,height)); // the texture bound there
        }
        public void item(net.minecraft.world.item.ItemStack stack,int x,int y,boolean decorations){placed(g->GuiDrawB173.nativeItem(stack,x,y,decorations));}
        public void fill(int a,int b,int c,int d,int color){placed(g->GuiDrawB173.fill(a,b,c,d,color));}
        public void fillGradient(int a,int b,int c,int d,int top,int bottom){placed(g->GuiDrawB173.fillGradient(a,b,c,d,top,bottom));}
        public void text(String text,int x,int y,int color,boolean shadow){placed(g->GuiDrawB173.text(text,x,y,color,shadow));}
        public int width(String text){int width=0;for(char c:text.toCharArray())width+=c<metrics.length?metrics[c]:6;return width;}
        public int textureId(String path){int id=paths.size()+1;paths.put(id,path);return id;}
        public int load(java.awt.image.BufferedImage image){throw new UnsupportedOperationException("Dynamic HUD bitmap capture is not implemented");}
        public void bind(int id){String path=paths.get(id);commands.add(g->GuiDrawB173.bind(GuiDrawB173.textureId(path)));}
        public void color(float r,float g,float b,float a){commands.add(gg->GuiDrawB173.color(r,g,b,a));}
        public void push(){commands.add(g->GuiDrawB173.push());}public void pop(){commands.add(g->GuiDrawB173.pop());}
        public void translate(float x,float y,float z){commands.add(g->GuiDrawB173.translate(x,y,z));}
        public void scale(float x,float y,float z){commands.add(g->GuiDrawB173.scale(x,y,z));}
        public void click(){commands.add(g->GuiDrawB173.click());}
    }
}
