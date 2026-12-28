package legacyconnector.vb1_7_3.net.minecraft.block.entity;

/** Native vanilla spawner view. Setting a legacy entity name changes its native spawn data. */
public class MobSpawnerBlockEntity extends BlockEntity {
    /** The name set by the mod; null while the spawner still has the game's. */
    private String spawnedEntityId;
    private boolean changed;
    public MobSpawnerBlockEntity(){}
    public void setSpawnedEntityId(String id){spawnedEntityId=java.util.Objects.requireNonNull(id);changed=true;mcc$apply();}
    /** Beta's {@code getMobID}: the entity's registered name, for a spawner of the game its Beta name. */
    public String getSpawnedEntityId(){
        if(spawnedEntityId!=null)return spawnedEntityId;
        if(!(mcc$host instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner)||spawner.getLevel()==null)return "Pig";
        String id=spawner.saveWithoutMetadata(spawner.getLevel().registryAccess()).getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity").getStringOr("id", "");
        for(var info:org.kylebeep.legacyconnector.vb1_7_3.AnimalsB173.all())if(net.minecraft.world.entity.EntityType.getKey(info.type()).toString().equals(id))return info.registration().name();
        for(var info:org.kylebeep.legacyconnector.vb1_7_3.MobsB173.all())if(net.minecraft.world.entity.EntityType.getKey(info.type()).toString().equals(id))return info.registration().name();
        String name=org.kylebeep.legacyconnector.vb1_7_3.NativeEntityNamesB173.name(id);
        return name!=null?name:id.isEmpty()?"Pig":id;
    }
    public void mcc$apply(){
        if(!changed||!(mcc$host instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner))return;
        var level=spawner.getLevel()!=null?spawner.getLevel():world==null?null:world.mcc$level();if(level==null)return;
        net.minecraft.world.entity.EntityType<?> type=null;
        for(var info:org.kylebeep.legacyconnector.vb1_7_3.AnimalsB173.all())if(info.registration().name().equals(spawnedEntityId))type=info.type();
        for(var info:org.kylebeep.legacyconnector.vb1_7_3.MobsB173.all())if(info.registration().name().equals(spawnedEntityId))type=info.type();
        if(type==null)type=net.minecraft.world.entity.EntityType.byString(org.kylebeep.legacyconnector.vb1_7_3.NativeEntityNamesB173.nativeId(spawnedEntityId)).orElse(null);
        if(type==null){
            // Beta's spawner asked the entity list for a new one every time and did nothing while that answered null
            changed=false;org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("Beta spawner at {} names an entity nobody registered: {}",spawner.getBlockPos(),spawnedEntityId);
            return;
        }
        if(org.kylebeep.legacyconnector.vb1_7_3.WorldGenWritesB173.generation()){
            var lookup=level.registryAccess();var nbt=spawner.saveWithFullMetadata(lookup);var data=nbt.getCompoundOrEmpty("SpawnData");var entity=data.getCompoundOrEmpty("entity");entity.putString("id",net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());data.put("entity",entity);nbt.put("SpawnData",data);
            // Native SpawnerBlockEntity.loadAdditional passes its full Level into an updating callback.
            // BaseSpawner accepts null explicitly, preserving spawn parameters without requesting a generating chunk.
            spawner.getSpawner().load(null,spawner.getBlockPos(),nbt);
        }else {spawner.setEntityId(type,level.random);var pos=spawner.getBlockPos();var state=spawner.getBlockState();level.sendBlockUpdated(pos,state,state,3);}changed=false;
    }
}
