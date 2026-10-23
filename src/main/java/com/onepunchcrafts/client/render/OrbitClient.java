package com.onepunchcrafts.client.render;

import com.onepunchcrafts.network.packet.TableFlipPacket;
import com.onepunchcrafts.runtime.combat.OrbitTableFlip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A rider's side of the orbit throw (OrbitTableFlip, server side TableFlipOrbit): the arc's clock for the
 * sky, the moves to and from the islands without the "loading terrain" screen, hidden under a flash (white
 * going up, fire coming down), and on the islands the air's colour as fog, the wind and the reentry fire.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class OrbitClient {
    private static final ResourceLocation ORBIT = new ResourceLocation("onepunchcrafts", "orbit");
    private static final int FLASH_TICKS = 30;
    /** A move expected for this long at most: past it, the next loading screen is a normal one. */
    private static final int TRANSFER_TICKS = 100;
    private static final Vec3 HORIZON = new Vec3(0.62, 0.76, 0.95), FIRE = new Vec3(1.0, 0.42, 0.08);

    private static long liftTime = Long.MIN_VALUE;
    private static int transfer, flash;
    /** Ticks left of the fire around a rider coming back down through the burning air. */
    private static int fallFire;
    private static boolean fireFlash;

    private OrbitClient() {}

    /** DEPART and HOME: a move is coming, and with it the flash. */
    public static void receive(TableFlipPacket packet) {
        liftTime = packet.time;
        transfer = TRANSFER_TICKS;
        flash = FLASH_TICKS;
        fireFlash = packet.kind == TableFlipPacket.HOME;
        ClientLevel level = Minecraft.getInstance().level;
        if (fireFlash && level != null && OrbitTableFlip.heat(level.getGameTime() - liftTime) > 0.3)
            fallFire = OrbitTableFlip.RETURN_LEAD + 20;
    }

    static boolean inOrbit(ClientLevel level) { return level != null && level.dimension().location().equals(ORBIT); }

    /** Ticks since the throw, for the sky; the top of the arc when it is not known (logged in up there). */
    static double tick(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || liftTime == Long.MIN_VALUE) return OrbitTableFlip.FALL_TICKS / 2.0;
        return Math.max(0, level.getGameTime() - liftTime + partial);
    }

    /** The air's colour where the islands are: sky blue, black in space, burning on the way down. */
    static Vec3 fogColor() {
        double tick = tick(0);
        Vec3 air = HORIZON.scale(1 - OrbitTableFlip.space(tick));
        double heat = OrbitTableFlip.heat(tick);
        return air.scale(1 - heat * 0.7).add(FIRE.scale(heat * 0.7));
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (transfer <= 0) return;
        // a new level opens "joining world" (Minecraft.setLevel) and then "loading terrain": neither shows,
        // the flash covers the move, and the player stays put until the chunk under them arrives
        if (event.getNewScreen() instanceof ProgressScreen) event.setCanceled(true);
        else if (event.getNewScreen() instanceof ReceivingLevelScreen) {
            transfer = 0;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        if (flash <= 0) return;
        float alpha = Math.min(1, (flash - event.getPartialTick()) / (FLASH_TICKS * 0.6f));
        int a = (int) (Math.max(0, alpha) * 255) << 24;
        int colour = fireFlash ? 0xFF7A1E : 0xFFFFFF;
        var graphics = event.getGuiGraphics();
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), a | colour);
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        if (!inOrbit(Minecraft.getInstance().level)) return;
        // nothing out there to fog: the islands stay sharp against the sky
        event.setNearPlaneDistance(event.getFarPlaneDistance() * 2);
        event.setFarPlaneDistance(event.getFarPlaneDistance() * 3);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (!inOrbit(Minecraft.getInstance().level)) return;
        Vec3 colour = fogColor();
        event.setRed((float) colour.x);
        event.setGreen((float) colour.y);
        event.setBlue((float) colour.z);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) return;
        if (flash > 0) flash--;
        if (transfer > 0) transfer--;
        ClientLevel level = Minecraft.getInstance().level;
        Player player = Minecraft.getInstance().player;
        if (level == null || player == null) return;
        RandomSource random = level.getRandom();
        if (fallFire > 0) {
            // falling back home: the fire trails the rider until the ground
            fallFire = player.onGround() ? 0 : fallFire - 1;
            for (int i = 0; i < 6; i++)
                level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME,
                        player.getX() + (random.nextDouble() - 0.5) * 3, player.getY() - 1 - random.nextDouble() * 2,
                        player.getZ() + (random.nextDouble() - 0.5) * 3, 0, 0.8, 0);
        }
        if (!inOrbit(level)) return;
        double tick = tick(0);
        double heat = OrbitTableFlip.heat(tick);
        // the reentry: the air burning past, upward, and its roar
        for (int i = 0; i < heat * 14; i++) {
            Vec3 at = player.position().add((random.nextDouble() - 0.5) * 40, (random.nextDouble() - 0.7) * 20, (random.nextDouble() - 0.5) * 40);
            level.addAlwaysVisibleParticle(random.nextInt(4) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, true,
                    at.x, at.y, at.z, 0, 1.2 + random.nextDouble(), 0);
        }
        if (heat > 0.2 && level.getGameTime() % 30 == 0)
            level.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_AMBIENT, SoundSource.AMBIENT,
                    (float) (2 * heat), 0.5f, false);
        // the wind while still in the air, going up and coming down
        double air = 1 - OrbitTableFlip.space(tick);
        if (air > 0.05 && level.getGameTime() % 80 == 0)
            level.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.ELYTRA_FLYING, SoundSource.AMBIENT,
                    (float) (0.6 * air), 0.5f, false);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        liftTime = Long.MIN_VALUE;
        transfer = flash = fallFire = 0;
    }
}
