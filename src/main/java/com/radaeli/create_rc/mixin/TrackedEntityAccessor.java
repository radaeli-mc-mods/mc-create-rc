package com.radaeli.create_rc.mixin;

import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The {@link ServerEntity} of an entity tracker, whose pairing data a remote viewer receives. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface TrackedEntityAccessor {
    @Accessor("serverEntity")
    ServerEntity createRc$serverEntity();

    /** Re-evaluates whether this player sees the entity, as vanilla does when either of them changes section. */
    @Invoker("updatePlayer")
    void createRc$updatePlayer(ServerPlayer player);
}
