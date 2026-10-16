package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.client.render.GarouVfxRenderer;
import com.onepunchcrafts.network.NetworkRegister;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** One semantic event drives Garou's layered, client-side combat VFX. */
public final class GarouVfxPacket {
    public static final int MARTIAL_FLOW = 0;
    public static final int ADAPTATION = 1;
    public static final int MONSTERIZE = 2;
    public static final int COSMIC_AWAKENING = 3;
    public static final int COSMIC_AURA = 4;
    public static final int MARTIAL_APPROACH = 5;
    public static final int GAMMA_CHARGE = 6;
    public static final int GAMMA_BEAM = 7;
    public static final int JAB_IMPACT = 8;
    public static final int WATER_COMBO = 9;
    public static final int WHIRLWIND_CUTS = 10;
    public static final int CROSS_IMPACT = 11;
    public static final int SIDE_KICK_IMPACT = 12;
    public static final int UPPERCUT_IMPACT = 13;
    public static final int CROSS_FANG = 14;
    public static final int GOD_SLAYER = 15;
    public static final int MODE_SCAN = 16;
    public static final int NUCLEAR_CHARGE = 17;
    public static final int NUCLEAR_FISSION = 18;
    public static final int NUCLEAR_GRAVITY_CHARGE = 19;
    public static final int NUCLEAR_GRAVITY_IMPACT = 20;
    public static final int GRAVITY_KNUCKLE = 21;
    public static final int PORTAL = 22;
    public static final int PORTAL_STRIKE = 23;
    public static final int PORTAL_COMBO = 24;
    public static final int COSMIC_FEAR_BURST = 25;
    public static final int GAMMA_IMPACT = 26;
    public static final int COPIED_SERIOUS = 27;
    public static final int COSMIC_CALAMITY = 28;
    public static final int COSMIC_END = 29;
    public static final int COSMIC_AFTERIMAGE = 30;
    /** A thin limb-to-contact trace. Gameplay hitboxes never render this geometry. */
    public static final int STRIKE_TRAIL = 31;
    /** Starts the transformation cinematic; the later {@link #COSMIC_AWAKENING} marks its delivery. */
    public static final int COSMIC_ASCENSION = 32;

    public static final int WIND_SLASH_LEFT = 33;
    public static final int WIND_SLASH_RIGHT = 34;
    public static final int WIND_SLASH_LEVEL = 35;
    /** Cross Fang: the flowing stance opens (water on the left arm). */
    public static final int CROSS_FANG_FLOW = 36;
    /** Cross Fang: the assault starts; scale 1.5 when it pierces (the stance deflected a blow). */
    public static final int CROSS_FANG_ASSAULT = 37;
    /** Cross Fang: one assault blow landing, water or wind. */
    public static final int CROSS_FANG_WATER_HIT = 38;
    public static final int CROSS_FANG_CUT_HIT = 39;
    /** Cross Fang: the stance let a blow slide off. */
    public static final int CROSS_FANG_DEFLECT = 40;
    /** God Slayer storm: starts around the caster (scale: its radius). */
    public static final int GOD_SLAYER_STORM = 41;
    /** God Slayer storm: one blow, landing or not (scale: the blow's index). */
    public static final int GOD_SLAYER_BEAT = 42;
    /** God Slayer storm: a blow landing on someone (origin: the contact). */
    public static final int GOD_SLAYER_HIT = 43;
    /** God Slayer: the instant blow throwing everyone off (scale: the storm's radius). */
    public static final int GOD_SLAYER_FINISH = 44;
    /** God Slayer: the storm was broken by a stronger barrage; it ends at once. */
    public static final int GOD_SLAYER_BROKEN = 45;
    /** Gravity Knuckle: the field gathering around the caster's fist (follows the fist; scale: radius). */
    public static final int GRAVITY_CHARGE = 46;
    /** Gravity Knuckle: the singularity left where the punch landed (scale: its pull radius). */
    public static final int GRAVITY_WELL = 47;
    /** Gravity Knuckle: the singularity imploding (scale: the collapse radius). */
    public static final int GRAVITY_COLLAPSE = 48;

    private static final double BROADCAST_RANGE = 192.0;

    public final int casterId;
    public final Vec3 origin;
    public final Vec3 direction;
    public final float scale;
    public final int style;
    public final int lifeTicks;

    public GarouVfxPacket(int casterId, Vec3 origin, Vec3 direction, float scale, int style, int lifeTicks) {
        this.casterId = casterId;
        this.origin = origin;
        this.direction = direction;
        this.scale = scale;
        this.style = style;
        this.lifeTicks = lifeTicks;
    }

    public GarouVfxPacket(FriendlyByteBuf buf) {
        casterId = buf.readVarInt();
        origin = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        direction = new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
        scale = buf.readFloat();
        style = buf.readVarInt();
        lifeTicks = buf.readVarInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(casterId);
        buf.writeDouble(origin.x);
        buf.writeDouble(origin.y);
        buf.writeDouble(origin.z);
        buf.writeFloat((float) direction.x);
        buf.writeFloat((float) direction.y);
        buf.writeFloat((float) direction.z);
        buf.writeFloat(scale);
        buf.writeVarInt(style);
        buf.writeVarInt(lifeTicks);
    }

    public static void handle(GarouVfxPacket message, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                GarouVfxRenderer.addEffect(message.casterId, message.origin, message.direction,
                        message.scale, message.style, message.lifeTicks)));
        context.get().setPacketHandled(true);
    }

    public static void broadcast(ServerLevel level, GarouVfxPacket packet) {
        NetworkRegister.sendToNearby(level, packet.origin, BROADCAST_RANGE, packet);
    }
}
