package com.onepunchcrafts.common;

import com.onepunchcrafts.common.effect.RadiationEffect;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/** The mod's own status effects, registered with Minecraft so they work on any creature. */
public final class RegisterEffects {
    public static final DeferredRegister<MobEffect> REGISTRY = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, MODID);
    public static final RegistryObject<MobEffect> RADIATION = REGISTRY.register("radiation", RadiationEffect::new);

    private RegisterEffects() {}

    public static void register(IEventBus eventBus) {
        REGISTRY.register(eventBus);
    }
}
