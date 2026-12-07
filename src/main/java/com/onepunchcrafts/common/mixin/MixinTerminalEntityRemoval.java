package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.minecraft.TerminalEntityRemoval;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Preserve Entity.setRemoved's lifecycle without dispatching an overridden removal method. */
@Mixin(Entity.class)
public abstract class MixinTerminalEntityRemoval implements TerminalEntityRemoval {
    @Shadow private Entity.RemovalReason removalReason;
    @Shadow private EntityInLevelCallback levelCallback;

    @Unique
    @Override public void onepunchcrafts$finishRemoval() {
        Entity entity = (Entity) (Object) this;
        if (!(entity.level() instanceof ServerLevel) || entity instanceof Player || removalReason != null) return;
        removalReason = Entity.RemovalReason.KILLED;
        entity.stopRiding();
        for (Entity passenger : java.util.List.copyOf(entity.getPassengers())) passenger.stopRiding();
        // The manager callback owns ticking, tracking, UUID lookup and client removal packets.
        levelCallback.onRemove(Entity.RemovalReason.KILLED);
        entity.invalidateCaps();
    }
}
