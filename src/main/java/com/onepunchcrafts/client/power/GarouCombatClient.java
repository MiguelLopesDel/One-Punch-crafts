package com.onepunchcrafts.client.power;

import com.onepunchcrafts.client.Keybinding;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.GarouCombatInputPacket;
import com.onepunchcrafts.network.packet.GarouCombatStatusPacket;
import com.onepunchcrafts.runtime.combat.GarouMovementMath;
import com.onepunchcrafts.minecraft.GarouFlightCollision;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static com.onepunchcrafts.network.packet.GarouCombatInputPacket.*;

/** Optional target assistance never rotates the camera or changes ordinary movement inputs. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class GarouCombatClient {
    private static int sequence, lastFlags = -1;
    private static long predictedDashUntil, statusTick;
    private static int airJumpsUsed;
    private static boolean jumpWasDown, requestAirJump, dashWasDown;
    private static boolean active, airDashUsed, predictedGravity, previousNoGravity;
    private static Vec3 predictedDashVelocity = Vec3.ZERO;
    private static GarouMovementMath.FlightForm previousForm = GarouMovementMath.FlightForm.NONE;
    private static LocalPlayer owner;
    private static GarouCombatStatusPacket status = new GarouCombatStatusPacket(-1, false, 0, false, false);

    private GarouCombatClient() {}

    public static void status(GarouCombatStatusPacket value) {
        status = value;
        var level = Minecraft.getInstance().level;
        statusTick = level == null ? 0 : level.getGameTime();
        if (predictedGravity) previousNoGravity = value.baseNoGravity();
        if (value.restrained()) {
            predictedDashUntil = 0;
            restoreGravity();
        }
    }

    private static boolean combatLift(long now) {
        return status.combatLiftTicks() > 0 && now >= statusTick
                && now - statusTick < Math.min(16, status.combatLiftTicks());
    }

    private static boolean restrained(long now) {
        return status.restrained() && now-statusTick < 12;
    }

    private static GarouMovementMath.FlightForm form(LocalPlayer player) {
        var tags=HelpUtility.getSkillData(player).getPowerState().tags();
        return GarouMovementMath.flightForm(tags.contains(GarouContent.TAG_COSMIC),
                tags.contains(GarouContent.MONSTER_STAGE_TAGS.get(2)) || tags.contains(GarouContent.MONSTER_STAGE_TAGS.get(3)));
    }

    private static void restoreGravity() {
        if (predictedGravity && owner != null) owner.setNoGravity(previousNoGravity);
        predictedGravity=false;
    }

    private static void predictGravity(LocalPlayer player, boolean enabled) {
        if (!enabled) { restoreGravity(); return; }
        if (!predictedGravity) previousNoGravity=statusTick>0 ? status.baseNoGravity() : player.isNoGravity();
        predictedGravity=true;
        player.setNoGravity(true);
        player.fallDistance=0;
    }

    public static boolean controlsTravel(LocalPlayer player) {
        return player==owner && predictedGravity && garou(player)
                && (form(player)!=GarouMovementMath.FlightForm.NONE || combatLift(player.level().getGameTime()))
                && !HelpUtility.getSkillData(player).getPowerState().tags().contains(GarouContent.TAG_ASCENDING)
                && GarouFlightCollision.environmentAllows(player) && !restrained(player.level().getGameTime());
    }

    /** Flight owns these inputs once airborne; vanilla must not add walking/jump impulses twice. */
    @SubscribeEvent public static void flightInputs(MovementInputUpdateEvent event) {
        Minecraft mc=Minecraft.getInstance();
        if (event.getEntity()!=mc.player || !garou(mc.player)) return;
        var player=mc.player;
        boolean jump=mc.options.keyJump.isDown();
        if(mc.screen==null && jump && !jumpWasDown && !player.onGround()
                && GarouFlightCollision.environmentAllows(player))requestAirJump=true;
        jumpWasDown=jump;
        boolean aerial=form(player)!=GarouMovementMath.FlightForm.NONE || combatLift(player.level().getGameTime());
        // Air jumps own Space here; do not let vanilla's double tap enable creative flight.
        if(!aerial && !player.onGround() && !player.getAbilities().flying
                && GarouFlightCollision.environmentAllows(player))event.getInput().jumping=false;
        boolean allowed=aerial && !HelpUtility.getSkillData(player).getPowerState().tags().contains(GarouContent.TAG_ASCENDING)
                && GarouFlightCollision.environmentAllows(player) && !restrained(player.level().getGameTime());
        boolean flight=allowed && (!player.onGround() || mc.options.keyJump.isDown()
                || player.level().getGameTime()<predictedDashUntil || (status.traversing() && player.level().getGameTime()-statusTick<8));
        if (!flight) return;
        event.getInput().forwardImpulse=0;
        event.getInput().leftImpulse=0;
        event.getInput().jumping=false;
        event.getInput().shiftKeyDown=false;
    }

    private static boolean garou(LocalPlayer player) {
        return player != null && player.isAlive()
                && HelpUtility.getSkillData(player).getPowerState().powerSetId().equals(GarouContent.POWER_SET);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player != owner) {
            restoreGravity();
            owner = player;
            // Keep the sequence monotonic across respawns in the same connection.
            lastFlags = -1;
            status = new GarouCombatStatusPacket(-1, false, 0, false, false);
            predictedDashUntil = 0;
            predictedDashVelocity = Vec3.ZERO;
            previousForm = GarouMovementMath.FlightForm.NONE;
            statusTick = 0;
            airDashUsed = false;
            airJumpsUsed=0; jumpWasDown=false; requestAirJump=false;
        }
        boolean queuedDash=false;
        while(Keybinding.INSTANCE.GAROU_DASH.consumeClick())queuedDash=true;
        boolean dashDown=Keybinding.INSTANCE.GAROU_DASH.isDown();
        // GLFW repeat events are discarded, including repeats left over after release.
        boolean dash=!dashWasDown && (dashDown || queuedDash);
        dashWasDown=dashDown;
        boolean target = Keybinding.INSTANCE.GAROU_TARGET.consumeClick();
        boolean pursue = Keybinding.INSTANCE.GAROU_PURSUIT.consumeClick();
        boolean heavy=Keybinding.INSTANCE.GAROU_HEAVY_ATTACK.consumeClick();
        if (!garou(player)) { restoreGravity(); active = false; lastFlags = -1; return; }
        var state = HelpUtility.getSkillData(player).getPowerState();
        if (mc.isPaused()) return;
        boolean controllable = mc.screen == null && !player.isSpectator() && !player.isPassenger()
                && !state.tags().contains(GarouContent.TAG_ASCENDING) && !restrained(player.level().getGameTime());
        int flags = controllable ? 0 : SUSPEND;
        if (controllable) {
            if (mc.options.keyUp.isDown()) flags |= FORWARD;
            if (mc.options.keyDown.isDown()) flags |= BACK;
            if (mc.options.keyLeft.isDown()) flags |= LEFT;
            if (mc.options.keyRight.isDown()) flags |= RIGHT;
            if (mc.options.keyJump.isDown()) flags |= JUMP;
            if (mc.options.keyShift.isDown()) flags |= DESCEND;
            if (Keybinding.INSTANCE.GAROU_GUARD.isDown()) flags |= GUARD;
            if (mc.options.keySprint.isDown()) flags |= BOOST;
            if (dashDown || dash) flags |= DASH_HELD;
            if (target) flags |= TARGET;
            if (pursue) flags |= PURSUE;
            if (heavy) flags |= HEAVY_ATTACK;
        }
        long now = player.level().getGameTime();
        if (player.onGround()) airDashUsed = false;
        boolean cosmic = state.tags().contains(GarouContent.TAG_COSMIC);
        var form = form(player);
        boolean aerial = form != GarouMovementMath.FlightForm.NONE;
        if(player.onGround() || !GarouFlightCollision.environmentAllows(player))airJumpsUsed=0;
        if(requestAirJump && controllable && !aerial && !combatLift(now) && !player.onGround()
                && airJumpsUsed<com.onepunchcrafts.minecraft.GarouPhysicality.airJumpLimit(player)) {
            flags|=AIR_JUMP;
            airJumpsUsed++;
            predictedDashUntil=0;
            com.onepunchcrafts.minecraft.GarouPhysicality.airJump(player);
        }
        requestAirJump=false;
        if (previousForm != form || !controllable) predictedDashUntil=0;
        previousForm=form;
        if (controllable && dash && now >= predictedDashUntil && (aerial || player.onGround() || !airDashUsed)) {
            float forward = ((flags & FORWARD) != 0 ? 1 : 0) - ((flags & BACK) != 0 ? 1 : 0);
            float strafe = ((flags & RIGHT) != 0 ? 1 : 0) - ((flags & LEFT) != 0 ? 1 : 0);
            float vertical = aerial ? ((flags & JUMP) != 0 ? 1 : 0) - ((flags & DESCEND) != 0 ? 1 : 0) : 0;
            flags|=DASH;
            var motion = GarouMovementMath.aimedDash(player.getYRot(), player.getXRot(), cosmic);
            predictedDashVelocity = new Vec3(motion.x(), motion.y(), motion.z());
            player.setDeltaMovement(GarouFlightCollision.clip(player, predictedDashVelocity,false));
            predictedDashUntil = now + 6;
            if (!player.onGround()) airDashUsed = true;
        }
        boolean lift = combatLift(now) && (flags & (DESCEND | SUSPEND)) == 0;
        boolean flying=(aerial || lift) && GarouFlightCollision.environmentAllows(player)
                && !state.tags().contains(GarouContent.TAG_ASCENDING) && !restrained(now)
                && (!player.onGround() || (flags & JUMP)!=0 || now<predictedDashUntil
                    || (status.traversing() && now-statusTick<8));
        predictGravity(player,flying);
        if (now<predictedDashUntil) {
            Vec3 safe=GarouFlightCollision.clip(player,predictedDashVelocity,false);
            if(safe.subtract(predictedDashVelocity).lengthSqr()>0.0001)predictedDashUntil=0;
            player.setDeltaMovement(safe);
        } else if (lift && !(status.traversing() && now-statusTick<8)) {
            Vec3 current = player.getDeltaMovement();
            player.setDeltaMovement(GarouFlightCollision.clip(player,
                    new Vec3(current.x, Math.max(0, current.y * 0.55), current.z), false));
        } else if (flying && !(status.traversing() && now-statusTick<8) && (flags & PURSUE)==0) {
            Vec3 current=player.getDeltaMovement();
            var flight=GarouMovementMath.flight(form,player.getYRot(),player.getXRot(),
                    axis(flags,FORWARD,BACK),axis(flags,RIGHT,LEFT),axis(flags,JUMP,DESCEND),
                    new GarouMovementMath.Vector(current.x,current.y,current.z),
                    (flags & BOOST)!=0,(flags & (GUARD|SUSPEND))!=0);
            player.setDeltaMovement(GarouFlightCollision.clip(player,new Vec3(flight.x(),flight.y(),flight.z())));
        }
        if (flags != lastFlags || now % 10 == 0 || !active) {
            NetworkRegister.sendToServer(new GarouCombatInputPacket(++sequence, flags));
            lastFlags = flags;
        }
        active = true;
    }

    /** An authoritative position correction ends the old burst instead of replaying it. */
    public static void positionCorrected() {
        if(owner!=null && predictedDashUntil>0 && garou(owner))owner.setDeltaMovement(Vec3.ZERO);
        predictedDashUntil=0;
        predictedDashVelocity=Vec3.ZERO;
    }

    private static float axis(int flags, int positive, int negative) {
        return ((flags & positive) != 0 ? 1 : 0) - ((flags & negative) != 0 ? 1 : 0);
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!garou(mc.player) || mc.screen != null || mc.options.hideGui) return;
        var keys = Keybinding.INSTANCE;
        int x = mc.getWindow().getGuiScaledWidth() / 2;
        int y = mc.getWindow().getGuiScaledHeight() - 69;
        var graphics = event.getGuiGraphics();
        Component controls = Component.translatable("hud.onepunchcrafts.garou.combat.controls",
                keys.GAROU_DASH.getTranslatedKeyMessage(), keys.GAROU_TARGET.getTranslatedKeyMessage(),
                keys.GAROU_PURSUIT.getTranslatedKeyMessage(), keys.GAROU_GUARD.getTranslatedKeyMessage());
        graphics.drawCenteredString(mc.font, controls, x, y, 0xFFCDD2DC);
        if (status.targetId() >= 0 && mc.level != null) {
            var target = mc.level.getEntity(status.targetId());
            if (target != null && target.isAlive()) {
                Component name = Component.translatable("hud.onepunchcrafts.garou.combat.target", target.getDisplayName(),
                        Math.round(mc.player.distanceTo(target)));
                graphics.drawCenteredString(mc.font, name, x, y - 12, 0xFFFFD27A);
            }
        }
        long elapsed = mc.level == null ? 0 : mc.level.getGameTime() - statusTick;
        if (status.guarding()) graphics.drawCenteredString(mc.font,
                Component.translatable(elapsed < status.parryTicks()
                        ? "hud.onepunchcrafts.garou.combat.parry" : "hud.onepunchcrafts.garou.combat.guard"),
                x, y - 24, 0xFF9FEAC3);
        else if (status.flying() && form(mc.player) != GarouMovementMath.FlightForm.NONE) graphics.drawCenteredString(mc.font,
                Component.translatable(form(mc.player)==GarouMovementMath.FlightForm.COSMIC
                        ? "hud.onepunchcrafts.garou.combat.flight.cosmic" : "hud.onepunchcrafts.garou.combat.flight.winged",
                        mc.options.keySprint.getTranslatedKeyMessage(),keys.GAROU_GUARD.getTranslatedKeyMessage(),
                        Math.round(mc.player.getDeltaMovement().length()*20)), x, y - 24, 0xFFB7CFFF);
    }
}
