package legacyconnector.v1_7_10.com.falsepattern.endlessids.mixin.helpers;

/** EndlessIDs: block ids and metadata of a chunk section past the bits the 1.7.10 arrays hold. The methods that hand out its own storage arrays are not here. */
public interface SubChunkBlockHook {
    int eid$getBlockMask();

    int eid$getID(int x, int y, int z);

    void eid$setID(int x, int y, int z, int id);

    int eid$getMetadataMask();

    int eid$getMetadata(int x, int y, int z);

    void eid$setMetadata(int x, int y, int z, int meta);
}
