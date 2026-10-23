package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.onepunchcrafts.OnePunchCrafts;
import com.onepunchcrafts.network.packet.TableFlipPacket;
import com.onepunchcrafts.runtime.combat.OrbitTableFlip;
import com.onepunchcrafts.runtime.combat.SeriousTableFlip;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/**
 * Draws the Serious Table Flip's pieces (server side: TableFlipSystem). Each piece is a mesh built once,
 * with the game's own block renderer, from a level that holds only that piece: faces between its blocks
 * are culled, the faces it shows when torn from its neighbours are kept, and a block buried inside its own
 * piece is skipped outright. Meshes are built on a thread of their own while Saitama holds Z, a layer at a
 * time as it arrives, from a small pool of buffers; the render thread only uploads finished ones. Each
 * frame, every piece's pose is worked out once and each render layer's shader set up once, then every
 * piece is one draw with its own model-view matrix. Nothing is an entity and nothing is simulated. Light
 * is baked as open sky, which the lightmap dims at night.
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class TableFlipRenderer {
    /** Uploading finished meshes per frame, at most. */
    private static final long UPLOAD_BUDGET_NANOS = 3_000_000;
    private static final int BUILDERS = 6;
    private enum Layer { SOLID, CUTOUT_MIPPED, CUTOUT, TRANSLUCENT }
    private static final Layer[] LAYERS = Layer.values();

    private static final Map<Integer, Flight> FLIGHTS = new HashMap<>();
    private static final ExecutorService MESHER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Table flip mesher");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    /** Buffers the mesher builds into; each comes back once its mesh is uploaded, so none is ever leaked. */
    private static final BlockingQueue<BufferBuilder> POOL = new ArrayBlockingQueue<>(BUILDERS);
    private static final ConcurrentLinkedQueue<Built> READY = new ConcurrentLinkedQueue<>();

    static {
        for (int i = 0; i < BUILDERS; i++) POOL.add(new BufferBuilder(1 << 18));
    }

    private record Built(Piece piece, Layer layer, BufferBuilder builder, BufferBuilder.RenderedBuffer buffer) {}

    private static final class Piece {
        final SeriousTableFlip.Fragment fragment;
        final EnumMap<Layer, VertexBuffer> meshes = new EnumMap<>(Layer.class);
        /** Set on the render thread; the mesher skips a piece that no longer needs its mesh. */
        volatile boolean gone;
        boolean landed;
        /** This frame's model-view matrix, or null when the piece is out of sight. */
        Matrix4f view;

        Piece(SeriousTableFlip.Fragment fragment) { this.fragment = fragment; }

        void close() {
            gone = true;
            meshes.values().forEach(VertexBuffer::close);
            meshes.clear();
        }
    }

    private static final class Flight {
        final ClientLevel level;
        final SeriousTableFlip.Plan plan;
        final SeriousTableFlip.Fracture fracture;
        final List<BlockState> states = new ArrayList<>();
        final List<Piece> pieces = new ArrayList<>();
        /** Where the flip happened: an orbit flight outlives a trip to the islands and is drawn again back home. */
        final ResourceKey<Level> dimension;
        boolean lifted, orbit;
        /** The orbit throw's landing spots, worked out at the lift from the whole slab. */
        OrbitTableFlip.Layout layout;
        int ticks, age;

        Flight(ClientLevel level, SeriousTableFlip.Plan plan) {
            this.level = level;
            this.dimension = level.dimension();
            this.plan = plan;
            this.fracture = new SeriousTableFlip.Fracture(plan);
        }

        /** A layer's blocks, in the server's order: they make the same fragments as there. */
        void add(TableFlipPacket packet) {
            var columns = SeriousTableFlip.columns(plan);
            int total = packet.heights.length;
            int[][] blocks = new int[total][];
            BlockState[] layer = new BlockState[total];
            int ground = (int) Math.floor(plan.cy());
            int i = 0;
            for (int c = 0; c < columns.size() && c < packet.counts.length; c++)
                for (int n = 0; n < packet.counts[c] && i < total; n++, i++) {
                    blocks[i] = new int[]{columns.get(c)[0], ground + packet.heights[i], columns.get(c)[1]};
                    layer[i] = Block.stateById(packet.palette[packet.states[i]]);
                }
            // a malformed packet: nothing rather than pieces that disagree with the server's
            if (i < total) return;
            states.addAll(java.util.Arrays.asList(layer));
            for (var fragment : fracture.add(blocks)) {
                Piece piece = new Piece(fragment);
                pieces.add(piece);
                // the mesher gets its own copy of the piece's blocks: the lists here keep growing
                int[] members = fragment.blocks();
                int[][] at = new int[members.length][];
                BlockState[] of = new BlockState[members.length];
                for (int m = 0; m < members.length; m++) { at[m] = fracture.block(members[m]); of[m] = states.get(members[m]); }
                MESHER.execute(() -> mesh(level, piece, at, of));
            }
        }

        boolean done() {
            for (Piece piece : pieces) if (!piece.landed) return false;
            return true;
        }

        void close() { pieces.forEach(Piece::close); }
    }

    private TableFlipRenderer() {}

    public static void receive(TableFlipPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        switch (packet.kind) {
            case TableFlipPacket.PREPARE -> {
                Flight flight = new Flight(level, packet.plan);
                flight.add(packet);
                Flight old = FLIGHTS.put(packet.flip, flight);
                if (old != null) old.close();
            }
            case TableFlipPacket.LAYER -> {
                Flight flight = FLIGHTS.get(packet.flip);
                if (flight != null && !flight.lifted) flight.add(packet);
            }
            case TableFlipPacket.LIFT, TableFlipPacket.ORBIT -> {
                Flight flight = FLIGHTS.get(packet.flip);
                if (flight != null) {
                    flight.lifted = true;
                    flight.orbit = packet.kind == TableFlipPacket.ORBIT;
                    if (flight.orbit) flight.layout = new OrbitTableFlip.Layout(flight.fracture);
                }
            }
            case TableFlipPacket.DEPART, TableFlipPacket.HOME -> OrbitClient.receive(packet);
            case TableFlipPacket.FALL_BACK -> {
                Flight flight = FLIGHTS.get(packet.flip);
                if (flight != null) flight.ticks = OrbitTableFlip.RETURN_TICK;
            }
            case TableFlipPacket.LAND -> {
                Flight flight = FLIGHTS.get(packet.flip);
                if (flight == null) return;
                for (int index : packet.fragments)
                    if (index >= 0 && index < flight.pieces.size()) {
                        Piece piece = flight.pieces.get(index);
                        piece.landed = true;
                        piece.close();
                    }
                if (flight.done()) FLIGHTS.remove(packet.flip).close();
            }
            default -> { }
        }
    }

    // ---------------------------------------------------------------- meshes (mesher thread)

    private static void mesh(ClientLevel level, Piece piece, int[][] at, BlockState[] states) {
        if (piece.gone) return;
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        var fragment = piece.fragment;
        Long2ObjectOpenHashMap<BlockState> own = new Long2ObjectOpenHashMap<>(at.length);
        for (int i = 0; i < at.length; i++) own.put(BlockPos.asLong(at[i][0], at[i][1], at[i][2]), states[i]);
        PieceLevel pieceLevel = new PieceLevel(level, own);
        RandomSource random = RandomSource.create();
        // one pass over the blocks sorts them into the render layers their models draw in
        List<List<Integer>> byLayer = new ArrayList<>();
        for (int l = 0; l < LAYERS.length; l++) byLayer.add(new ArrayList<>());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < at.length; i++) {
            BlockState state = states[i];
            if (state.getRenderShape() != RenderShape.MODEL) continue;
            pos.set(at[i][0], at[i][1], at[i][2]);
            // buried inside its own piece: every face would be culled anyway
            if (enclosed(own, state, pos.asLong())) continue;
            var types = dispatcher.getBlockModel(state).getRenderTypes(state, random, ModelData.EMPTY);
            for (int l = 0; l < LAYERS.length; l++) if (types.contains(renderType(LAYERS[l]))) byLayer.get(l).add(i);
        }
        for (int l = 0; l < LAYERS.length; l++) {
            if (byLayer.get(l).isEmpty() || piece.gone) continue;
            BufferBuilder builder;
            try {
                builder = POOL.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            try {
                RenderType type = renderType(LAYERS[l]);
                builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                PoseStack pose = new PoseStack();
                for (int i : byLayer.get(l)) {
                    pos.set(at[i][0], at[i][1], at[i][2]);
                    pose.pushPose();
                    // the mesh is centred on the piece's pivot, the point its pose turns about
                    pose.translate(pos.getX() - fragment.px(), pos.getY() - fragment.py(), pos.getZ() - fragment.pz());
                    dispatcher.renderBatched(states[i], pos, pieceLevel, pose, builder, true, random, ModelData.EMPTY, type);
                    pose.popPose();
                }
                BufferBuilder.RenderedBuffer rendered = builder.endOrDiscardIfEmpty();
                if (rendered == null) POOL.add(builder);
                else READY.add(new Built(piece, LAYERS[l], builder, rendered));
            } catch (RuntimeException e) {
                OnePunchCrafts.LOGGER.warn("[onepunchcrafts] table flip piece mesh failed", e);
                if (builder.building()) builder.discard();
                POOL.add(builder);
            }
        }
    }

    private static boolean enclosed(Long2ObjectOpenHashMap<BlockState> own, BlockState state, long pos) {
        if (!state.canOcclude()) return false;
        for (Direction direction : Direction.values()) {
            BlockState neighbour = own.get(BlockPos.offset(pos, direction));
            if (neighbour == null || !neighbour.canOcclude()) return false;
        }
        return true;
    }

    private static RenderType renderType(Layer layer) {
        return switch (layer) {
            case SOLID -> RenderType.solid();
            case CUTOUT_MIPPED -> RenderType.cutoutMipped();
            case CUTOUT -> RenderType.cutout();
            case TRANSLUCENT -> RenderType.translucent();
        };
    }

    /** Uploads finished meshes, within the frame's budget, and hands their buffers back to the mesher. */
    private static void upload() {
        long deadline = System.nanoTime() + UPLOAD_BUDGET_NANOS;
        Built built;
        while (System.nanoTime() < deadline && (built = READY.poll()) != null) {
            if (built.piece().gone) built.buffer().release();
            else {
                VertexBuffer mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
                mesh.bind();
                mesh.upload(built.buffer());
                VertexBuffer.unbind();
                VertexBuffer old = built.piece().meshes.put(built.layer(), mesh);
                if (old != null) old.close();
            }
            POOL.add(built.builder());
        }
    }

    /**
     * The level a piece's mesh is built against: only the piece's own blocks, lit as open sky, tinted by
     * the biomes of the place it was torn from.
     */
    private record PieceLevel(ClientLevel level, Long2ObjectOpenHashMap<BlockState> blocks) implements BlockAndTintGetter {
        @Override public BlockState getBlockState(BlockPos pos) {
            BlockState state = blocks.get(pos.asLong());
            return state == null ? Blocks.AIR.defaultBlockState() : state;
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public float getShade(Direction direction, boolean shade) { return level.getShade(direction, shade); }
        @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return level.getBlockTint(pos, resolver); }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return layer == LightLayer.SKY ? 15 : 0; }
        @Override public int getRawBrightness(BlockPos pos, int darkening) { return 15 - darkening; }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
    }

    // ---------------------------------------------------------------- frames (render thread)

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || FLIGHTS.isEmpty() || Minecraft.getInstance().isPaused()) return;
        ClientLevel level = Minecraft.getInstance().level;
        Iterator<Flight> iterator = FLIGHTS.values().iterator();
        while (iterator.hasNext()) {
            Flight flight = iterator.next();
            if (flight.lifted) flight.ticks++;
            flight.age++;
            int last = flight.orbit ? OrbitTableFlip.FALL_TICKS + SeriousTableFlip.MAX_FLIGHT_TICKS : SeriousTableFlip.MAX_FLIGHT_TICKS;
            // a lost message, or another dimension: the pieces do not linger (from orbit they come back)
            if (!flight.orbit && flight.level != level || flight.ticks > last + 40 || !flight.lifted && flight.age > 600) {
                flight.close();
                iterator.remove();
                continue;
            }
            if (flight.orbit && level != null && level.dimension().equals(flight.dimension)) orbitTick(level, flight);
        }
    }

    /** From the ground: a rumble when the fire shows in the sky, and the pieces coming down burning. */
    private static void orbitTick(ClientLevel level, Flight flight) {
        var plan = flight.plan;
        if (flight.ticks == OrbitTableFlip.RETURN_TICK - OrbitTableFlip.FIRE_LEAD)
            level.playLocalSound(plan.cx(), plan.cy() + OrbitTableFlip.DESCENT_HEIGHT, plan.cz(), SoundEvents.LIGHTNING_BOLT_THUNDER,
                    SoundSource.AMBIENT, 6, 0.4f, false);
        if (flight.ticks < OrbitTableFlip.RETURN_TICK || flight.pieces.isEmpty()) return;
        RandomSource random = level.getRandom();
        for (int i = 0; i < 16; i++) {
            Piece piece = flight.pieces.get(random.nextInt(flight.pieces.size()));
            if (piece.landed) continue;
            var pose = OrbitTableFlip.descent(plan, flight.layout, piece.fragment, flight.ticks);
            double r = piece.fragment.reach();
            level.addAlwaysVisibleParticle(random.nextInt(3) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, true,
                    pose.x() + (random.nextDouble() - 0.5) * r, pose.y() - r * 0.5, pose.z() + (random.nextDouble() - 0.5) * r,
                    0, 0.6, 0);
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            if (!READY.isEmpty()) upload();
        } else if (FLIGHTS.isEmpty()) {
            return;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            place(event);
            draw(event, Layer.SOLID);
            draw(event, Layer.CUTOUT_MIPPED);
            draw(event, Layer.CUTOUT);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            draw(event, Layer.TRANSLUCENT);
            drawFire(event);
        }
    }

    /** Each piece's pose for this frame, once: its model-view matrix, or none when out of sight. */
    private static void place(RenderLevelStageEvent event) {
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        float partial = event.getPartialTick();
        ClientLevel level = Minecraft.getInstance().level;
        for (Flight flight : FLIGHTS.values()) {
            double tick = flight.ticks + partial;
            boolean here = level != null && level.dimension().equals(flight.dimension);
            for (Piece piece : flight.pieces) {
                piece.view = null;
                if (!here || !flight.lifted || piece.landed || piece.meshes.isEmpty()) continue;
                var pose = flight.orbit ? OrbitTableFlip.seen(flight.plan, flight.layout, piece.fragment, tick)
                        : SeriousTableFlip.pose(flight.plan, piece.fragment, tick);
                if (pose == null) continue;
                double r = piece.fragment.reach();
                if (!event.getFrustum().isVisible(new AABB(pose.x() - r, pose.y() - r, pose.z() - r, pose.x() + r, pose.y() + r, pose.z() + r)))
                    continue;
                piece.view = new Matrix4f(view)
                        .translate((float) (pose.x() - camera.x), (float) (pose.y() - camera.y), (float) (pose.z() - camera.z))
                        .rotate(new Quaternionf((float) pose.qx(), (float) pose.qy(), (float) pose.qz(), (float) pose.qw()));
            }
        }
    }

    /** One render layer: the shader set up once, then each visible piece drawn with its own matrix. */
    private static void draw(RenderLevelStageEvent event, Layer layer) {
        RenderType type = renderType(layer);
        ShaderInstance shader = null;
        for (Flight flight : FLIGHTS.values())
            for (Piece piece : flight.pieces) {
                VertexBuffer mesh = piece.view == null ? null : piece.meshes.get(layer);
                if (mesh == null) continue;
                if (shader == null) {
                    type.setupRenderState();
                    shader = RenderSystem.getShader();
                    if (shader == null) {
                        type.clearRenderState();
                        return;
                    }
                    setUp(shader, piece.view, event.getProjectionMatrix());
                }
                if (shader.MODEL_VIEW_MATRIX != null) {
                    shader.MODEL_VIEW_MATRIX.set(piece.view);
                    shader.MODEL_VIEW_MATRIX.upload();
                }
                mesh.bind();
                mesh.draw();
            }
        if (shader != null) {
            shader.clear();
            VertexBuffer.unbind();
            type.clearRenderState();
        }
    }

    /**
     * The orbit throw's fire in the sky, seen from the ground before the pieces come back: a glow high over the
     * hole, growing as it nears.
     */
    private static void drawFire(RenderLevelStageEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        Vec3 camera = event.getCamera().getPosition();
        for (Flight flight : FLIGHTS.values()) {
            if (!flight.orbit || level == null || !level.dimension().equals(flight.dimension)) continue;
            double tick = flight.ticks + event.getPartialTick();
            double start = OrbitTableFlip.RETURN_TICK - OrbitTableFlip.FIRE_LEAD;
            if (tick < start || tick > OrbitTableFlip.RETURN_TICK + 20) continue;
            double near = Math.min(1, (tick - start) / OrbitTableFlip.FIRE_LEAD);
            // far up and small at first, over the hole and wide when the pieces come out of it
            double x = flight.plan.cx() - camera.x, z = flight.plan.cz() - camera.z;
            double y = flight.plan.cy() + OrbitTableFlip.DESCENT_HEIGHT + 900 * (1 - near) - camera.y;
            float size = (float) (8 + 70 * near * near);
            float flicker = 0.85f + 0.15f * (float) Math.sin(tick * 1.7);
            Matrix4f view = new Matrix4f(event.getPoseStack().last().pose()).translate((float) x, (float) y, (float) z)
                    .rotate(event.getCamera().rotation());
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            RenderSystem.depthMask(false);
            BufferBuilder builder = Tesselator.getInstance().getBuilder();
            for (int ring = 0; ring < 2; ring++) {
                float r = size * (ring == 0 ? 1 : 0.35f);
                builder.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
                builder.vertex(view, 0, 0, 0).color(1f, ring == 0 ? 0.55f : 0.95f, ring == 0 ? 0.15f : 0.7f, flicker).endVertex();
                for (int i = 0; i <= 24; i++) {
                    double a = i * Math.PI * 2 / 24;
                    builder.vertex(view, (float) Math.cos(a) * r, (float) Math.sin(a) * r, 0).color(1f, 0.35f, 0.05f, 0f).endVertex();
                }
                BufferUploader.drawWithShader(builder.end());
            }
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    /** What VertexBuffer.drawWithShader sets before each draw, done once for the whole layer. */
    private static void setUp(ShaderInstance shader, Matrix4f modelView, Matrix4f projection) {
        for (int i = 0; i < 12; i++) shader.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        if (shader.MODEL_VIEW_MATRIX != null) shader.MODEL_VIEW_MATRIX.set(modelView);
        if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(projection);
        if (shader.INVERSE_VIEW_ROTATION_MATRIX != null) shader.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        if (shader.COLOR_MODULATOR != null) shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        if (shader.FOG_START != null) shader.FOG_START.set(RenderSystem.getShaderFogStart());
        if (shader.FOG_END != null) shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        if (shader.FOG_COLOR != null) shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        if (shader.FOG_SHAPE != null) shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        if (shader.TEXTURE_MATRIX != null) shader.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        if (shader.GAME_TIME != null) shader.GAME_TIME.set(RenderSystem.getShaderGameTime());
        // the chunk shaders offset by the last chunk drawn otherwise
        if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
        RenderSystem.setupShaderLights(shader);
        shader.apply();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        FLIGHTS.values().forEach(Flight::close);
        FLIGHTS.clear();
        Built built;
        while ((built = READY.poll()) != null) {
            built.buffer().release();
            POOL.add(built.builder());
        }
    }
}
