package com.onepunchcrafts.client.power;

import com.onepunchcrafts.common.skills.boros.BorosPack;
import com.onepunchcrafts.minecraft.GarouFlightCollision;
import com.onepunchcrafts.network.packet.BorosFlightVfxPacket;
import com.onepunchcrafts.runtime.combat.BorosPropulsionMath;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static com.onepunchcrafts.runtime.combat.BorosPropulsionMath.*;

/** Full precision flight prediction: vanilla drag and clamped velocity packets must not run twice. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT)
public final class BorosFlightClient {
    private static LocalPlayer owner;
    private static Object world;
    private static long received;
    private static BorosFlightVfxPacket status;
    private static Vec3 velocity=Vec3.ZERO;
    private static double speed;
    private static boolean confirmedPassage;
    private static boolean processingMove;
    private static Vec3 preparedMove = Vec3.ZERO;
    private static com.onepunchcrafts.runtime.combat.BorosFlightRecoveryMath.State recovery=
            new com.onepunchcrafts.runtime.combat.BorosFlightRecoveryMath.State(0,0);
    private BorosFlightClient() {}
    public static void accept(BorosFlightVfxPacket packet) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || packet.actor()!=mc.player.getId())return;
        if(owner!=mc.player || world!=mc.level){
            owner=mc.player;world=mc.level;velocity=Vec3.ZERO;speed=0;
            recovery=new com.onepunchcrafts.runtime.combat.BorosFlightRecoveryMath.State(0,0);
        }
        confirmedPassage=false;
        status=packet;received=owner.level().getGameTime();
        if(!packet.active()){
            Vec3 motion=owner.getDeltaMovement();
            if(motion.length()>3)owner.setDeltaMovement(motion.normalize().scale(3));
            velocity=Vec3.ZERO;speed=0;
            recovery=new com.onepunchcrafts.runtime.combat.BorosFlightRecoveryMath.State(0,0);return;
        }
        // Large discrepancies include real protected-wall collisions and server corrections.
        if(velocity.subtract(packet.velocity()).lengthSqr()>9 || speed==0) {
            velocity=packet.velocity();speed=packet.speed();
        }
    }
    public static boolean controls(LocalPlayer player) {
        return player!=null && player==owner && player.level()==world && status!=null && status.active()
                && player.level().getGameTime()-received>=0 && player.level().getGameTime()-received<8 && player.isAlive() && !player.isSpectator()
                && !player.isPassenger() && !player.isFallFlying()
                && HelpUtility.getSkillData(player).getSkillPack() instanceof BorosPack;
    }
    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        if(event.getEntity() instanceof LocalPlayer player && controls(player)) {
            event.getInput().forwardImpulse=0;event.getInput().leftImpulse=0;
            event.getInput().jumping=false;event.getInput().shiftKeyDown=false;
        }
    }
    @SubscribeEvent public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.START || status==null || !status.active())return;
        var player=Minecraft.getInstance().player;
        if(!controls(player)) {
            if(player!=null && player==owner)player.setDeltaMovement(Vec3.ZERO);
            corrected();
        }
    }
    public static Vec3 travel(LocalPlayer player) {
        confirmedPassage=false;
        var mc=Minecraft.getInstance();
        int keys=0;
        if(mc.screen==null) {
            if(mc.options.keyUp.isDown())keys|=FORWARD;if(mc.options.keyDown.isDown())keys|=BACK;
            if(mc.options.keyLeft.isDown())keys|=LEFT;if(mc.options.keyRight.isDown())keys|=RIGHT;
            if(mc.options.keyJump.isDown())keys|=UP;if(mc.options.keyShift.isDown())keys|=DOWN;
            if(mc.options.keySprint.isDown())keys|=BOOST;
        }
        var next=BorosPropulsionMath.step(status.form(),player.getYRot(),player.getXRot(),keys,
                velocity.x,velocity.y,velocity.z,speed);
        speed=next.speed();velocity=new Vec3(next.x(),next.y(),next.z());
        // Prefer local collision; bridge stale shapes only on a fresh server-confirmed path.
        Vec3 allowed=GarouFlightCollision.clip(player,velocity,false);
        if (allowed.subtract(velocity).lengthSqr() > .005) {
            Vec3 confirmed = confirmedStep(player, velocity);
            if (confirmed.lengthSqr() > allowed.lengthSqr() && GarouFlightCollision.loadedPath(player, confirmed)) {
                allowed = confirmed;
                confirmedPassage = true;
            }
        }
        boolean obstructed=velocity.subtract(allowed).lengthSqr()>0.005 && (keys&63)!=0;
        var retry=com.onepunchcrafts.runtime.combat.BorosFlightRecoveryMath.step(recovery,obstructed);
        recovery=retry.state();
        if(retry.request()) {
            Vec3 center=player.getBoundingBox().getCenter().add(allowed)
                    .add(velocity.normalize().scale(0.65));
            com.onepunchcrafts.network.NetworkRegister.sendToServer(
                    new com.onepunchcrafts.network.packet.BorosFlightObstructionPacket(net.minecraft.core.BlockPos.containing(center)));
        }
        player.fallDistance=0;
        preparedMove=allowed;
        return allowed;
    }
    /** Never extend beyond the exact movement segment collision-checked by the server. */
    private static Vec3 confirmedStep(LocalPlayer player, Vec3 requested) {
        if (status == null || !controls(player)) return Vec3.ZERO;
        long age = player.level().getGameTime()-received;
        if (age < 0 || age > 2) return Vec3.ZERO;
        Vec3 segment = status.velocity();
        double length = segment.length();
        if (!Double.isFinite(length) || length < 1e-6 || length > 64) return Vec3.ZERO;
        Vec3 axis = segment.scale(1/length);
        Vec3 relative = player.position().subtract(status.passageOrigin());
        double progress = relative.dot(axis);
        if (!Double.isFinite(progress) || progress < 0 || progress > length
                || relative.subtract(axis.scale(progress)).lengthSqr() > .0025) return Vec3.ZERO;
        double forward = requested.dot(axis);
        if (!Double.isFinite(forward) || forward <= 0
                || requested.subtract(axis.scale(forward)).lengthSqr() > .0025) return Vec3.ZERO;
        return axis.scale(Math.min(forward, length-progress));
    }

    public static boolean confirmedPassage(LocalPlayer player) {
        return owner == player && confirmedPassage && controls(player);
    }

    public static void beginMove() { processingMove = true; }
    public static void endMove() { processingMove = false; }
    public static boolean processingMove(LocalPlayer player) {
        return processingMove && controls(player);
    }
    public static Vec3 preparedMove(LocalPlayer player) {
        return processingMove(player) ? preparedMove : Vec3.ZERO;
    }

    public static void corrected() {
        confirmedPassage=false;processingMove=false;preparedMove=Vec3.ZERO;
        velocity=Vec3.ZERO;speed=0;status=null;
        // Keep retry progress across position corrections while the movement key remains held.
    }
}
