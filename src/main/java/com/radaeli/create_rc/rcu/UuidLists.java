package com.radaeli.create_rc.rcu;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** Stores a set of player identities as a list of strings. Unparseable entries are dropped. */
final class UuidLists {
    private UuidLists() {
    }

    static ListTag write(Collection<UUID> ids) {
        ListTag list = new ListTag();
        for (UUID id : ids) {
            list.add(StringTag.valueOf(id.toString()));
        }
        return list;
    }

    static Set<UUID> read(ListTag list) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (int i = 0; i < list.size(); i++) {
            try {
                ids.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException malformed) {
                // A corrupted entry must not grant access, and it must not stop the others from loading.
            }
        }
        return ids;
    }
}
