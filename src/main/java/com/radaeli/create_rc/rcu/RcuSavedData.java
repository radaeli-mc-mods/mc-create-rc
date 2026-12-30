package com.radaeli.create_rc.rcu;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Optional;
import java.util.UUID;

/**
 * Persists the RCU index in the overworld's data storage ({@code data/create_rc_rcu_index.dat}).
 * Only identities, owners, access settings and last known locations are stored. Sessions and chunk
 * tickets are never written.
 */
public final class RcuSavedData extends SavedData {
    public static final String DATA_NAME = "create_rc_rcu_index";
    public static final SavedData.Factory<RcuSavedData> FACTORY =
            new SavedData.Factory<>(RcuSavedData::new, RcuSavedData::load);

    /**
     * Version 2 added the shared list, version 3 the last chunk of each sublevel, version 4 the identities retired
     * by merges, version 5 the antenna of each RCU, version 6 its GPS module, version 7 its name. Older files load
     * with an empty list, no chunks, no aliases, no antennas, no GPS and no names.
     */
    private static final int VERSION = 7;
    private static final String KEY_NAME = "Name";
    private static final String KEY_ANTENNA = "Antenna";
    private static final String KEY_GPS = "Gps";
    private static final String TAG_ALIASES = "Aliases";
    private static final String KEY_SURVIVOR = "Survivor";
    private static final String TAG_CHUNKS = "SublevelChunks";
    private static final String KEY_CHUNK_X = "ChunkX";
    private static final String KEY_CHUNK_Z = "ChunkZ";
    private static final String TAG_VERSION = "Version";
    private static final String TAG_ENTRIES = "Entries";
    private static final String KEY_ID = "Id";
    private static final String KEY_OWNER = "Owner";
    private static final String KEY_ACCESS_MODE = "AccessMode";
    private static final String KEY_ALLOWED = "AllowedPlayers";
    private static final String KEY_DIMENSION = "Dimension";
    private static final String KEY_X = "X";
    private static final String KEY_Y = "Y";
    private static final String KEY_Z = "Z";
    private static final String KEY_SUBLEVEL = "Sublevel";

    private final RcuIndex index;

    public RcuSavedData() {
        this(new RcuIndex());
    }

    private RcuSavedData(RcuIndex index) {
        this.index = index;
    }

    public RcuIndex index() {
        return index;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag entries = new ListTag();
        for (RcuEntry entry : index.entries()) {
            entries.add(writeEntry(entry));
        }
        ListTag chunks = new ListTag();
        index.lastChunks().forEach((sublevel, chunk) -> {
            CompoundTag chunkTag = new CompoundTag();
            chunkTag.putUUID(KEY_SUBLEVEL, sublevel);
            chunkTag.putString(KEY_DIMENSION, chunk.dimension());
            chunkTag.putInt(KEY_CHUNK_X, chunk.x());
            chunkTag.putInt(KEY_CHUNK_Z, chunk.z());
            chunks.add(chunkTag);
        });
        ListTag aliases = new ListTag();
        index.aliases().forEach((retired, survivor) -> {
            CompoundTag alias = new CompoundTag();
            alias.putUUID(KEY_ID, retired);
            alias.putUUID(KEY_SURVIVOR, survivor);
            aliases.add(alias);
        });
        tag.put(TAG_ALIASES, aliases);
        tag.putInt(TAG_VERSION, VERSION);
        tag.put(TAG_ENTRIES, entries);
        tag.put(TAG_CHUNKS, chunks);
        return tag;
    }

    static RcuSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        RcuIndex index = new RcuIndex();
        ListTag entries = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            readEntry(entries.getCompound(i)).ifPresent(entry -> index.put(entry));
        }
        ListTag chunks = tag.getList(TAG_CHUNKS, Tag.TAG_COMPOUND);
        for (int i = 0; i < chunks.size(); i++) {
            CompoundTag chunkTag = chunks.getCompound(i);
            if (chunkTag.hasUUID(KEY_SUBLEVEL)) {
                index.rememberChunk(chunkTag.getUUID(KEY_SUBLEVEL), new SublevelChunk(
                        chunkTag.getString(KEY_DIMENSION), chunkTag.getInt(KEY_CHUNK_X), chunkTag.getInt(KEY_CHUNK_Z)));
            }
        }
        // After the entries: retiring also drops an entry that should not have been saved beside its own alias.
        ListTag aliases = tag.getList(TAG_ALIASES, Tag.TAG_COMPOUND);
        for (int i = 0; i < aliases.size(); i++) {
            CompoundTag alias = aliases.getCompound(i);
            if (alias.hasUUID(KEY_ID) && alias.hasUUID(KEY_SURVIVOR)) {
                index.retire(alias.getUUID(KEY_ID), alias.getUUID(KEY_SURVIVOR));
            }
        }
        return new RcuSavedData(index);
    }

    static CompoundTag writeEntry(RcuEntry entry) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID(KEY_ID, entry.id());
        if (entry.owner() != null) {
            tag.putUUID(KEY_OWNER, entry.owner());
        }
        tag.putString(KEY_ACCESS_MODE, entry.accessMode().name());
        tag.put(KEY_ALLOWED, UuidLists.write(entry.allowedPlayers()));
        tag.putString(KEY_DIMENSION, entry.location().dimension());
        tag.putInt(KEY_X, entry.location().x());
        tag.putInt(KEY_Y, entry.location().y());
        tag.putInt(KEY_Z, entry.location().z());
        if (entry.sublevelId() != null) {
            tag.putUUID(KEY_SUBLEVEL, entry.sublevelId());
        }
        tag.putInt(KEY_ANTENNA, entry.antennaTier());
        tag.putBoolean(KEY_GPS, entry.gps());
        if (!entry.name().isEmpty()) {
            tag.putString(KEY_NAME, entry.name());
        }
        return tag;
    }

    static Optional<RcuEntry> readEntry(CompoundTag tag) {
        if (!tag.hasUUID(KEY_ID)) {
            return Optional.empty();
        }
        UUID owner = tag.hasUUID(KEY_OWNER) ? tag.getUUID(KEY_OWNER) : null;
        UUID sublevel = tag.hasUUID(KEY_SUBLEVEL) ? tag.getUUID(KEY_SUBLEVEL) : null;
        RcuLocation location = new RcuLocation(tag.getString(KEY_DIMENSION),
                tag.getInt(KEY_X), tag.getInt(KEY_Y), tag.getInt(KEY_Z));
        return Optional.of(new RcuEntry(tag.getUUID(KEY_ID), owner,
                AccessMode.fromSerializedName(tag.getString(KEY_ACCESS_MODE)),
                UuidLists.read(tag.getList(KEY_ALLOWED, Tag.TAG_STRING)), location, sublevel,
                new UpgradeMirror(tag.getInt(KEY_ANTENNA), tag.getBoolean(KEY_GPS)),
                RcuName.clean(tag.getString(KEY_NAME))));
    }
}
