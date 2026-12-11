package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;

import java.util.UUID;

/** A screen of one RCU that follows the server's snapshots: the home, the access screen and the upgrades menu. */
interface RcuSnapshotView {
    boolean isFor(UUID rcuId);

    void update(RcuAccessPayloads.Snapshot snapshot);
}
