package legacyconnector.vb1_7_3.net.minecraft.client.texture;

import java.awt.image.BufferedImage;

import org.kylebeep.legacyconnector.vb1_7_3.GuiDrawB173;

/**
 * Beta 1.7.3 {@code RenderEngine}: a texture path ({@code /nether/nfurnace.png}, read from the mods' jars) becomes an id that
 * {@link #bindTexture} binds for the next draws. On the client the ids are modern textures; elsewhere 0.
 */
public class TextureManager {
    public static boolean MIPMAP;
    public legacyconnector.vb1_7_3.net.minecraft.client.resource.pack.TexturePacks texturePacks=new legacyconnector.vb1_7_3.net.minecraft.client.resource.pack.TexturePacks();

    protected TextureManager() {}

    /** The path each id was last handed out for: ids are per sink (a HUD capture numbers its own), so a mod's {@code textures.put(path, id)} is read back as a path. */
    private static final java.util.Map<Integer,String> RECENT=new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<String,String> OVERRIDES=new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Beta's private name-to-id table of the render engine (MCP {@code textureMap}), which mods read and write through reflection to swap a
     * texture (a texture-pack-like override of {@code /terrain/moon.png}). Reads give the default id of a path; a write of another path's
     * id makes that path stand in for the key, which {@link #override} reports to the renderers the layer owns.
     */
    public final java.util.HashMap<String,Integer> textures=new java.util.HashMap<>(){
        @Override public Integer get(Object key){
            Integer value=super.get(key);
            if(value==null&&key instanceof String path){value=TextureManager.this.getTextureId(path);super.put(path,value);}
            return value;
        }
        @Override public Integer put(String key,Integer id){
            String path=id==null?null:RECENT.get(id);
            String before=OVERRIDES.get(key);
            BEFORE_REMOTE.remove(key);
            if(path==null||path.equals(key))OVERRIDES.remove(key);else OVERRIDES.put(key,path);
            String after=OVERRIDES.get(key);
            var listener=LISTENER;if(listener!=null&&!java.util.Objects.equals(before,after))listener.accept(key,after);
            return super.put(key,id);
        }
    };

    /** Told when an override appears, changes or goes (key, path or null): a server passes it on to its remote players. */
    public static volatile java.util.function.BiConsumer<String,String> LISTENER;
    /** An override a remote server reported: set without the listener. */
    public static void mcc$remoteOverride(String key,String path){
        boolean gone=path==null||path.isEmpty();
        if(!gone&&OVERRIDES.size()>=MAX_REMOTE&&!OVERRIDES.containsKey(key))return;
        String before=gone?OVERRIDES.remove(key):OVERRIDES.put(key,path);
        if(!gone||before!=null)BEFORE_REMOTE.putIfAbsent(key,java.util.Optional.ofNullable(before));
        if(gone)BEFORE_REMOTE.remove(key,java.util.Optional.<String>empty()); // as it was: the list cannot grow by names that come and go
    }
    /** What stood under a key before another computer's server wrote it; that comes back when the client leaves the server. */
    private static final java.util.Map<String,java.util.Optional<String>> BEFORE_REMOTE=new java.util.concurrent.ConcurrentHashMap<>();
    static{
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(()->{
            BEFORE_REMOTE.forEach((key,before)->before.ifPresentOrElse(path->OVERRIDES.put(key,path),()->OVERRIDES.remove(key)));
            BEFORE_REMOTE.clear();
        });
    }
    /** More texture names than Beta and its mods have to replace. */
    private static final int MAX_REMOTE=1024;

    /** The path of the texture standing in for {@code key} (a mod wrote another id under it), or null. */
    public static String override(String key){return OVERRIDES.get(key);}
    /** The overrides in force (key to path). */
    public static java.util.Map<String,String> overrides(){return java.util.Map.copyOf(OVERRIDES);}

    private static final TextureManager INSTANCE = new TextureManager();

    public static TextureManager mcc$instance() {
        return INSTANCE;
    }

    /** MCP {@code getTexture}. */
    public int getTextureId(String path) {
        int id=resolve(path);
        RECENT.put(id,path);
        return id;
    }

    /** The path {@link #getTextureId} last gave this id for, or null. */
    public static String mcc$pathOf(int id) {
        return RECENT.get(id);
    }

    private int resolve(String path) {
        if(org.kylebeep.legacyconnector.vb1_7_3.RendererContextB173.active())return org.kylebeep.legacyconnector.vb1_7_3.RendererContextB173.textureId(path);
        Integer captured=org.kylebeep.legacyconnector.vb1_7_3.AnimationsB173.textureId(path);
        if(captured!=null)return captured;
        return GuiDrawB173.textureId(path);
    }

    /** MCP {@code allocateAndSetupTexture}. */
    public int load(BufferedImage image) {
        if(org.kylebeep.legacyconnector.vb1_7_3.RendererContextB173.active())return org.kylebeep.legacyconnector.vb1_7_3.RawGlB173.load(image);
        return GuiDrawB173.load(image);
    }

    public void bindTexture(int id) {
        if(org.kylebeep.legacyconnector.vb1_7_3.RawGlB173.bind(id))return;
        if(org.kylebeep.legacyconnector.vb1_7_3.RendererContextB173.active()){org.kylebeep.legacyconnector.vb1_7_3.RendererContextB173.bind(id);return;}
        if(org.kylebeep.legacyconnector.vb1_7_3.AnimationsB173.bindId(id))return;
        GuiDrawB173.bind(id);
    }

    public void delete(int id) {org.kylebeep.legacyconnector.vb1_7_3.RawGlB173.deleteTexture(id);}

    public void tick() {}

    public void reload() {}
    public void addDynamicTexture(legacyconnector.vb1_7_3.net.minecraft.client.render.texture.DynamicTexture effect){org.kylebeep.legacyconnector.vb1_7_3.AnimationsB173.add(effect);}
}
