package com.radaeli.create_rc.fpv.stream;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.AbstractList;
import java.util.List;

/**
 * The players of a chunk, as {@code ChunkHolder} sees them, for a chunk that a remote viewer also receives. It
 * holds exactly the real players, but is never empty, so the chunk's changes are built even when nobody is
 * near it; and it carries the chunk, so that the broadcast can forward a copy to the remote viewers.
 */
public final class WatchedPlayers extends AbstractList<ServerPlayer> {
    private final List<ServerPlayer> players;
    private final Level level;
    private final long chunk;

    public WatchedPlayers(List<ServerPlayer> players, Level level, long chunk) {
        this.players = players;
        this.level = level;
        this.chunk = chunk;
    }

    public Level level() {
        return level;
    }

    public long chunk() {
        return chunk;
    }

    @Override
    public ServerPlayer get(int index) {
        return players.get(index);
    }

    @Override
    public int size() {
        return players.size();
    }

    /** Watched by a remote viewer: never empty, so the changes are built and broadcast. */
    @Override
    public boolean isEmpty() {
        return false;
    }
}
