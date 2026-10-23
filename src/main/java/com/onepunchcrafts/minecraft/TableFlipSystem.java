package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.common.nuclear.BlastTerrainBatch;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.TableFlipPacket;
import com.onepunchcrafts.runtime.combat.OrbitTableFlip;
import com.onepunchcrafts.runtime.combat.SeriousTableFlip;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Serious Table Flip in the world (geometry and motion in {@link SeriousTableFlip}). Pressing Z grips the
 * ground; while it is held the slab grows a layer deeper every {@link SeriousTableFlip#LAYER_TICKS}, each
 * layer read and sent to the clients, which build its pieces' meshes as he holds. Letting go throws it:
 * the blocks leave the world in one section-level write and the clients draw the pieces instead. No piece
 * is an entity: the server only follows the closed-form motion to decide where each one comes down, writes
 * its blocks there as rubble, and strikes whoever a piece passes through.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts")
public final class TableFlipSystem {
    /** Clients this far from the disc see the flip. */
    private static final double RANGE = 384;
    /** Pieces smaller than this turn to dust where they land instead of rubble. */
    private static final int RUBBLE_BLOCKS = 3;
    /** A creature is struck by the falling slab at most this often. */
    private static final int HIT_INTERVAL = 10;
    /** Saitama loses his grip if he is moved this far from where he took it. */
    private static final double GRIP_SLACK = 2;
    /** Held this long past the deepest layer (or the release never arrived), he throws anyway. */
    private static final int HOLD_LIMIT = 100;

    private static int nextId;
    private static final Map<UUID, Flip> GRIPPING = new HashMap<>();
    private static final List<Flip> FLYING = new ArrayList<>();
    /** When each Saitama last threw. */
    private static final Map<UUID, Long> LAST_LIFT = new HashMap<>();

    private static final class Flip {
        final int id = ++nextId;
        final ServerLevel level;
        final UUID actor;
        final Vec3 gripAt;
        final SeriousTableFlip.Fracture fracture;
        final List<BlockState> states = new ArrayList<>();
        final List<Boolean> landed = new ArrayList<>();
        final Map<Entity, Long> lastHit = new IdentityHashMap<>();
        final long startTick;
        /** Per disc column, per layer below the ground (index -band - 1): its fragment's key, 0 until worked out. */
        final long[][] columnKeys;
        /** Per fragment key: the layers held at which it is taken. */
        final Map<Long, Integer> takenFrom = new HashMap<>();
        int layers;
        /** Thrown to orbit (OrbitTableFlip): the big pieces become islands in TableFlipOrbit's arena. */
        boolean orbit;
        /** Where the orbit throw's pieces go, once the slab is complete. */
        OrbitTableFlip.Layout layout;
        boolean released;
        long liftTick;
        int remaining;

        Flip(ServerLevel level, ServerPlayer actor, SeriousTableFlip.Plan plan) {
            this.level = level;
            this.actor = actor.getUUID();
            this.gripAt = actor.position();
            this.fracture = new SeriousTableFlip.Fracture(plan);
            this.startTick = level.getGameTime();
            this.columnKeys = new long[SeriousTableFlip.columns(plan).size()][SeriousTableFlip.MAX_DEPTH / SeriousTableFlip.BAND];
        }

        SeriousTableFlip.Plan plan() { return fracture.plan(); }
        Vec3 centre() { return new Vec3(plan().cx(), plan().cy(), plan().cz()); }
    }

    private TableFlipSystem() {}

    /**
     * Z pressed: he crouches and grips the ground ahead, and the slab's first layer is read and sent. With
     * `orbit`, the throw goes so high the fall takes seven minutes (TableFlipOrbit).
     */
    public static void grip(ServerPlayer actor, boolean orbit) {
        if (GRIPPING.containsKey(actor.getUUID())) return;
        // a repeat of the press that just threw, still arriving: the heave is not over
        Long thrown = LAST_LIFT.get(actor.getUUID());
        if (thrown != null && actor.serverLevel().getGameTime() - thrown < SeriousTableFlip.HEAVE_TICKS) return;
        ServerLevel level = actor.serverLevel();
        BlockPos feet = actor.blockPosition();
        int ground = Integer.MIN_VALUE;
        for (int y = feet.getY(); y > feet.getY() - 6 && ground == Integer.MIN_VALUE; y--) {
            BlockPos below = new BlockPos(feet.getX(), y - 1, feet.getZ());
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) ground = y;
        }
        if (ground == Integer.MIN_VALUE) {
            actor.displayClientMessage(Component.translatable("technique.saitama.serious_table_flip.no_ground"), true);
            return;
        }
        Vec3 look = actor.getLookAngle();
        double fx = look.x, fz = look.z;
        if (Math.hypot(fx, fz) < 1e-3) {
            float yaw = actor.getYRot() * (float) (Math.PI / 180);
            fx = -Math.sin(yaw);
            fz = Math.cos(yaw);
        }
        Flip flip = new Flip(level, actor,
                SeriousTableFlip.Plan.ahead(actor.getX(), ground, actor.getZ(), fx, fz, level.getRandom().nextLong()));
        GRIPPING.put(actor.getUUID(), flip);
        flip.orbit = orbit && TableFlipOrbit.prepare(flip.id, level, flip.plan(), flip.startTick);
        grow(flip);
        GarouAnimation.play(actor, "saitama_table_flip_grip", SeriousTableFlip.GRIP_TICKS + HOLD_LIMIT
                + SeriousTableFlip.LAYER_TICKS * SeriousTableFlip.MAX_DEPTH / SeriousTableFlip.BAND);
        level.playSound(null, actor.blockPosition(), SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 2, 0.5f);
    }

    /** Z let go: the slab is thrown as soon as the crouch has gripped. */
    public static void release(ServerPlayer actor) {
        Flip flip = GRIPPING.get(actor.getUUID());
        if (flip != null) flip.released = true;
    }

    /** Takes the slab a layer deeper: reads the blocks the layer adds and sends them. */
    private static void grow(Flip flip) {
        ServerLevel level = flip.level;
        var plan = flip.plan();
        var sites = flip.fracture.sites();
        int layers = flip.layers + 1;
        int ground = (int) Math.floor(plan.cy());
        var columns = SeriousTableFlip.columns(plan);
        int[] counts = new int[columns.size()];
        List<int[]> blocks = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int c = 0; c < columns.size(); c++) {
            int x = columns.get(c)[0], z = columns.get(c)[1];
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            // the layers below the ground, deepest first, then (on the first layer) everything above it;
            // a fragment depends only on the column and the layer, so each is worked out once per hold
            for (int band = -SeriousTableFlip.depth(layers) / SeriousTableFlip.BAND; band < 0; band++) {
                long key = flip.columnKeys[c][-band - 1];
                if (key == 0) key = flip.columnKeys[c][-band - 1] =
                        SeriousTableFlip.fragmentOf(sites, x, SeriousTableFlip.bandBottom(plan, band), z);
                long k = key;
                if (flip.takenFrom.computeIfAbsent(k, ignored -> SeriousTableFlip.takenFrom(sites, k)) != layers) continue;
                int bottom = SeriousTableFlip.bandBottom(plan, band);
                for (int y = bottom; y < bottom + SeriousTableFlip.BAND; y++) capture(level, pos.set(x, y, z), ground, blocks, states, counts, c);
            }
            if (layers > 1) continue;
            int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            int top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), surface + SeriousTableFlip.MAX_STANDING);
            for (int y = ground; y < top; y++) capture(level, pos.set(x, y, z), ground, blocks, states, counts, c);
        }
        flip.layers = layers;
        var made = flip.fracture.add(blocks.toArray(int[][]::new));
        flip.states.addAll(states);
        for (int i = 0; i < made.size(); i++) flip.landed.add(false);
        flip.remaining += made.size();

        Map<BlockState, Integer> palette = new HashMap<>();
        List<Integer> ids = new ArrayList<>();
        int[] indices = new int[blocks.size()];
        byte[] heights = new byte[blocks.size()];
        for (int i = 0; i < indices.length; i++) {
            indices[i] = palette.computeIfAbsent(states.get(i), s -> { ids.add(Block.getId(s)); return ids.size() - 1; });
            heights[i] = (byte) (blocks.get(i)[1] - ground);
        }
        int[] paletteIds = ids.stream().mapToInt(Integer::intValue).toArray();
        send(flip, layers == 1 ? TableFlipPacket.prepare(flip.id, plan, paletteIds, counts, heights, indices)
                : TableFlipPacket.layer(flip.id, paletteIds, counts, heights, indices));
        crack(flip);
    }

    private static void capture(ServerLevel level, BlockPos pos, int ground, List<int[]> blocks, List<BlockState> states,
                                int[] counts, int column) {
        int y = pos.getY();
        if (y - ground < Byte.MIN_VALUE || y - ground > Byte.MAX_VALUE || level.isOutsideBuildHeight(y)) return;
        BlockState state = level.getBlockState(pos);
        if (!liftable(state)) return;
        blocks.add(new int[]{pos.getX(), y, pos.getZ()});
        states.add(state);
        counts[column]++;
    }

    /** The ground cracks around the disc's rim as the grip goes deeper. */
    private static void crack(Flip flip) {
        var plan = flip.plan();
        ServerLevel level = flip.level;
        int points = 48;
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / points;
            double x = plan.cx() + Math.cos(a) * SeriousTableFlip.RADIUS, z = plan.cz() + Math.sin(a) * SeriousTableFlip.RADIUS;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
            BlockState under = level.getBlockState(new BlockPos(bx, y - 1, bz));
            if (under.isAir()) continue;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), x, y + 0.1, z,
                    6 + flip.layers * 3, 1.2, 0.1, 1.2, 0.2);
        }
        level.playSound(null, plan.cx(), plan.cy(), plan.cz(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                1.5f + flip.layers * 0.5f, 0.45f);
        if (level.getPlayerByUUID(flip.actor) instanceof ServerPlayer actor)
            level.playSound(null, actor.blockPosition(), SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 2, 0.4f);
    }

    /** What the slab takes along: no air, no loose fluid, nothing unbreakable, nothing holding a block entity. */
    private static boolean liftable(BlockState state) {
        return !state.isAir() && !(state.getBlock() instanceof LiquidBlock) && state.getBlock().defaultDestroyTime() >= 0
                && !state.hasBlockEntity();
    }

    /** The heave: the slab leaves the world, the pieces take over, and whoever stood on it is thrown up with it. */
    private static void lift(Flip flip, ServerPlayer actor) {
        ServerLevel level = flip.level;
        var plan = flip.plan();
        flip.liftTick = level.getGameTime();
        LAST_LIFT.put(actor.getUUID(), flip.liftTick);
        GarouAnimation.play(actor, "saitama_table_flip", SeriousTableFlip.HEAVE_TICKS);
        if (flip.orbit) {
            flip.layout = new OrbitTableFlip.Layout(flip.fracture);
            flip.orbit = TableFlipOrbit.open(flip.id, flip.fracture, flip.layout, flip.states, actor, flip.liftTick);
        }
        // before the emptied chunks, so the pieces are drawn before the blocks disappear
        send(flip, flip.orbit ? TableFlipPacket.orbit(flip.id) : TableFlipPacket.lift(flip.id));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // what holds a block entity (chests, signs) breaks and drops its contents instead of flying
        int ground = (int) Math.floor(plan.cy());
        int r = SeriousTableFlip.RADIUS;
        for (int cx = (int) Math.floor(plan.cx() - r) >> 4; cx <= (int) Math.floor(plan.cx() + r) >> 4; cx++)
            for (int cz = (int) Math.floor(plan.cz() - r) >> 4; cz <= (int) Math.floor(plan.cz() + r) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockPos entity : new ArrayList<>(chunk.getBlockEntitiesPos())) {
                    if (!SeriousTableFlip.inDisc(plan, entity.getX(), entity.getZ())) continue;
                    int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, entity.getX(), entity.getZ());
                    if (entity.getY() >= ground - SeriousTableFlip.depth(flip.layers) && entity.getY() < surface + SeriousTableFlip.MAX_STANDING)
                        level.destroyBlock(entity, true, actor);
                }
            }
        try (BlastTerrainBatch batch = new BlastTerrainBatch(level, 1024)) {
            for (int i = 0; i < flip.fracture.blockCount(); i++) {
                int[] b = flip.fracture.block(i);
                pos.set(b[0], b[1], b[2]);
                // a block changed during the grip stays: its old self is the one flying
                if (batch.state(pos) == flip.states.get(i)) batch.remove(pos);
            }
        }
        launchRiders(flip, actor);
        level.playSound(null, plan.cx(), plan.cy(), plan.cz(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 6, 0.4f);
        if (flip.orbit) {
            // he goes up with it, and the ground hears it go
            actor.setDeltaMovement(plan.fx() * 0.3, 3.8, plan.fz() * 0.3);
            actor.hurtMarked = true;
            level.playSound(null, plan.cx(), plan.cy(), plan.cz(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 8, 0.5f);
        }
        FLYING.add(flip);
    }

    /** Whatever stood on the slab goes up with it, those near Saitama's edge highest. */
    private static void launchRiders(Flip flip, ServerPlayer actor) {
        var plan = flip.plan();
        double r = SeriousTableFlip.RADIUS;
        AABB box = new AABB(plan.cx() - r, plan.cy() - 3, plan.cz() - r, plan.cx() + r,
                plan.cy() + SeriousTableFlip.MAX_STANDING + 3, plan.cz() + r);
        for (Entity entity : flip.level.getEntities((Entity) null, box, e -> e != actor && !e.isSpectator()
                && !(e instanceof Player p && p.getAbilities().flying)
                && SeriousTableFlip.inDisc(plan, e.getBlockX(), e.getBlockZ()))) {
            double along = ((entity.getX() - plan.cx()) * plan.fx() + (entity.getZ() - plan.cz()) * plan.fz()) / r;
            double up = 2.4 + 1.3 * (1 - along) / 2;
            entity.setDeltaMovement(plan.fx() * 0.45, Math.min(3.8, up), plan.fz() * 0.45);
            entity.hurtMarked = true;
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Iterator<Flip> gripping = GRIPPING.values().iterator();
        while (gripping.hasNext()) {
            Flip flip = gripping.next();
            ServerPlayer actor = flip.level.getPlayerByUUID(flip.actor) instanceof ServerPlayer p ? p : null;
            long held = flip.level.getGameTime() - flip.startTick;
            if (actor == null || !actor.isAlive() || actor.serverLevel() != flip.level
                    || actor.position().distanceTo(flip.gripAt) > GRIP_SLACK) {
                // the grip is lost: the clients drop the pieces they built
                send(flip, TableFlipPacket.land(flip.id, all(flip)));
                if (flip.orbit) TableFlipOrbit.cancel(flip.id);
                if (actor != null) GarouAnimation.stop(actor);
                gripping.remove();
                continue;
            }
            while (flip.layers < SeriousTableFlip.layersAt(held)) grow(flip);
            boolean overheld = held > SeriousTableFlip.GRIP_TICKS + (long) SeriousTableFlip.LAYER_TICKS
                    * (SeriousTableFlip.MAX_DEPTH / SeriousTableFlip.BAND) + HOLD_LIMIT;
            if ((flip.released || overheld) && held >= SeriousTableFlip.GRIP_TICKS) {
                gripping.remove();
                lift(flip, actor);
            }
        }
        if (FLYING.isEmpty()) return;
        Iterator<Flip> iterator = FLYING.iterator();
        while (iterator.hasNext()) {
            Flip flip = iterator.next();
            tick(flip);
            if (flip.remaining == 0) iterator.remove();
        }
    }

    private static void tick(Flip flip) {
        ServerLevel level = flip.level;
        long tick = level.getGameTime() - flip.liftTick;
        if (flip.orbit) {
            TableFlipOrbit.tick(flip.id, tick);
            // gone out of sight until the fall back
            if (tick < OrbitTableFlip.RETURN_TICK) return;
            if (tick == OrbitTableFlip.RETURN_TICK) send(flip, TableFlipPacket.fallBack(flip.id));
        }
        var fragments = flip.fracture.fragments();
        // each piece's pose once per tick, for its landing and for whom it strikes
        List<SeriousTableFlip.Fragment> live = new ArrayList<>();
        List<SeriousTableFlip.Pose> poses = new ArrayList<>();
        List<Integer> down = new ArrayList<>();
        // nothing lands while still this far above the ground it was torn from: no need to look
        double lookBelow = flip.plan().cy() + 64;
        try (BlastTerrainBatch batch = BlastTerrainBatch.blocks(level, 1024)) {
            for (int i = 0; i < fragments.size(); i++) {
                if (flip.landed.get(i)) continue;
                var fragment = fragments.get(i);
                if (tick >= lastTick(flip)) {
                    land(flip, i, down, null, null);
                    continue;
                }
                var pose = pose(flip, fragment, tick);
                if (SeriousTableFlip.bottom(fragment, pose) <= lookBelow && landsAt(flip, fragment, tick, pose,
                        (x, z) -> level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)
                                : level.getMinBuildHeight())) {
                    land(flip, i, down, pose, batch);
                    continue;
                }
                live.add(fragment);
                poses.add(pose);
            }
        }
        // after the rubble went out, so the pieces vanish onto blocks already there
        if (!down.isEmpty()) send(flip, TableFlipPacket.land(flip.id, down.stream().mapToInt(Integer::intValue).toArray()));
        if (tick > SeriousTableFlip.BREAK_TICK) strike(flip, live, poses);
    }

    /** Where a piece is: thrown, or coming back from orbit. */
    private static SeriousTableFlip.Pose pose(Flip flip, SeriousTableFlip.Fragment fragment, double tick) {
        return flip.orbit ? OrbitTableFlip.descent(flip.plan(), flip.layout, fragment, tick) : SeriousTableFlip.pose(flip.plan(), fragment, tick);
    }

    private static boolean landsAt(Flip flip, SeriousTableFlip.Fragment fragment, long tick, SeriousTableFlip.Pose pose,
                                   java.util.function.IntBinaryOperator groundTop) {
        if (!flip.orbit) return SeriousTableFlip.landsAt(fragment, (int) tick, pose, groundTop);
        return SeriousTableFlip.bottom(fragment, pose) <= groundTop.applyAsInt((int) Math.floor(pose.x()), (int) Math.floor(pose.z()));
    }

    /** Pieces still up by this tick come down where they are. */
    private static long lastTick(Flip flip) {
        return flip.orbit ? OrbitTableFlip.FALL_TICKS + SeriousTableFlip.MAX_FLIGHT_TICKS : SeriousTableFlip.MAX_FLIGHT_TICKS;
    }

    /** A piece comes down: its blocks become rubble where they fall, or dust for a small one. */
    private static void land(Flip flip, int index, List<Integer> down, SeriousTableFlip.Pose pose, BlastTerrainBatch batch) {
        flip.landed.set(index, true);
        flip.remaining--;
        down.add(index);
        if (pose == null) return;
        var fragment = flip.fracture.fragments().get(index);
        ServerLevel level = flip.level;
        int[] members = fragment.blocks();
        BlockState first = flip.states.get(members[0]);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, first), pose.x(), pose.y(), pose.z(),
                Math.min(40, 8 + members.length), fragment.reach() * 0.5, 0.4, fragment.reach() * 0.5, 0.15);
        if (fragment.reach() > 3)
            level.playSound(null, pose.x(), pose.y(), pose.z(), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS,
                    Math.min(4, (float) fragment.reach() * 0.4f), 0.55f);
        else if (index % 4 == 0)
            level.playSound(null, pose.x(), pose.y(), pose.z(), first.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.5f, 0.7f);
        if (members.length < RUBBLE_BLOCKS) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int member : members) {
            int[] b = flip.fracture.block(member);
            double[] at = pose.carry(fragment, b[0] + 0.5, b[1] + 0.5, b[2] + 0.5);
            pos.set(Math.floor(at[0]), Math.floor(at[1]), Math.floor(at[2]));
            BlockState there = batch.state(pos);
            if (there.isAir() || there.canBeReplaced()) batch.set(pos, flip.states.get(member));
        }
    }

    /** The falling slab strikes whoever a piece passes through, as Saitama's blow. */
    private static void strike(Flip flip, List<SeriousTableFlip.Fragment> live, List<SeriousTableFlip.Pose> poses) {
        if (live.isEmpty() || !(flip.level.getPlayerByUUID(flip.actor) instanceof ServerPlayer actor)) return;
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX, maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (int i = 0; i < live.size(); i++) {
            var pose = poses.get(i);
            double r = live.get(i).reach();
            minX = Math.min(minX, pose.x() - r); maxX = Math.max(maxX, pose.x() + r);
            minY = Math.min(minY, pose.y() - r); maxY = Math.max(maxY, pose.y() + r);
            minZ = Math.min(minZ, pose.z() - r); maxZ = Math.max(maxZ, pose.z() + r);
        }
        long now = flip.level.getGameTime();
        for (LivingEntity target : flip.level.getEntitiesOfClass(LivingEntity.class, new AABB(minX, minY, minZ, maxX, maxY, maxZ),
                e -> e != actor && e.isAlive() && !e.isSpectator() && !HelpUtility.isSaitamaServerSide(e))) {
            Long last = flip.lastHit.get(target);
            if (last != null && now - last < HIT_INTERVAL) continue;
            Vec3 centre = target.getBoundingBox().getCenter();
            for (int i = 0; i < live.size(); i++) {
                var pose = poses.get(i);
                double reach = live.get(i).reach() * 0.8 + target.getBbWidth();
                double dx = centre.x - pose.x(), dy = centre.y - pose.y(), dz = centre.z - pose.z();
                if (dx * dx + dy * dy + dz * dz > reach * reach) continue;
                flip.lastHit.put(target, now);
                new MinecraftExecutionSink(actor).strike(SaitamaContent.TABLE_FLIP_STRIKE, target.getStringUUID());
                break;
            }
        }
    }

    private static int[] all(Flip flip) {
        int[] all = new int[flip.fracture.fragments().size()];
        for (int i = 0; i < all.length; i++) all[i] = i;
        return all;
    }

    private static void send(Flip flip, TableFlipPacket packet) {
        NetworkRegister.sendToNearby(flip.level, flip.centre(), RANGE, packet);
    }

    /** Pieces still in the air when the server stops come down where they are, straight onto the ground. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (Flip flip : FLYING) {
            if (flip.orbit) TableFlipOrbit.abort(flip.id);
            // from orbit, the pieces are set down over the hole at once
            long tick = flip.orbit ? OrbitTableFlip.RETURN_TICK : flip.level.getGameTime() - flip.liftTick;
            List<Integer> down = new ArrayList<>();
            var fragments = flip.fracture.fragments();
            try (BlastTerrainBatch batch = BlastTerrainBatch.blocks(flip.level, 4096)) {
                for (int i = 0; i < fragments.size(); i++) {
                    if (flip.landed.get(i)) continue;
                    var fragment = fragments.get(i);
                    var pose = pose(flip, fragment, tick);
                    int ground = flip.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(pose.x()), (int) Math.floor(pose.z()));
                    double drop = pose.y() - fragment.reach() * 0.6 - ground;
                    land(flip, i, down, new SeriousTableFlip.Pose(pose.x(), pose.y() - Math.max(0, drop), pose.z(),
                            pose.qx(), pose.qy(), pose.qz(), pose.qw()), batch);
                }
            }
        }
        FLYING.clear();
        GRIPPING.clear();
        TableFlipOrbit.clearAll();
        LAST_LIFT.clear();
    }
}
