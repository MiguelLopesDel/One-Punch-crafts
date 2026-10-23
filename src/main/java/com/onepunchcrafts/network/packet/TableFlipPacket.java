package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.client.render.TableFlipRenderer;
import com.onepunchcrafts.runtime.combat.SeriousTableFlip;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serious Table Flip, server to clients:
 * <ul>
 *   <li>PREPARE, as Saitama grips: the plan and the slab's first layer, so the client builds the pieces'
 *       meshes while he holds. Blocks go as the disc's columns in {@link SeriousTableFlip#columns} order,
 *       each a count and then, per block, its height above the plan's ground and its index in the palette
 *       of block state ids. The fragments come from the same blocks and seed on both sides.</li>
 *   <li>LAYER, each time holding takes the slab a layer deeper: that layer's blocks, the same way.</li>
 *   <li>LIFT, sent before the slab's chunks are resent emptied: the pieces take over from the blocks.</li>
 *   <li>LAND, sent after the chunks that received a landing are resent: those pieces stop being drawn.</li>
 *   <li>ORBIT, in place of LIFT for the orbit throw (OrbitTableFlip): the pieces shoot up out of sight.</li>
 *   <li>DEPART, to each rider just before being moved onto the islands: the lift's game time for the sky,
 *       and no loading screen for the move.</li>
 *   <li>HOME, to a rider just before being sent back above the hole (dropped: alone, before the rest).</li>
 *   <li>FALL_BACK, at the return: the pieces come back down, from the return tick.</li>
 * </ul>
 */
public class TableFlipPacket {
    public static final byte PREPARE = 0, LIFT = 1, LAND = 2, LAYER = 3, ORBIT = 4, DEPART = 5, HOME = 6, FALL_BACK = 7;

    public final byte kind;
    public final int flip;
    public final SeriousTableFlip.Plan plan;
    /** PREPARE and LAYER: block state ids. */
    public final int[] palette;
    /** PREPARE and LAYER: blocks per column, then per block its height above the ground and palette index. */
    public final int[] counts;
    public final byte[] heights;
    public final int[] states;
    /** LAND: the fragments that came down. */
    public final int[] fragments;
    /** DEPART and HOME: the game time of the lift. */
    public final long time;
    /** HOME: dropped off the islands, before the return. */
    public final boolean dropped;

    private TableFlipPacket(byte kind, int flip, SeriousTableFlip.Plan plan, int[] palette, int[] counts, byte[] heights,
                            int[] states, int[] fragments) {
        this(kind, flip, plan, palette, counts, heights, states, fragments, 0, false);
    }

    private TableFlipPacket(byte kind, int flip, SeriousTableFlip.Plan plan, int[] palette, int[] counts, byte[] heights,
                            int[] states, int[] fragments, long time, boolean dropped) {
        this.kind = kind;
        this.flip = flip;
        this.plan = plan;
        this.palette = palette;
        this.counts = counts;
        this.heights = heights;
        this.states = states;
        this.fragments = fragments;
        this.time = time;
        this.dropped = dropped;
    }

    public static TableFlipPacket prepare(int flip, SeriousTableFlip.Plan plan, int[] palette, int[] counts, byte[] heights, int[] states) {
        return new TableFlipPacket(PREPARE, flip, plan, palette, counts, heights, states, null);
    }

    public static TableFlipPacket layer(int flip, int[] palette, int[] counts, byte[] heights, int[] states) {
        return new TableFlipPacket(LAYER, flip, null, palette, counts, heights, states, null);
    }

    public static TableFlipPacket lift(int flip) { return new TableFlipPacket(LIFT, flip, null, null, null, null, null, null); }

    public static TableFlipPacket orbit(int flip) { return new TableFlipPacket(ORBIT, flip, null, null, null, null, null, null); }

    public static TableFlipPacket depart(int flip, long liftTime) {
        return new TableFlipPacket(DEPART, flip, null, null, null, null, null, null, liftTime, false);
    }

    public static TableFlipPacket home(int flip, long liftTime, boolean dropped) {
        return new TableFlipPacket(HOME, flip, null, null, null, null, null, null, liftTime, dropped);
    }

    public static TableFlipPacket fallBack(int flip) { return new TableFlipPacket(FALL_BACK, flip, null, null, null, null, null, null); }

    public static TableFlipPacket land(int flip, int[] fragments) {
        return new TableFlipPacket(LAND, flip, null, null, null, null, null, fragments);
    }

    public TableFlipPacket(FriendlyByteBuf buf) {
        kind = buf.readByte();
        flip = buf.readVarInt();
        if (kind == PREPARE || kind == LAYER) {
            plan = kind == PREPARE ? new SeriousTableFlip.Plan(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readLong()) : null;
            palette = buf.readVarIntArray();
            counts = buf.readVarIntArray();
            heights = buf.readByteArray();
            states = buf.readVarIntArray();
            fragments = null;
            time = 0;
            dropped = false;
        } else {
            plan = null;
            palette = counts = states = null;
            heights = null;
            fragments = kind == LAND ? buf.readVarIntArray() : null;
            time = kind == DEPART || kind == HOME ? buf.readLong() : 0;
            dropped = kind == HOME && buf.readBoolean();
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(kind);
        buf.writeVarInt(flip);
        if (kind == PREPARE || kind == LAYER) {
            if (kind == PREPARE) {
                buf.writeDouble(plan.cx());
                buf.writeDouble(plan.cy());
                buf.writeDouble(plan.cz());
                buf.writeDouble(plan.fx());
                buf.writeDouble(plan.fz());
                buf.writeLong(plan.seed());
            }
            buf.writeVarIntArray(palette);
            buf.writeVarIntArray(counts);
            buf.writeByteArray(heights);
            buf.writeVarIntArray(states);
        } else if (kind == LAND) buf.writeVarIntArray(fragments);
        else if (kind == DEPART || kind == HOME) {
            buf.writeLong(time);
            if (kind == HOME) buf.writeBoolean(dropped);
        }
    }

    public static void handle(TableFlipPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TableFlipRenderer.receive(msg)));
        ctx.get().setPacketHandled(true);
    }
}
