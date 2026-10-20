package com.onepunchcrafts.common.entity;

import com.onepunchcrafts.OnePunchCrafts;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Bosses are summoned explicitly; no world-generation or natural-spawn side effects. */
@Mod.EventBusSubscriber(modid = OnePunchCrafts.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, OnePunchCrafts.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, OnePunchCrafts.MODID);
    public static final RegistryObject<EntityType<BorosEntity>> BOROS = ENTITIES.register("boros", () ->
            EntityType.Builder.of(BorosEntity::new, MobCategory.MONSTER).sized(.9f, 2.65f)
                    .clientTrackingRange(12).updateInterval(2).fireImmune().build("onepunchcrafts:boros"));
    public static final RegistryObject<Item> BOROS_SPAWN_EGG = ITEMS.register("boros_spawn_egg", () ->
            new ForgeSpawnEggItem(BOROS, 0x19223F, 0xEA85BC, new Item.Properties()));
    private ModEntities() {}
    public static void register(IEventBus bus) { ENTITIES.register(bus); ITEMS.register(bus); }
    @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event) {
        event.put(BOROS.get(), BorosEntity.attributes().build());
    }
    @SubscribeEvent public static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) event.accept(BOROS_SPAWN_EGG);
    }
}
