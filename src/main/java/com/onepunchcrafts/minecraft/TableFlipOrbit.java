package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.common.nuclear.BlastTerrainBatch;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.TableFlipPacket;
import com.onepunchcrafts.runtime.combat.OrbitTableFlip;
import com.onepunchcrafts.runtime.combat.SeriousTableFlip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * The orbit throw's arena (timing and layout in {@link OrbitTableFlip}). The big pieces become still islands
 * of real blocks in a void dimension, built once at the lift; whoever was on the disc is moved onto them when
 * the throw fills the screen, fights there under a sky that tells the altitude, with gravity low near the top
 * of the arc, and is sent back above the hole under the reentry fire to fall with the pieces. Dropping off the
 * islands sends one back early, alone. The arena's blocks are cleared at the return.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts")
public final class TableFlipOrbit {
    public static final ResourceKey<Level> ORBIT = ResourceKey.create(Registries.DIMENSION,
            new ResourceLocation("onepunchcrafts", "orbit"));
    private static final TicketType<Integer> ARENA_TICKET = TicketType.create("onepunchcrafts_orbit", Integer::compareTo);
    private static final UUID GRAVITY = UUID.fromString("5d0f7f40-7a4e-4d63-9b8e-2f6c1a3e9b71");
    /** Those this close to the disc's rim go along too. */
    private static final double TAKEN_MARGIN = 8;
    /** Arena chunks kept loaded around each island block column. */
    private static final int TICKET_RADIUS = 2;

    /** Flips with an arena, by the flip's id. */
    private static final Map<Integer, Arena> ARENAS = new HashMap<>();

    /** One flip's arena. */
    static final class Arena {
        final int flip;
        final ServerLevel home;
        final ServerLevel level;
        final SeriousTableFlip.Plan plan;
        final int slot;
        final long liftTime;
        /** The blocks written, to clear them at the return. */
        final List<BlockPos> blocks = new ArrayList<>();
        final Set<Long> chunks = new HashSet<>();
        /** Who was taken, with where each one goes in the arena. */
        final Map<Entity, Vec3> riders = new HashMap<>();
        final Set<UUID> inside = new HashSet<>();
        boolean departed, returned;

        Arena(int flip, ServerLevel home, ServerLevel level, SeriousTableFlip.Plan plan, int slot, long liftTime) {
            this.flip = flip;
            this.home = home;
            this.level = level;
            this.plan = plan;
            this.slot = slot;
            this.liftTime = liftTime;
        }
    }

    private TableFlipOrbit() {}

    /**
     * At the grip: picks the arena and starts loading its chunks, so they are ready by the lift. Returns
     * false when the orbit dimension is missing (the flip is then an ordinary one).
     */
    static boolean prepare(int flip, ServerLevel home, SeriousTableFlip.Plan plan, long now) {
        ServerLevel level = home.getServer().getLevel(ORBIT);
        if (level == null || home == level) return false;
        Arena arena = new Arena(flip, home, level, plan, 1 + home.getRandom().nextInt(4000), now);
        int[] origin = OrbitTableFlip.arenaOrigin(arena.slot);
        int reach = (int) Math.ceil(SeriousTableFlip.RADIUS * (1 + OrbitTableFlip.SPREAD)) + 4;
        for (int cx = (origin[0] - reach) >> 4; cx <= (origin[0] + reach) >> 4; cx++)
            for (int cz = (origin[2] - reach) >> 4; cz <= (origin[2] + reach) >> 4; cz++) {
                arena.chunks.add(ChunkPos.asLong(cx, cz));
                level.getChunkSource().addRegionTicket(ARENA_TICKET, new ChunkPos(cx, cz), TICKET_RADIUS, flip);
            }
        ARENAS.put(flip, arena);
        return true;
    }

    /** The grip was lost before the lift. */
    static void cancel(int flip) {
        Arena arena = ARENAS.remove(flip);
        if (arena != null) release(arena);
    }

