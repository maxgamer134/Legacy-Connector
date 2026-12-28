package org.kylebeep.legacyconnector.vb1_7_3;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;
import legacyconnector.vb1_7_3.net.minecraft.achievement.Achievement;
import legacyconnector.vb1_7_3.net.minecraft.achievement.Achievements;
import legacyconnector.vb1_7_3.net.minecraft.stat.Stat;
import legacyconnector.vb1_7_3.net.minecraft.src.ACPage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Original Beta achievement registrations and award callbacks become native data-pack advancements. */
public final class AdvancementsB173 {
    public static final String CRITERION="legacy_earned";
    private static final Map<String,Stat> REGISTERED=new LinkedHashMap<>();
    private AdvancementsB173(){}
    public static synchronized void register(Stat stat){
        String key=stat.mcc$namespace+":"+stat.id;
        Stat previous=REGISTERED.putIfAbsent(key,stat);
        if(previous!=null&&previous!=stat)throw new IllegalArgumentException("Duplicate Beta statistic "+key+": "+stat.stringId);
    }
    public static synchronized List<Stat> all(){return List.copyOf(REGISTERED.values());}
    public static Identifier idOf(Achievement achievement){
        if(achievement.mcc$vanilla&&achievement==Achievements.OPEN_INVENTORY)return Identifier.withDefaultNamespace("story/root");
        if(achievement.mcc$native!=null)return Identifier.withDefaultNamespace(achievement.mcc$native);
        String name=achievement.stringId.replaceFirst("^achievement\\.","").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]","_");
        if(name.isEmpty())name="unnamed";
        return Identifier.fromNamespaceAndPath(achievement.mcc$namespace,"beta/achievements/"+name+"_"+achievement.id);
    }
    static Identifier rootOf(String namespace){return Identifier.fromNamespaceAndPath(namespace,"beta/root");}
    static Identifier pageRoot(ACPage page){
        String name=page.title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]","_");
        return Identifier.fromNamespaceAndPath(page.mcc$namespace,"beta/pages/"+(name.isEmpty()?"unnamed":name)+"_"+Integer.toUnsignedString(page.title.hashCode(),16)+"_"+page.mcc$titleOrdinal);
    }
    static Identifier categoryOf(Achievement achievement){var page=ACPage.mcc$pageOf(achievement);return page==null?rootOf(achievement.mcc$namespace):pageRoot(page);}
    static Identifier parentOf(Achievement achievement){
        // the layer's own do not hang in the game's tree, so not under one the game has
        if(achievement.mcc$vanilla&&achievement.parent!=null)return achievement.parent.mcc$unmatched?idOf(achievement.parent):rootOf(achievement.mcc$namespace);
        return achievement.parent==null||achievement.parent.mcc$vanilla||ACPage.mcc$pageOf(achievement)!=ACPage.mcc$pageOf(achievement.parent)?categoryOf(achievement):idOf(achievement.parent);
    }
    public static void describe(Achievement achievement,String title,String description){
        Objects.requireNonNull(achievement,"achievement");achievement.mcc$title=title;achievement.mcc$description=description;
        ContentB173.addLocalization(achievement.stringId,title);ContentB173.addLocalization(achievement.translationKey,description);
    }
    public static void contribute(Map<String,Supplier<byte[]>> out){
        if(org.kylebeep.legacyconnector.core.LegacyMods.ordered().stream().noneMatch(mod->PlatformB173.VERSION.equals(mod.version)
                &&mod.instance!=null&&!org.kylebeep.legacyconnector.core.LegacyLifecycle.isFailed(mod.modernId)))return;
        // Register bridge-owned Beta identities before taking the registry snapshot.
        Achievement vanillaRoot=Achievements.OPEN_INVENTORY;
        Map<Identifier,String> roots=new LinkedHashMap<>();
        Map<Identifier,String> titles=new LinkedHashMap<>();
        // mods' achievements get a tab, and so do Beta's own that the modern game has no advancement for; that one stays hidden until a mod
        // awards one of them
        for(Stat stat:all())if(stat instanceof Achievement achievement&&achievement!=vanillaRoot&&(!achievement.mcc$vanilla||achievement.mcc$unmatched)&&!org.kylebeep.legacyconnector.core.LegacyLifecycle.isFailed(achievement.mcc$namespace)){
            Identifier id=idOf(achievement),parent=parentOf(achievement);
            var stack=achievement.icon==null?net.minecraft.world.item.ItemStack.EMPTY:StacksB173.toModern(achievement.icon);
            String icon=stack.isEmpty()?"minecraft:barrier":BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            byte[] bytes=definition(achievement,parent,icon).toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/"+id.getNamespace()+"/advancement/"+id.getPath()+".json",()->bytes);
            if(parent!=null&&parent.equals(categoryOf(achievement))){
                roots.putIfAbsent(parent,icon);var page=ACPage.mcc$pageOf(achievement);
                if(page!=null)titles.put(parent,page.title);
            }
        }
        for(var entry:roots.entrySet()){
            Identifier id=entry.getKey();String namespace=id.getNamespace();var mod=org.kylebeep.legacyconnector.core.LegacyMods.find(namespace);
            String title=mod==null?namespace:mod.name();
            var root=id.equals(rootOf(vanillaRoot.mcc$namespace))?hiddenRoot(entry.getValue()):rootDefinition(titles.getOrDefault(id,title+" (Beta 1.7.3)"),entry.getValue());
            byte[] bytes=root.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/"+id.getNamespace()+"/advancement/"+id.getPath()+".json",()->bytes);
        }
    }
    /** Only the synthetic category unlocks automatically; original achievements retain their award callbacks. */
    static JsonObject rootDefinition(String title,String icon){
        JsonObject json=new JsonObject(),display=new JsonObject(),item=new JsonObject();item.addProperty("id",icon);display.add("icon",item);
        display.addProperty("title",title);display.addProperty("description","Achievements of Beta 1.7.3 mods");display.addProperty("frame","task");
        display.addProperty("background","minecraft:textures/gui/advancements/backgrounds/stone.png");
        display.addProperty("show_toast",false);display.addProperty("announce_to_chat",false);json.add("display",display);
        JsonObject criteria=new JsonObject(),automatic=new JsonObject();automatic.addProperty("trigger","minecraft:tick");criteria.add("visible",automatic);json.add("criteria",criteria);
        return json;
    }
    /** The tab of Beta's own achievements. It is never earned: the game shows a tab once anything in it is, and these are hidden until then. */
    static JsonObject hiddenRoot(String icon){
        JsonObject json=rootDefinition("Beta 1.7.3",icon);
        json.getAsJsonObject("display").addProperty("description","Achievements of Beta 1.7.3");
        json.getAsJsonObject("criteria").getAsJsonObject("visible").addProperty("trigger","minecraft:impossible");
        return json;
    }
    static JsonObject definition(Achievement achievement,Identifier parent,String icon){
        JsonObject json=new JsonObject();if(parent!=null)json.addProperty("parent",parent.toString());
        JsonObject display=new JsonObject(),item=new JsonObject();item.addProperty("id",icon);display.add("icon",item);
        JsonObject title=new JsonObject(),description=new JsonObject();
        title.addProperty(achievement.mcc$title==null?"translate":"text",achievement.mcc$title==null?achievement.stringId:achievement.mcc$title);
        description.addProperty(achievement.mcc$description==null?"translate":"text",achievement.mcc$description==null?achievement.translationKey:achievement.mcc$description);
        display.add("title",title);display.add("description",description);display.addProperty("frame",achievement.isChallenge()?"challenge":"task");
        if(achievement.mcc$unmatched)display.addProperty("hidden",true);
        display.addProperty("show_toast",true);display.addProperty("announce_to_chat",false);
        if(parent==null)display.addProperty("background","minecraft:textures/gui/advancements/backgrounds/stone.png");
        json.add("display",display);
        JsonObject criteria=new JsonObject(),criterion=new JsonObject();criterion.addProperty("trigger","minecraft:impossible");criteria.add(CRITERION,criterion);json.add("criteria",criteria);
        JsonArray requirements=new JsonArray(),group=new JsonArray();group.add(CRITERION);requirements.add(group);json.add("requirements",requirements);
        return json;
    }
    /** Called only by the original player-stat API; client renderers cannot award server progress. */
    public static void increment(ServerPlayer player,Stat stat,int amount){
        if(stat==null||amount<=0||player.getServer()==null)return;
        if(stat instanceof Achievement achievement){
            var advancement=player.getServer().getAdvancements().get(idOf(achievement));
            if(advancement!=null){
                if(achievement==Achievements.OPEN_INVENTORY||achievement.mcc$native!=null)for(String criterion:advancement.value().criteria().keySet())player.getAdvancements().award(advancement,criterion);
                else player.getAdvancements().award(advancement,CRITERION);
            }
            return;
        }
        if(StatisticsB173.increment(player,stat,amount))return;
        count(player.getPersistentData(),stat.mcc$namespace+":"+stat.id,amount);
    }

    /** What a player has of a statistic: the game's own counter, or the mod's. */
    public static int count(ServerPlayer player,Stat stat){
        net.minecraft.stats.Stat<?> nativeStat;
        try{nativeStat=StatisticsB173.nativeStat(stat);}catch(RuntimeException error){nativeStat=null;}
        return nativeStat!=null?player.getStats().getValue(nativeStat):counters(player.getPersistentData()).getIntOr(stat.mcc$namespace+":"+stat.id, 0);
    }

    /** The mod statistics' counters, kept under {@code PlayerPersisted} (the part of a player's data the game copies to the respawned player). */
    static final String STATS_TAG="legacyconnector_beta_stats",PERSISTED_TAG="PlayerPersisted";

    /**
     * The counters of a player's persistent data. Beta kept statistics through death; counters stored before at the top level (where the
     * game drops them on respawn) move under {@code PlayerPersisted} the first time they are read, added to any already there.
     */
    static net.minecraft.nbt.CompoundTag counters(net.minecraft.nbt.CompoundTag data){
        var persisted=data.getCompoundOrEmpty(PERSISTED_TAG);var counters=persisted.getCompoundOrEmpty(STATS_TAG);
        if(org.kylebeep.legacyconnector.core.OldNbt.contains(data, STATS_TAG,10)){
            var old=data.getCompoundOrEmpty(STATS_TAG);
            for(String key:old.keySet())counters.putInt(key,(int)Math.min(Integer.MAX_VALUE,(long)counters.getIntOr(key, 0)+old.getIntOr(key, 0)));
            data.remove(STATS_TAG);
        }
        persisted.put(STATS_TAG,counters);data.put(PERSISTED_TAG,persisted);
        return counters;
    }

    /** Adds to one counter (capped at the int maximum) and returns its new value. */
    static int count(net.minecraft.nbt.CompoundTag data,String key,int amount){
        var counters=counters(data);int value=(int)Math.min(Integer.MAX_VALUE,(long)counters.getIntOr(key, 0)+amount);
        counters.putInt(key,value);return value;
    }
}
