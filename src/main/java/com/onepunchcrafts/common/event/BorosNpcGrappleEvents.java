package com.onepunchcrafts.common.event;

import com.onepunchcrafts.common.entity.BorosEntity;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Hostile holds end through their combat lifecycle, not the ordinary vehicle dismount key. */
@Mod.EventBusSubscriber(modid="onepunchcrafts")
public final class BorosNpcGrappleEvents {
    private BorosNpcGrappleEvents() {}
    @SubscribeEvent public static void dimension(net.minecraftforge.event.entity.EntityTravelToDimensionEvent event) {
        if(event.getEntity().getVehicle() instanceof BorosEntity boros)boros.interruptHold(event.getEntity());
    }
    @SubscribeEvent public static void dismount(EntityMountEvent event) {
        if(event.isDismounting() && !event.getEntityMounting().level().isClientSide
                && event.getEntityMounting().isAlive() && event.getEntityBeingMounted() instanceof BorosEntity boros
                && boros.holding(event.getEntityMounting()))event.setCanceled(true);
    }
}