    /** At the lift: builds the islands and picks who goes. Returns false when there is nothing to stand on. */
    static boolean open(int flip, SeriousTableFlip.Fracture fracture, OrbitTableFlip.Layout layout, List<BlockState> states,
                        ServerPlayer actor, long liftTime) {
        Arena prepared = ARENAS.get(flip);
        if (prepared == null) return false;
        Arena arena = new Arena(flip, prepared.home, prepared.level, prepared.plan, prepared.slot, liftTime);
        arena.chunks.addAll(prepared.chunks);
        ARENAS.put(flip, arena);
        ServerLevel level = arena.level;
        var plan = fracture.plan();
        Map<Long, int[]> top = new HashMap<>();
        Map<Long, Integer> owner = new HashMap<>();
        var fragments = fracture.fragments();
        for (var fragment : fragments) {
            if (!layout.isIsland(fragment)) continue;
            for (int member : fragment.blocks()) {
                int[] b = fracture.block(member);
                int[] at = layout.island(fragment, arena.slot, b[0], b[1], b[2]);
                // what the tickets have not loaded yet, now
                if (level.getChunkSource().getChunkNow(at[0] >> 4, at[2] >> 4) == null) level.getChunk(at[0] >> 4, at[2] >> 4);
                owner.put(BlockPos.asLong(b[0], b[1], b[2]), fragment.id());
            }
        }
        try (BlastTerrainBatch batch = new BlastTerrainBatch(level, 4096)) {
            for (var fragment : fragments) {
                if (!layout.isIsland(fragment)) continue;
                for (int member : fragment.blocks()) {
                    int[] b = fracture.block(member);
                    int[] at = layout.island(fragment, arena.slot, b[0], b[1], b[2]);
                    BlockPos pos = new BlockPos(at[0], at[1], at[2]);
                    if (!batch.state(pos).isAir()) continue;
                    batch.set(pos, states.get(member));
                    arena.blocks.add(pos);
                    long column = ((long) at[0] << 32) | (at[2] & 0xFFFFFFFFL);
                    int[] best = top.get(column);
                    if (best == null || at[1] >= best[1]) top.put(column, at);
                }
            }
        }
        if (arena.blocks.isEmpty()) {
            cancel(flip);
            return false;
        }
        pickRiders(arena, fracture, layout, actor, owner, top);
        return true;
    }

    /** Whoever stood on the disc, or near its rim, and Saitama: each one goes onto the island under their feet. */
    private static void pickRiders(Arena arena, SeriousTableFlip.Fracture fracture, OrbitTableFlip.Layout layout, ServerPlayer actor,
                                   Map<Long, Integer> owner,
                                   Map<Long, int[]> top) {
        var plan = arena.plan;
        double r = SeriousTableFlip.RADIUS + TAKEN_MARGIN;
        AABB box = new AABB(plan.cx() - r, plan.cy() - SeriousTableFlip.MAX_DEPTH, plan.cz() - r, plan.cx() + r,
                plan.cy() + SeriousTableFlip.MAX_STANDING + 8, plan.cz() + r);
        List<Entity> taken = new ArrayList<>(arena.home.getEntities((Entity) null, box, e -> !e.isSpectator() && e.isAlive()
                && (e instanceof LivingEntity || e instanceof ItemEntity) && !e.isPassenger()
                && Math.hypot(e.getX() - plan.cx(), e.getZ() - plan.cz()) < r));
        if (!taken.contains(actor)) taken.add(actor);
        var fragments = fracture.fragments();
        for (Entity entity : taken) {
            // the island under their feet, or the nearest one when theirs was only debris
            Integer under = null;
            for (int dy = 1; dy <= 4 && under == null; dy++)
                under = owner.get(BlockPos.asLong(entity.getBlockX(), entity.getBlockY() - dy, entity.getBlockZ()));
            SeriousTableFlip.Fragment island = under == null ? null : fragments.get(under);
            if (island == null) island = nearestIsland(fragments, layout, entity.getX(), entity.getZ());
            if (island == null) continue;
            int[] at = layout.island(island, arena.slot, entity.getBlockX(), entity.getBlockY(), entity.getBlockZ());
            int[] ground = top.get(((long) at[0] << 32) | (at[2] & 0xFFFFFFFFL));
            if (ground == null) ground = topNear(top, at);
            if (ground == null) continue;
            arena.riders.put(entity, new Vec3(ground[0] + 0.5, ground[1] + 1.05, ground[2] + 0.5));
        }
    }

