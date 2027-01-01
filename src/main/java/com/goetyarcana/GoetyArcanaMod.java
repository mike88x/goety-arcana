package com.goetyarcana;

import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModCreativeTabs;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModEntities;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModParticles;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Goety Arcana —— 诡厄巫法（Goety）附属模组。
 *
 * <p>当前物品：</p>
 * <ul>
 *   <li>裂魂聚晶（虚空系聚晶，固定 + 百分比伤害）；</li>
 *   <li>虚空镰刀（创造模式专属武器：360° 横扫、蓄力剑气、虚空之蚀、处决）。</li>
 * </ul>
 */
@Mod(GoetyArcanaMod.MOD_ID)
public class GoetyArcanaMod {

    public static final String MOD_ID = "goetyarcana";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public GoetyArcanaMod() {
        com.goetyarcana.arena.OmniforgeConfig.register();
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        // dev 构建才有 com.goetyarcana.dev.DevBootstrap；正式 jar 里不存在，直接跳过。
        try {
            Class.forName("com.goetyarcana.dev.DevBootstrap")
                    .getMethod("registerItems")
                    .invoke(null);
        } catch (ClassNotFoundException ignored) {
            // 正式版：没有 dev 内容
        } catch (ReflectiveOperationException e) {
            LOGGER.error("dev bootstrap failed", e);
        }
        ModItems.register(modBus);
        ModBlocks.register(modBus);
        com.goetyarcana.registry.ModBlockEntities.TYPES.register(modBus);
        com.goetyarcana.registry.ModStructurePoolElements.POOL_ELEMENTS.register(modBus);
        com.goetyarcana.registry.ModStructurePoolElements.STRUCTURES.register(modBus);
        ModEntities.register(modBus);
        ModEffects.register(modBus);
        ModParticles.register(modBus);
        com.goetyarcana.registry.ModSounds.register(modBus);
        ModCreativeTabs.register(modBus);
        com.goetyarcana.staff.FocusMenu.TYPES.register(modBus);
        ModNetwork.register();
        modBus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) ->
                event.enqueueWork(() -> com.Polarice3.Goety.api.ritual.RitualType.addRitualType(
                        "omniforge", new com.goetyarcana.staff.OmniforgeRitualType())));
        // 注意：SpawnPlacements 必须在 FMLCommonSetup（实体已注册）里登记，
        // 在构造函数里直接 get() 会抛 "Registry Object not present"。
        modBus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) ->
                event.enqueueWork(() -> net.minecraft.world.entity.SpawnPlacements.register(
                        ModEntities.VOID_CREEPER.get(),
                        net.minecraft.world.entity.SpawnPlacements.Type.ON_GROUND,
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        com.goetyarcana.entity.VoidCreeper::checkSpawnRules)));
        com.goetyarcana.registry.ModEnchantments.ENCHANTMENTS.register(modBus);
        modBus.addListener(com.goetyarcana.registry.DreamSpawns::register);
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) -> {
            event.put(ModEntities.DREAM_MIMIC.get(), com.goetyarcana.entity.DreamMimicEntity.createAttributes().build());
            event.put(ModEntities.OMNIFORGE_REVENANT.get(), com.goetyarcana.entity.OmniforgeRevenantEntity.createAttributes().build());
            event.put(ModEntities.SANCTUM_WARDEN.get(), com.goetyarcana.entity.SanctumWardenEntity.createAttributes().build());
            event.put(ModEntities.DREAM_GAZER.get(), com.goetyarcana.entity.DreamGazerEntity.createAttributes().build());
            event.put(ModEntities.SOUL_TRICKSTER.get(), com.goetyarcana.entity.SoulTricksterEntity.createAttributes().build());
            event.put(ModEntities.MOSS_FAWN.get(), com.goetyarcana.entity.MossFawnEntity.createAttributes().build());
            event.put(ModEntities.LUNAR_HARE.get(), com.goetyarcana.entity.LunarHareEntity.createAttributes().build());
            event.put(ModEntities.LUNAR_SNAIL.get(), com.goetyarcana.entity.LunarSnailEntity.createAttributes().build());
            event.put(ModEntities.DREAM_JELLY.get(), com.goetyarcana.entity.DreamJellyEntity.createAttributes().build());
            event.put(ModEntities.DREAM_MANTA.get(), com.goetyarcana.entity.DreamMantaEntity.createAttributes().build());
            event.put(ModEntities.SOUL_BULWARK.get(), com.goetyarcana.entity.SoulBulwarkEntity.createAttributes().build());
            event.put(ModEntities.SOUL_CANTOR.get(), com.goetyarcana.entity.SoulCantorEntity.createAttributes().build());
        });

        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(com.goetyarcana.registry.ModEntities.SHRIEK_AMALGAM.get(),
                        com.goetyarcana.entity.ShriekAmalgamEntity.createAttributes().build()));
        // 生物实体必须在这里登记属性表，否则构造时 AttributeSupplier 为 null 直接崩
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(com.goetyarcana.registry.ModEntities.RIMECASTER_LICH.get(),
                        com.goetyarcana.entity.RimecasterLichEntity.createAttributes().build()));
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(com.goetyarcana.registry.ModEntities.SHRIEK_WRAITH.get(),
                        com.goetyarcana.entity.ShriekWraithEntity.createAttributes().build()));
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(com.goetyarcana.registry.ModEntities.SHRIEK_LANTERNBEARER.get(),
                        com.goetyarcana.entity.ShriekLanternbearerEntity.createAttributes().build()));
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(com.goetyarcana.registry.ModEntities.RIFT_STALKER.get(),
                        com.goetyarcana.entity.RiftStalkerEntity.createAttributes().build()));
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(ModEntities.VOID_CREEPER_SERVANT.get(),
                        com.goetyarcana.entity.VoidCreeperServant.createAttributes().build()));
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(ModEntities.ENCHANTED_VOID_CREEPER_SERVANT.get(),
                        com.goetyarcana.entity.EnchantedVoidCreeperServant.createAttributes().build()));
        modBus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent event) ->
                event.put(ModEntities.VOID_CREEPER.get(),
                        com.goetyarcana.entity.VoidCreeper.createAttributes().build()));
    }
}
