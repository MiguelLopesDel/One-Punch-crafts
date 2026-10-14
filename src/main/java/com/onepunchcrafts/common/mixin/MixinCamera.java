package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.client.render.GarouAscensionCinematic;
import com.onepunchcrafts.client.render.GarouAscensionScript;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets a cinematic place the camera. Forge's camera event only exposes the angles, so the
 * position is set here, after vanilla's own setup, blended by the shot's weight.
 */
@Mixin(Camera.class)
public abstract class MixinCamera {
    @Shadow private boolean detached;
    @Shadow private Vec3 position;
    @Shadow private float xRot;
    @Shadow private float yRot;

    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void onepunchcrafts$cinematicShot(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                                              float partialTick, CallbackInfo callback) {
        GarouAscensionScript.Shot shot = GarouAscensionCinematic.cameraShot(partialTick);
        if (shot == null) return;
        float weight = shot.weight();
        setRotation(Mth.rotLerp(weight, yRot, shot.yaw()), Mth.lerp(weight, xRot, shot.pitch()));
        setPosition(position.lerp(shot.position(), weight));
        // Away from the eyes the caster's own body must be drawn, like third person.
        if (position.distanceToSqr(entity.getEyePosition(partialTick)) > 0.36) this.detached = true;
    }
}
