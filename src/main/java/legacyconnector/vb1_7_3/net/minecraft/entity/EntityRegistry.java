package legacyconnector.vb1_7_3.net.minecraft.entity;

import java.util.*;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.vb1_7_3.ContentB173;

/** Beta's reflective entity-name registry, including registrations made after the map was obtained. */
public final class EntityRegistry {
    /** Vanilla identities already materialized by the Beta shim; registrations below may replace their names. */
    private static final Map<String,Class<?>> VANILLA=Map.ofEntries(
            Map.entry("Arrow",legacyconnector.vb1_7_3.net.minecraft.entity.projectile.ArrowEntity.class),
            Map.entry("Item",ItemEntity.class),
            Map.entry("Painting",legacyconnector.vb1_7_3.net.minecraft.entity.decoration.painting.PaintingEntity.class),
            Map.entry("Creeper",legacyconnector.vb1_7_3.net.minecraft.entity.mob.CreeperEntity.class),
            Map.entry("Zombie",legacyconnector.vb1_7_3.net.minecraft.entity.mob.ZombieEntity.class),
            Map.entry("Skeleton",legacyconnector.vb1_7_3.net.minecraft.entity.mob.SkeletonEntity.class),
            Map.entry("Ghast",legacyconnector.vb1_7_3.net.minecraft.entity.mob.GhastEntity.class),
            Map.entry("Slime",legacyconnector.vb1_7_3.net.minecraft.entity.mob.SlimeEntity.class),
            Map.entry("PigZombie",legacyconnector.vb1_7_3.net.minecraft.entity.mob.PigZombieEntity.class),
            Map.entry("Pig",legacyconnector.vb1_7_3.net.minecraft.entity.passive.PigEntity.class),
            Map.entry("Sheep",legacyconnector.vb1_7_3.net.minecraft.entity.passive.SheepEntity.class),
            Map.entry("Cow",legacyconnector.vb1_7_3.net.minecraft.entity.passive.CowEntity.class),
            Map.entry("Chicken",legacyconnector.vb1_7_3.net.minecraft.entity.passive.ChickenEntity.class),
            Map.entry("Squid",legacyconnector.vb1_7_3.net.minecraft.entity.passive.SquidEntity.class),
            Map.entry("Wolf",legacyconnector.vb1_7_3.net.minecraft.entity.passive.WolfEntity.class),
            Map.entry("Spider",legacyconnector.vb1_7_3.net.minecraft.entity.mob.SpiderEntity.class),
            Map.entry("Mob",LivingEntity.class),Map.entry("Monster",legacyconnector.vb1_7_3.net.minecraft.entity.mob.MonsterEntity.class),
            Map.entry("Boat",legacyconnector.vb1_7_3.net.minecraft.entity.vehicle.BoatEntity.class),
            Map.entry("Minecart",legacyconnector.vb1_7_3.net.minecraft.entity.vehicle.MinecartEntity.class),
            Map.entry("PrimedTnt",TntEntity.class),Map.entry("FallingSand",FallingBlockEntity.class));
    /** The network ids of Beta's own entities (no class here yet: Snowball 11, Giant 53). */
    private static final Map<String,Integer> VANILLA_IDS=Map.ofEntries(Map.entry("Item",1),Map.entry("Painting",9),Map.entry("Arrow",10),Map.entry("PrimedTnt",20),Map.entry("FallingSand",21),
            Map.entry("Minecart",40),Map.entry("Boat",41),Map.entry("Mob",48),Map.entry("Monster",49),Map.entry("Creeper",50),Map.entry("Skeleton",51),Map.entry("Spider",52),Map.entry("Zombie",54),Map.entry("Slime",55),Map.entry("Ghast",56),
            Map.entry("PigZombie",57),Map.entry("Pig",90),Map.entry("Sheep",91),Map.entry("Cow",92),Map.entry("Chicken",93),Map.entry("Squid",94),Map.entry("Wolf",95));
    /** Name to class. The four maps follow the registrations and take what a mod writes into them. */
    public static final Map<String,Class<?>> stringToClassMapping=new org.kylebeep.legacyconnector.vb1_7_3.LiveMapB173<>(()->{
        var out=new LinkedHashMap<String,Class<?>>(VANILLA);
        for(var registration:ContentB173.entities())out.put(registration.name(),registration.type());
        return out;
    });
    public static final Map<Class<?>,String> classToId=new org.kylebeep.legacyconnector.vb1_7_3.LiveMapB173<>(()->{
        var out=new LinkedHashMap<Class<?>,String>();
        VANILLA.forEach((name,type)->out.put(type,name));
        for(var registration:ContentB173.entities())out.put(registration.type(),registration.name());
        return out;
    });
    public static final Map<Integer,Class<?>> rawIdToClass=new org.kylebeep.legacyconnector.vb1_7_3.LiveMapB173<>(()->{
        var out=new LinkedHashMap<Integer,Class<?>>();
        VANILLA_IDS.forEach((name,id)->out.put(id,VANILLA.get(name)));
        for(var registration:ContentB173.entities())out.put(registration.id(),registration.type());
        return out;
    });
    public static final Map<Class<?>,Integer> classToRawId=new org.kylebeep.legacyconnector.vb1_7_3.LiveMapB173<>(()->{
        var out=new LinkedHashMap<Class<?>,Integer>();
        VANILLA_IDS.forEach((name,id)->out.put(VANILLA.get(name),id));
        for(var registration:ContentB173.entities())out.put(registration.type(),registration.id());
        return out;
    });
    /** Original obfuscated and MCP field aliases used by ModLoader.getPrivateValue callers. */
    public static final Map<String,Class<?>> idToClass=stringToClassMapping,a=stringToClassMapping,field_1611_a=stringToClassMapping;
    /** Beta's {@code EntityList.createEntityByName}: a new entity of the class registered under the name, or null. */
    public static Entity create(String name,legacyconnector.vb1_7_3.net.minecraft.world.World world){
        Class<?> type=stringToClassMapping.get(name);
        if(type==null)return null;
        try{return (Entity)Declared.publicConstructor(type,legacyconnector.vb1_7_3.net.minecraft.world.World.class).newInstance(world);}
        catch(ReflectiveOperationException|RuntimeException | LinkageError error){org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(type,"the entity could not be made",error);return null;}
    }
    /** Original class-to-name query: exact registered class, original case, null for unknown classes. */
    public static String getId(Entity entity){
        Class<?> type=entity.getClass();
        var registrations=ContentB173.entities();
        for(int i=registrations.size()-1;i>=0;i--){var registration=registrations.get(i);if(registration.type()==type)return registration.name();}
        for(var entry:VANILLA.entrySet())if(entry.getValue()==type)return entry.getKey();
        return org.kylebeep.legacyconnector.vb1_7_3.NativeEntityNamesB173.ordinary(entity);
    }
    private EntityRegistry(){}
}
