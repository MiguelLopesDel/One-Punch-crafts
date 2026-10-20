package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.common.entity.BorosEntity;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.BorosThrowVfxPacket;
import com.onepunchcrafts.runtime.combat.BorosThrowRules;
import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.WeakHashMap;

/** Prepares terrain before the victim's own movement; never attaches or teleports the victim. */
@Mod.EventBusSubscriber(modid="onepunchcrafts")
public final class BorosThrowSystem {
    private static final class Flight {
        final BorosEntity owner;final Vec3 origin,launch;int age,lastImpact=-8;long lastTick=Long.MIN_VALUE;
        Flight(BorosEntity owner,LivingEntity victim,Vec3 launch){this.owner=owner;this.origin=victim.position();this.launch=launch;}
    }
    private static final WeakHashMap<LivingEntity,Flight> ACTIVE=new WeakHashMap<>();
    public static boolean active(LivingEntity victim){return ACTIVE.containsKey(victim);}
    public static void start(BorosEntity owner,LivingEntity victim,Vec3 launch) {
        Flight flight=new Flight(owner,victim,launch);ACTIVE.put(victim,flight);advance(victim,flight);
    }
    private static void finish(LivingEntity victim,Flight f) {
        ACTIVE.remove(victim);victim.setDeltaMovement(victim.getDeltaMovement().scale(.25));victim.hurtMarked=true;
        if(victim.level() instanceof ServerLevel level)NetworkRegister.sendToNearby(level,victim.position(),128,
                new BorosThrowVfxPacket(victim.getId(),victim.position(),f.launch,f.age,true,java.util.List.of()));
    }
    private static void advance(LivingEntity victim,Flight f) {
        if(!(victim.level() instanceof ServerLevel level) || victim.level()!=f.owner.level() || !victim.isAlive()
                || !f.owner.isAlive() || victim.isPassenger() || f.age>=BorosThrowRules.TICKS
                || victim.isSpectator() || victim instanceof net.minecraft.world.entity.player.Player p && p.isCreative()) {finish(victim,f);return;}
        if(f.lastTick==level.getGameTime())return;
        f.lastTick=level.getGameTime();
        V intended=BorosThrowRules.velocity(new V(f.launch.x,f.launch.y,f.launch.z),f.age);
        Vec3 motion=new Vec3(intended.x(),intended.y(),intended.z());
        if(victim.position().add(motion).distanceToSqr(f.origin)>BorosThrowRules.MAX_DISTANCE*BorosThrowRules.MAX_DISTANCE) {finish(victim,f);return;}
        var prepared=BorosNpcTerrain.prepareThrow(f.owner,victim,motion);
        if(prepared.motion().lengthSqr()<.01 || prepared.motion().length()<motion.length()*.35){finish(victim,f);return;}
        victim.setDeltaMovement(prepared.motion());victim.hurtMarked=true;victim.fallDistance=0;
        if(prepared.broken()>0 && f.age-f.lastImpact>=8) {
            f.lastImpact=f.age;BorosNpcCombat.strikeVfx(f.owner,victim,4);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,victim.getX(),victim.getY()+.8,victim.getZ(),8,.5,.4,.5,.15);
        }
        if(f.age%2==0)NetworkRegister.sendToNearby(level,victim.position(),128,
                new BorosThrowVfxPacket(victim.getId(),victim.position(),f.launch,f.age,false,prepared.debris()));
        f.age++;
    }
    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event) {
        LivingEntity victim=event.getEntity();if(victim.level().isClientSide)return;
        Flight flight=ACTIVE.get(victim);if(flight!=null)advance(victim,flight);
    }
    private BorosThrowSystem() {}
}
