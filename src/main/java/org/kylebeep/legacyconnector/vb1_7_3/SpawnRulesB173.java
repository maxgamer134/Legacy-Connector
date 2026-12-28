package org.kylebeep.legacyconnector.vb1_7_3;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.vb1_7_3.net.minecraft.entity.SpawnGroup;
import legacyconnector.vb1_7_3.net.minecraft.world.biome.Biome;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns;

/** ModLoader's per-biome spawn weights become native biome modifiers for admitted entity hosts. */
public final class SpawnRulesB173 {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3/Spawns");
    private static final Registry RULES=new Registry();
    private static final java.util.concurrent.atomic.AtomicLong REVISION=new java.util.concurrent.atomic.AtomicLong();
    private static final Set<String> WARNED=new HashSet<>();
    public record Entry(Class<?> type,int weight,SpawnGroup group,List<Biome> biomes) {}
    private record Key(Class<?> type,SpawnGroup group,Biome biome) {}
    /** Separate registry makes replacement/removal semantics independently testable. */
    static final class Registry {
        private final Map<Key,Integer> rules=new LinkedHashMap<>();
        private final Map<Key,Integer> raw=new LinkedHashMap<>();
        /** Initial provider lists are snapshotted after mod loading. Later public-list mutations require a new snapshot. */
        synchronized void capture(Collection<Biome> biomes){
            raw.clear();
            for(var biome:biomes)if(biome.mcc$modernBiome()==null)for(var group:SpawnGroup.values()){
                var list=biome.getSpawnableEntities(group);if(list==null)continue; // a mod biome without that list (Twilight Forest's) spawns none of it
                for(var spawn:new java.util.ArrayList<>(list))if(spawn!=null&&spawn.clazz!=null&&spawn.amount>0)
                    raw.merge(new Key(spawn.clazz,group,biome),spawn.amount,Math::max);
            }
        }
        /** A standard biome's own lists: what a mod added to them, changed or took out becomes a rule, as if it had asked ModLoader. */
        synchronized void adopt(Biome biome){
            for(var group:SpawnGroup.values()){
                var before=weights(biome.mcc$gameSpawns(group));
                var list=biome.getSpawnableEntities(group);
                var now=weights(list==null?List.of():list);
                now.forEach((type,weight)->{if(!weight.equals(before.get(type)))put(new Key(type,group,biome),weight);});
                for(var type:before.keySet())if(!now.containsKey(type))put(new Key(type,group,biome),-1);
            }
        }
        private static Map<Class<?>,Integer> weights(List<legacyconnector.vb1_7_3.net.minecraft.world.biome.EntitySpawnGroup> list){
            var out=new LinkedHashMap<Class<?>,Integer>();
            for(var spawn:new ArrayList<>(list))if(spawn!=null&&spawn.clazz!=null)out.merge(spawn.clazz,spawn.amount,Math::max);
            return out;
        }
        synchronized void add(Class<?> type,int weight,SpawnGroup group,Biome[] biomes) {
            Objects.requireNonNull(type,"entityClass cannot be null");Objects.requireNonNull(group,"spawnList cannot be null");
            for(Biome biome:biomes==null?Biome.mcc$standardBiomes():Arrays.asList(biomes)) {
                Objects.requireNonNull(biome,"biome cannot be null");
                put(new Key(type,group,biome),weight);
            }
        }
        synchronized void remove(Class<?> type,SpawnGroup group,Biome[] biomes) {
            Objects.requireNonNull(type,"entityClass cannot be null");Objects.requireNonNull(group,"spawnList cannot be null");
            for(Biome biome:biomes==null?Biome.mcc$standardBiomes():Arrays.asList(biomes)){Objects.requireNonNull(biome,"biome cannot be null");put(new Key(type,group,biome),-1);}
        }
        private void put(Key key,int weight){
            rules.keySet().removeIf(existing->existing.biome!=key.biome&&existing.type==key.type&&existing.group==key.group&&sameBiome(existing.biome,key.biome));
            rules.put(key,weight);
        }
        synchronized List<Entry> entries(){return grouped(effective(),false);}
        synchronized List<Entry> changes(){return grouped(effective(),true);}
        synchronized List<Entry> overrides(){return grouped(rules,true);}
        private Map<Key,Integer> effective(){
            var combined=new LinkedHashMap<>(raw);
            rules.forEach((key,weight)->{
                // Re-created provider biome objects retain the same persistent custom-biome identity.
                combined.replaceAll((existing,old)->existing.type==key.type&&existing.group==key.group&&sameBiome(existing.biome,key.biome)?weight:old);
                combined.put(key,weight);
            });
            return combined;
        }
        private static boolean sameBiome(Biome a,Biome b){return a==b||a.mcc$modernBiome()==null&&b.mcc$modernBiome()==null
                &&a.getClass()==b.getClass()&&Objects.equals(a.name,b.name);}
        private List<Entry> grouped(Map<Key,Integer> source,boolean removals) {
            record Group(Class<?> type,int weight,SpawnGroup group) {}
            Map<Group,List<Biome>> grouped=new LinkedHashMap<>();
            source.forEach((key,weight)->{if(removals||weight>=0)grouped.computeIfAbsent(new Group(key.type,weight,key.group),ignored->new ArrayList<>()).add(key.biome);});
            return grouped.entrySet().stream().map(e->new Entry(e.getKey().type,e.getKey().weight,e.getKey().group,List.copyOf(e.getValue()))).toList();
        }
    }
    private SpawnRulesB173() {}
    public static void add(Class<?> type,int weight,SpawnGroup group,Biome[] biomes){RULES.add(type,weight,group,biomes);show(type,weight,group,biomes);REVISION.incrementAndGet();}
    public static void remove(Class<?> type,SpawnGroup group,Biome[] biomes){RULES.remove(type,group,biomes);show(type,-1,group,biomes);REVISION.incrementAndGet();}
    /** ModLoader wrote into the biomes' lists; a mod that reads a standard biome's list finds the entry there (weight -1: gone). */
    static void show(Class<?> type,int weight,SpawnGroup group,Biome[] biomes){
        for(Biome biome:biomes==null?Biome.mcc$standardBiomes():Arrays.asList(biomes)){
            var list=biome.mcc$ofGame()?biome.getSpawnableEntities(group):null;if(list==null)continue;
            var there=list.stream().filter(spawn->spawn!=null&&spawn.clazz==type).findFirst();
            if(weight<0)list.removeIf(spawn->spawn!=null&&spawn.clazz==type);
            else if(there.isPresent())there.get().amount=weight;
            else list.add(new legacyconnector.vb1_7_3.net.minecraft.world.biome.EntitySpawnGroup(type,weight));
        }
    }
    static long revision(){return REVISION.get();}
    public static List<Entry> all(){return RULES.entries();}
    public static List<Entry> changes(){return RULES.changes();}
    public static void prepareCustomBiomes(){
        for(var biome:Biome.mcc$standardBiomes())RULES.adopt(biome);
        RULES.adopt(Biome.HELL);
        // the sky's lists go into the native biome of the dimension that has it, like a mod biome's
        RULES.capture(org.kylebeep.legacyconnector.vb1_7_3.dimension.DimensionRegistrationsB173.customBiomes());REVISION.incrementAndGet();
    }
    static List<String> biomeIds(Biome biome){return org.kylebeep.legacyconnector.vb1_7_3.dimension.DimensionRegistrationsB173.biomeIds(biome);}
    /** Only exact game API classes, never a mod subclass with a similar name. */
    static EntityType<?> vanillaTypeNamed(String name){
        String relative=null;
        for(String prefix:List.of("legacyconnector.vb1_7_3.net.minecraft.entity.","legacyconnector_synth.vb1_7_3.net.minecraft.entity."))
            if(name.startsWith(prefix)){relative=name.substring(prefix.length());break;}
        if(relative==null||!relative.endsWith("Entity"))return null;
        int dot=relative.lastIndexOf('.');String family=dot<0?"":relative.substring(0,dot+1);
        if(family.equals("mob."))family="monster.";
        String simple=relative.substring(dot+1,relative.length()-6);
        // Beta mappings name this mob GiantEntity; the shared MCP table names it EntityGiantZombie.
        if(family.equals("monster.")&&simple.equals("Giant"))simple="GiantZombie";
        return org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities.modernTypeNamed(family+"Entity"+simple);
    }
    static EntityType<?> vanillaType(Class<?> type){return vanillaTypeNamed(type.getName());}
    /** A unique original ModLoader category is authoritative even for custom direct-LivingEntity families. */
    public static net.minecraft.world.entity.MobCategory categoryFor(Class<?> type,net.minecraft.world.entity.MobCategory fallback){return categoryFor(type,fallback,all());}
    static net.minecraft.world.entity.MobCategory categoryFor(Class<?> type,net.minecraft.world.entity.MobCategory fallback,List<Entry> entries){
        var categories=new LinkedHashSet<net.minecraft.world.entity.MobCategory>();
        for(Entry entry:entries)if(entry.type()==type&&entry.weight()>0)categories.add(entry.group().mcc$modern());
        if(categories.size()==1)return categories.iterator().next();
        if(categories.size()>1)warn("Conflicting Beta spawn groups for "+type.getName()+": "+categories+"; using family category "+fallback);
        return fallback;
    }
    public static Class<?> namedEntity(String name) {
        return legacyconnector.vb1_7_3.net.minecraft.entity.EntityRegistry.stringToClassMapping.get(name);
    }
    static EntityType<?> hostedType(Class<?> original) {
        for(var info:AnimalsB173.all())if(info.registration().type()==original)return info.type();
        for(var info:MobsB173.all())if(info.registration().type()==original)return info.type();
        return null;
    }
    public static EntityType<?> resolvedType(Class<?> original){EntityType<?> type=hostedType(original);return type!=null?type:vanillaType(original);}
    public static void contribute(Map<String,Supplier<byte[]>> out) {
        // Raw lists already form the custom biome JSON. Only explicit API overlays generate biome modifiers.
        contribute(out,RULES.overrides(),original->{
            EntityType<?> type=hostedType(original);if(type==null)type=vanillaType(original);
            if(type==null)return null;
            return BuiltInRegistries.ENTITY_TYPE.getKey(type);
        });
    }
    static void contribute(Map<String,Supplier<byte[]>> out,List<Entry> entries,Function<Class<?>,Identifier> resolve) {
        contribute(out,entries,resolve,SpawnRulesB173::biomeIds);
    }
    static void contribute(Map<String,Supplier<byte[]>> out,List<Entry> entries,Function<Class<?>,Identifier> resolve,
            Function<Biome,List<String>> biomeKeys) {
        contribute(out,entries,resolve,biomeKeys,SpawnRulesB173::hostedType);
    }
    static void contribute(Map<String,Supplier<byte[]>> out,List<Entry> entries,Function<Class<?>,Identifier> resolve,
            Function<Biome,List<String>> biomeKeys,Function<Class<?>,EntityType<?>> hosts) {
        int index=0;
        for(Entry entry:entries) {
            boolean vanilla=vanillaType(entry.type)!=null;
            boolean custom=entry.biomes.stream().anyMatch(biome->biome.mcc$modernBiome()==null);
            if(entry.weight==0&&!vanilla&&!custom)continue;
            Identifier id=resolve.apply(entry.type);if(id==null)continue;
            var ids=new LinkedHashSet<String>();boolean unsupported=false;
            for(Biome biome:entry.biomes) {
                var modern=biomeKeys.apply(biome);
                if(modern.isEmpty()){warn("Unbridged Beta biome "+biome.getClass().getName()+" ("+biome.name+") for "+entry.type.getName());unsupported=true;break;}
                ids.addAll(modern);
            }
            if(unsupported||ids.isEmpty())continue;
            // Beta put an entry in the list its request named, whatever the class (a mod's monsters in CREATURE), and counted it by class:
            // the entry goes into that category's list (the scheduler reads it there, the census counts the host by its ancestry). NeoForge's
            // add_spawns files a spawner under its type's own category, so such an entry takes the layer's modifier, which names the list. Only
            // a MISC host has no place: SpawnerData turns a MISC type into a pig.
            EntityType<?> host=hosts.apply(entry.type);
            if(host!=null&&host.getCategory()==net.minecraft.world.entity.MobCategory.MISC) {
                warn("Beta spawn entry for "+id+" omitted: its host has the MISC category, which no spawn list takes");continue;
            }
            String suffix=id.getNamespace()+"_"+id.getPath().replace('/','_')+"_"+(index++);
            String biomes=entry.biomes.size()==Biome.mcc$standardBiomes().size()&&entry.biomes.containsAll(Biome.mcc$standardBiomes())
                    ?"#minecraft:is_overworld":LegacyEntitySpawns.biomeTag(out,"beta_spawn_"+suffix,ids);
            JsonObject modifier=new JsonObject();modifier.addProperty("biomes",biomes);
            boolean otherList=host!=null&&host.getCategory()!=entry.group.mcc$modern();
            if(vanilla||custom||otherList||entry.weight<0){
                modifier.addProperty("type","legacyconnector:beta_spawn_override");modifier.addProperty("entity",id.toString());
                modifier.addProperty("category",entry.group.mcc$modern().getName());modifier.addProperty("weight",Math.max(0,entry.weight));
                byte[] json=modifier.toString().getBytes(StandardCharsets.UTF_8);
                out.put("data/legacyconnector/neoforge/biome_modifier/spawns/beta_"+suffix+".json",()->json);continue;
            }
            modifier.addProperty("type","neoforge:add_spawns");
            JsonObject spawner=new JsonObject();spawner.addProperty("type",id.toString());spawner.addProperty("weight",entry.weight);
            // Beta had no group-size entry fields: its spawn loop tried up to four, capped by the entity callback.
            spawner.addProperty("minCount",1);spawner.addProperty("maxCount",4);modifier.add("spawners",spawner);
            byte[] json=modifier.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/neoforge/biome_modifier/spawns/beta_"+suffix+".json",()->json);
        }
    }
    private static synchronized void warn(String message){if(WARNED.add(message))LOG.warn(message);}
}