    private static SeriousTableFlip.Fragment nearestIsland(List<SeriousTableFlip.Fragment> fragments, OrbitTableFlip.Layout layout,
                                                           double x, double z) {
        SeriousTableFlip.Fragment best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var f : fragments) {
            if (!layout.isIsland(f)) continue;
            double d = Math.hypot(f.px() - x, f.pz() - z);
            if (d < distance) { distance = d; best = f; }
        }
        return best;
    }

    private static int[] topNear(Map<Long, int[]> top, int[] at) {
        int[] best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int[] column : top.values()) {
            double d = Math.hypot(column[0] - at[0], column[2] - at[2]);
            if (d < distance) { distance = d; best = column; }
        }
        return best;
    }

    /** Each tick of an orbit flip, `tick` ticks after the lift. */
    static void tick(int flip, long tick) {
        Arena arena = ARENAS.get(flip);
        if (arena == null) return;
        if (!arena.departed && !arena.returned && tick >= OrbitTableFlip.DEPART_TICK) depart(arena);
        if (arena.departed && !arena.returned) {
            if (tick >= OrbitTableFlip.RETURN_TICK) {
                comeBack(arena);
                return;
            }
            double gravity = OrbitTableFlip.gravity(tick);
            for (Entity entity : arena.level.getEntities((Entity) null, box(arena), e -> true)) {
                if (OrbitTableFlip.dropped(entity.getY())) {
                    goHome(arena, entity, true);
                    continue;
                }
                if (entity instanceof LivingEntity living) setGravity(living, gravity);
            }
            if (tick % 20 == 0) arena.inside.removeIf(id -> arena.level.getEntity(id) == null);
        }
    }

    /** The throw fills the screen: everyone taken is moved onto the islands. */
    private static void depart(Arena arena) {
        arena.departed = true;
        for (var entry : arena.riders.entrySet()) {
            Entity entity = entry.getKey();
            if (!entity.isAlive() || entity.level() != arena.home) continue;
            Vec3 at = entry.getValue();
            if (entity instanceof ServerPlayer player)
                NetworkRegister.sendToPlayer(player, TableFlipPacket.depart(arena.flip, arena.liftTime));
            Entity moved = move(entity, arena.level, at, Vec3.ZERO);
            if (moved != null) {
                arena.inside.add(moved.getUUID());
                arena.level.playSound(null, at.x, at.y, at.z, SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 1.2f, 0.6f);
            }
        }
        arena.riders.clear();
    }

    /** The reentry: everyone still on the islands is sent down with the pieces, and the arena is cleared. */
    private static void comeBack(Arena arena) {
        arena.returned = true;
        for (Entity entity : arena.level.getEntities((Entity) null, box(arena), e -> true)) goHome(arena, entity, false);
        clear(arena);
    }

    /** Back above the hole, falling; alone and early when `dropped`. */
    private static void goHome(Arena arena, Entity entity, boolean dropped) {
        if (entity instanceof LivingEntity living) setGravity(living, 1);
        double[] at = OrbitTableFlip.home(arena.plan, arena.slot, entity.getX(), Math.max(entity.getY(), OrbitTableFlip.ARENA_Y), entity.getZ());
        if (entity instanceof ServerPlayer player) {
            NetworkRegister.sendToPlayer(player, TableFlipPacket.home(arena.flip, arena.liftTime, dropped));
            if (dropped) player.displayClientMessage(Component.translatable("technique.saitama.orbit_table_flip.dropped"), true);
        }
        move(entity, arena.home, new Vec3(at[0], at[1], at[2]), new Vec3(0, -1.0, 0));
        arena.inside.remove(entity.getUUID());
    }

    private static Entity move(Entity entity, ServerLevel to, Vec3 at, Vec3 motion) {
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(to, at.x, at.y, at.z, player.getYRot(), player.getXRot());
            player.setDeltaMovement(motion);
            player.hurtMarked = true;
            player.fallDistance = 0;
            return player;
        }
        Entity moved = entity.changeDimension(to, new ITeleporter() {
            @Override
            public PortalInfo getPortalInfo(Entity e, ServerLevel level, Function<ServerLevel, PortalInfo> defaultInfo) {
                return new PortalInfo(at, motion, e.getYRot(), e.getXRot());
            }

            @Override
            public boolean playTeleportSound(ServerPlayer player, ServerLevel from, ServerLevel to) { return false; }
        });
        if (moved != null) moved.fallDistance = 0;
        return moved;
    }

    private static void setGravity(LivingEntity living, double share) {
        AttributeInstance gravity = living.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        if (gravity == null) return;
        AttributeModifier current = gravity.getModifier(GRAVITY);
        double amount = share - 1;
        if (current != null && Math.abs(current.getAmount() - amount) < 0.01) return;
        if (current != null) gravity.removeModifier(GRAVITY);
        if (Math.abs(amount) > 1e-3)
            gravity.addTransientModifier(new AttributeModifier(GRAVITY, "Orbit gravity", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    private static AABB box(Arena arena) {
        int[] origin = OrbitTableFlip.arenaOrigin(arena.slot);
        double r = SeriousTableFlip.RADIUS * (1 + OrbitTableFlip.SPREAD) + 64;
        return new AABB(origin[0] - r, arena.level.getMinBuildHeight() - 64, origin[2] - r, origin[0] + r,
                arena.level.getMaxBuildHeight() + 64, origin[2] + r);
    }

    private static void clear(Arena arena) {
        try (BlastTerrainBatch batch = new BlastTerrainBatch(arena.level, 4096)) {
            for (BlockPos pos : arena.blocks) batch.remove(pos);
        }
        release(arena);
        ARENAS.remove(arena.flip);
    }

    private static void release(Arena arena) {
        for (long chunk : arena.chunks)
            arena.level.getChunkSource().removeRegionTicket(ARENA_TICKET, new ChunkPos(chunk), TICKET_RADIUS, arena.flip);
    }

    /** Ends a flip's orbit at once (the server stopping): everyone is set down on the ground below them. */
    static void abort(int flip) {
        Arena arena = ARENAS.get(flip);
        if (arena == null) return;
        if (arena.departed && !arena.returned) {
            for (Entity entity : arena.level.getEntities((Entity) null, box(arena), e -> true)) {
                double[] at = OrbitTableFlip.home(arena.plan, arena.slot, entity.getX(), entity.getY(), entity.getZ());
                int x = (int) Math.floor(at[0]), z = (int) Math.floor(at[2]);
                int y = arena.home.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                if (entity instanceof LivingEntity living) setGravity(living, 1);
                move(entity, arena.home, new Vec3(at[0], y + 0.1, at[2]), Vec3.ZERO);
            }
        }
        arena.returned = true;
        clear(arena);
    }

    /** Someone left in the orbit dimension with no flight to come back from (a restart): home, on the ground. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.level().dimension().equals(ORBIT)) return;
        for (Arena arena : ARENAS.values()) if (arena.inside.contains(player.getUUID())) return;
        ServerLevel overworld = player.server.overworld();
        setGravity(player, 1);
        BlockPos spawn = player.getRespawnPosition() != null && player.getRespawnDimension().equals(Level.OVERWORLD)
                ? player.getRespawnPosition() : overworld.getSharedSpawnPos();
        int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING, spawn.getX(), spawn.getZ());
        player.teleportTo(overworld, spawn.getX() + 0.5, Math.max(y, spawn.getY()) + 0.1, spawn.getZ() + 0.5, player.getYRot(), player.getXRot());
    }

    /** Leaving the orbit dimension any other way (death, a command): normal gravity again. */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom().equals(ORBIT)) setGravity(event.getEntity(), 1);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) { setGravity(event.getEntity(), 1); }

    static void clearAll() {
        for (Integer flip : new ArrayList<>(ARENAS.keySet())) abort(flip);
    }
}
