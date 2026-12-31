package legacyconnector.v1_12_2.net.minecraft.world.storage;

/** 1.12.2 world info of a secondary dimension: reads through to the overworld's info; its setters change nothing. */
public class DerivedWorldInfo extends WorldInfo {
    private final WorldInfo delegate;

    public DerivedWorldInfo(WorldInfo worldInfoIn) {
        super(); // empty, as 1.12.2: what is not overridden here (border, clear weather, generator options) is this object's own
        this.delegate = worldInfoIn;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound cloneNBTCompound(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound nbt) {
        return delegate.cloneNBTCompound(nbt);
    }

    @Override
    public void setDimensionData(int dimension, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        delegate.setDimensionData(dimension, tag);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getDimensionData(int dimension) {
        return delegate.getDimensionData(dimension);
    }

    public void setServerInitialized(boolean initializedIn) {
    }

    // 1.12's DerivedWorldInfo ignored these writes: the overworld owns time, weather and spawn

    @Override
    public void setSpawnX(int x) {
    }

    @Override
    public void setSpawnY(int y) {
    }

    @Override
    public void setSpawnZ(int z) {
    }

    @Override
    public void setWorldTotalTime(long time) {
    }

    @Override
    public void setWorldTime(long time) {
    }

    @Override
    public void setWorldName(String name) {
    }

    @Override
    public void setSaveVersion(int version) {
    }

    @Override
    public void setThundering(boolean value) {
    }

    @Override
    public void setThunderTime(int time) {
    }

    @Override
    public void setRaining(boolean value) {
    }

    @Override
    public void setRainTime(int time) {
    }

    @Override
    public void setMapFeaturesEnabled(boolean enabled) {
    }

    @Override
    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
    }

    @Override
    public void setHardcore(boolean value) {
    }

    @Override
    public void setTerrainType(legacyconnector.v1_12_2.net.minecraft.world.WorldType type) {
    }

    @Override
    public void setAllowCommands(boolean allow) {
    }

    @Override
    public void setDifficulty(legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty value) {
    }

    @Override
    public void setDifficultyLocked(boolean locked) {
    }

    public void setSpawn(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos spawnPoint) {
    }

    // the wrapped info may be a mod's own class: what it answers now, not what the copy found
    @Override
    public long getSeed() {
        return delegate.getSeed();
    }

    @Override
    public int getSpawnX() {
        return delegate.getSpawnX();
    }

    @Override
    public int getSpawnY() {
        return delegate.getSpawnY();
    }

    @Override
    public int getSpawnZ() {
        return delegate.getSpawnZ();
    }

    @Override
    public long getWorldTotalTime() {
        return delegate.getWorldTotalTime();
    }

    @Override
    public long getWorldTime() {
        return delegate.getWorldTime();
    }

    @Override
    public long getSizeOnDisk() {
        return delegate.getSizeOnDisk();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getPlayerNBTTagCompound() {
        return delegate.getPlayerNBTTagCompound();
    }

    @Override
    public String getWorldName() {
        return delegate.getWorldName();
    }

    @Override
    public int getSaveVersion() {
        return delegate.getSaveVersion();
    }

    @Override
    public long getLastTimePlayed() {
        return delegate.getLastTimePlayed();
    }

    @Override
    public boolean isThundering() {
        return delegate.isThundering();
    }

    @Override
    public int getThunderTime() {
        return delegate.getThunderTime();
    }

    @Override
    public boolean isRaining() {
        return delegate.isRaining();
    }

    @Override
    public int getRainTime() {
        return delegate.getRainTime();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.GameType getGameType() {
        return delegate.getGameType();
    }

    @Override
    public boolean isMapFeaturesEnabled() {
        return delegate.isMapFeaturesEnabled();
    }

    @Override
    public boolean isHardcoreModeEnabled() {
        return delegate.isHardcoreModeEnabled();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.WorldType getTerrainType() {
        return delegate.getTerrainType();
    }

    @Override
    public boolean areCommandsAllowed() {
        return delegate.areCommandsAllowed();
    }

    @Override
    public boolean isInitialized() {
        return delegate.isInitialized();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.GameRules getGameRulesInstance() {
        return delegate.getGameRulesInstance();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty getDifficulty() {
        return delegate.getDifficulty();
    }

    @Override
    public boolean isDifficultyLocked() {
        return delegate.isDifficultyLocked();
    }
}
