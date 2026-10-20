package com.onepunchcrafts.client.power;

import com.onepunchcrafts.minecraft.SaitamaExtremeSpeedSystem;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.SaitamaSpeedInputPacket;
import com.onepunchcrafts.runtime.combat.SaitamaTraversalMath;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Input is sent before local travel. No client-selected terrain coordinates or collision removal. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT)
public final class SaitamaClientSystem {
    private SaitamaClientSystem() {}
    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        var mc=Minecraft.getInstance();var player=mc.player;
        if(event.getEntity()!=player || !SaitamaExtremeSpeedSystem.active(player))return;
        int keys=0;var input=event.getInput();
        if(mc.screen==null) {
            if(input.forwardImpulse>0)keys|=1;if(input.forwardImpulse<0)keys|=2;
            if(input.leftImpulse>0)keys|=4;if(input.leftImpulse<0)keys|=8;
            if(input.jumping)keys|=16;if(input.shiftKeyDown)keys|=32;
        }
        var motion=player.getDeltaMovement();
        double y=SaitamaTraversalMath.ascent(motion.y,SaitamaExtremeSpeedSystem.submerged(player),
                (keys&16)!=0,(keys&32)!=0);
        if(y!=motion.y)player.setDeltaMovement(motion.x,y,motion.z);
        NetworkRegister.sendToServer(new SaitamaSpeedInputPacket(keys,player.getYRot()));
    }
}
