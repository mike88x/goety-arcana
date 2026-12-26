package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.ScytheWaveEntity;
import com.goetyarcana.entity.BrimstoneRainEntity;
import com.goetyarcana.entity.InfernalFireballEntity;
import com.goetyarcana.entity.InfernalPillarEntity;
import com.goetyarcana.entity.SoulBurstEntity;
import com.goetyarcana.entity.SoulBulwarkEntity;
import com.goetyarcana.entity.SanctumGateEntity;
import com.goetyarcana.entity.SoulCantorEntity;
import com.goetyarcana.entity.SoulArrowEntity;
import com.goetyarcana.entity.SoulPhoenixEntity;
import com.goetyarcana.entity.VoidBoltEntity;
import com.goetyarcana.entity.VoidMissileEntity;
import com.goetyarcana.entity.VoidCreeperServant;
import com.goetyarcana.entity.VoidExplosionEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, GoetyArcanaMod.MOD_ID);

    public static final RegistryObject<EntityType<com.goetyarcana.entity.DreamMimicEntity>> DREAM_MIMIC =
            ENTITY_TYPES.register("dream_mimic", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.DreamMimicEntity::new, MobCategory.MONSTER)
                    .sized(0.8F, 1.9F).clientTrackingRange(12)
                    .build(GoetyArcanaMod.MOD_ID + ":dream_mimic"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.OmniforgeRevenantEntity>> OMNIFORGE_REVENANT =
            ENTITY_TYPES.register("omniforge_revenant", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.OmniforgeRevenantEntity::new, MobCategory.MONSTER)
                    .sized(1.65F, 4.1F).fireImmune().clientTrackingRange(12).updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":omniforge_revenant"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.SanctumWardenEntity>> SANCTUM_WARDEN =
            ENTITY_TYPES.register("sanctum_warden", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.SanctumWardenEntity::new, MobCategory.MONSTER)
                    .sized(0.7F, 2.0F).clientTrackingRange(14)
                    .build(GoetyArcanaMod.MOD_ID + ":sanctum_warden"));
    public static final RegistryObject<EntityType<com.goetyarcana.entity.DreamGazerEntity>> DREAM_GAZER =
            ENTITY_TYPES.register("dream_gazer", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.DreamGazerEntity::new, MobCategory.MONSTER).sized(1.1F, 1.5F)
                    .build(GoetyArcanaMod.MOD_ID + ":dream_gazer"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.SoulTricksterEntity>> SOUL_TRICKSTER =
            ENTITY_TYPES.register("soul_trickster", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.SoulTricksterEntity::new, MobCategory.MONSTER).sized(0.65F, 0.95F)
                    .build(GoetyArcanaMod.MOD_ID + ":soul_trickster"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.MossFawnEntity>> MOSS_FAWN =
            ENTITY_TYPES.register("moss_fawn", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.MossFawnEntity::new, MobCategory.CREATURE).sized(0.8F, 1.25F)
                    .build(GoetyArcanaMod.MOD_ID + ":moss_fawn"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.LunarHareEntity>> LUNAR_HARE =
            ENTITY_TYPES.register("lunar_hare", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.LunarHareEntity::new, MobCategory.CREATURE).sized(0.5F, 0.6F)
                    .build(GoetyArcanaMod.MOD_ID + ":lunar_hare"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.LunarSnailEntity>> LUNAR_SNAIL =
            ENTITY_TYPES.register("lunar_snail", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.LunarSnailEntity::new, MobCategory.CREATURE).sized(0.6F, 0.45F)
                    .build(GoetyArcanaMod.MOD_ID + ":lunar_snail"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.DreamJellyEntity>> DREAM_JELLY =
            ENTITY_TYPES.register("dream_jelly", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.DreamJellyEntity::new, MobCategory.AMBIENT).sized(0.85F, 1F)
                    .build(GoetyArcanaMod.MOD_ID + ":dream_jelly"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.DreamMantaEntity>> DREAM_MANTA =
            ENTITY_TYPES.register("dream_manta", () -> EntityType.Builder
                    .of(com.goetyarcana.entity.DreamMantaEntity::new, MobCategory.AMBIENT).sized(1.9F, 0.85F)
                    .build(GoetyArcanaMod.MOD_ID + ":dream_manta"));

    public static final RegistryObject<EntityType<SanctumGateEntity>> SANCTUM_GATE =
            ENTITY_TYPES.register("sanctum_gate", () -> EntityType.Builder
                    .of(SanctumGateEntity::new, MobCategory.MISC).sized(3, 3).noSave().noSummon()
                    .build(GoetyArcanaMod.MOD_ID + ":sanctum_gate"));

    public static final RegistryObject<EntityType<SoulBulwarkEntity>> SOUL_BULWARK =
            ENTITY_TYPES.register("soul_bulwark", () -> EntityType.Builder
                    .of(SoulBulwarkEntity::new, MobCategory.MONSTER).sized(1.1F, 2.5F)
                    .build(GoetyArcanaMod.MOD_ID + ":soul_bulwark"));
    public static final RegistryObject<EntityType<SoulCantorEntity>> SOUL_CANTOR =
            ENTITY_TYPES.register("soul_cantor", () -> EntityType.Builder
                    .of(SoulCantorEntity::new, MobCategory.MONSTER).sized(0.85F, 2.55F)
                    .build(GoetyArcanaMod.MOD_ID + ":soul_cantor"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.RimecasterLichEntity>> RIMECASTER_LICH =
            ENTITY_TYPES.register("rimecaster_lich", () -> EntityType.Builder
                    .<com.goetyarcana.entity.RimecasterLichEntity>of(
                            com.goetyarcana.entity.RimecasterLichEntity::new, MobCategory.MONSTER)
                    .sized(1.0F, 2.9F).clientTrackingRange(16).build(GoetyArcanaMod.MOD_ID + ":rimecaster_lich"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.FallingIcicleEntity>> FALLING_ICICLE =
            ENTITY_TYPES.register("falling_icicle", () -> EntityType.Builder
                    .<com.goetyarcana.entity.FallingIcicleEntity>of(
                            com.goetyarcana.entity.FallingIcicleEntity::new, MobCategory.MISC)
                    .sized(0.7F, 1.6F).clientTrackingRange(8).build(GoetyArcanaMod.MOD_ID + ":falling_icicle"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.GlacierSpikeEntity>> GLACIER_SPIKE =
            ENTITY_TYPES.register("glacier_spike", () -> EntityType.Builder
                    .<com.goetyarcana.entity.GlacierSpikeEntity>of(
                            com.goetyarcana.entity.GlacierSpikeEntity::new, MobCategory.MISC)
                    .sized(0.8F, 1.8F).clientTrackingRange(8).build(GoetyArcanaMod.MOD_ID + ":glacier_spike"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.IceBarrierPillarEntity>> ICE_BARRIER_PILLAR =
            ENTITY_TYPES.register("ice_barrier_pillar", () -> EntityType.Builder
                    .<com.goetyarcana.entity.IceBarrierPillarEntity>of(
                            com.goetyarcana.entity.IceBarrierPillarEntity::new, MobCategory.MISC)
                    .sized(1.15F, 2.8F).clientTrackingRange(8).build(GoetyArcanaMod.MOD_ID + ":ice_barrier_pillar"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.FrostOrbEntity>> FROST_ORB =
            ENTITY_TYPES.register("frost_orb", () -> EntityType.Builder
                    .<com.goetyarcana.entity.FrostOrbEntity>of(
                            com.goetyarcana.entity.FrostOrbEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(1).build(GoetyArcanaMod.MOD_ID + ":frost_orb"));

    /** 骸骨臂炮弹。 */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.ShriekmawBoltEntity>> SHRIEKMAW_BOLT =
            ENTITY_TYPES.register("shriekmaw_bolt", () -> EntityType.Builder
                    .<com.goetyarcana.entity.ShriekmawBoltEntity>of(
                            com.goetyarcana.entity.ShriekmawBoltEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F).clientTrackingRange(8).updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":shriekmaw_bolt"));

    /** 尖啸之夜限定精英：尖啸拼骸。 */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.ShriekAmalgamEntity>> SHRIEK_AMALGAM =
            ENTITY_TYPES.register("shriek_amalgam", () -> EntityType.Builder
                    .<com.goetyarcana.entity.ShriekAmalgamEntity>of(
                            com.goetyarcana.entity.ShriekAmalgamEntity::new, MobCategory.MONSTER)
                    .sized(1.35F, 3.05F).clientTrackingRange(16).build(GoetyArcanaMod.MOD_ID + ":shriek_amalgam"));

    /** 尖啸之夜 Phase 2B 专属小怪。 */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.ShriekWraithEntity>> SHRIEK_WRAITH =
            ENTITY_TYPES.register("shriek_wraith", () -> EntityType.Builder
                    .<com.goetyarcana.entity.ShriekWraithEntity>of(
                            com.goetyarcana.entity.ShriekWraithEntity::new, MobCategory.MONSTER)
                    .sized(0.7F, 1.85F).clientTrackingRange(10).build(GoetyArcanaMod.MOD_ID + ":shriek_wraith"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.ShriekLanternbearerEntity>> SHRIEK_LANTERNBEARER =
            ENTITY_TYPES.register("shriek_lanternbearer", () -> EntityType.Builder
                    .<com.goetyarcana.entity.ShriekLanternbearerEntity>of(
                            com.goetyarcana.entity.ShriekLanternbearerEntity::new, MobCategory.MONSTER)
                    .sized(0.7F, 2.0F).clientTrackingRange(10).build(GoetyArcanaMod.MOD_ID + ":shriek_lanternbearer"));

    public static final RegistryObject<EntityType<com.goetyarcana.entity.RiftStalkerEntity>> RIFT_STALKER =
            ENTITY_TYPES.register("rift_stalker", () -> EntityType.Builder
                    .<com.goetyarcana.entity.RiftStalkerEntity>of(
                            com.goetyarcana.entity.RiftStalkerEntity::new, MobCategory.MONSTER)
                    .sized(0.9F, 1.15F).clientTrackingRange(10).build(GoetyArcanaMod.MOD_ID + ":rift_stalker"));

    /** 尖啸之夜跨维度裂隙（3D 外观由客户端绘制，实体本身不渲染）。 */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.ShriekRiftEntity>> SHRIEK_RIFT =
            ENTITY_TYPES.register("shriek_rift", () -> EntityType.Builder
                    .<com.goetyarcana.entity.ShriekRiftEntity>of(
                            com.goetyarcana.entity.ShriekRiftEntity::new, MobCategory.MISC)
                    .sized(1.6F, 2.6F)
                    .clientTrackingRange(10)
                    .updateInterval(5)
                    .build(GoetyArcanaMod.MOD_ID + ":shriek_rift"));

    /** 灵魂弹 */
    public static final RegistryObject<EntityType<SoulBurstEntity>> SOUL_BURST =
            ENTITY_TYPES.register("soul_burst", () -> EntityType.Builder
                    .<SoulBurstEntity>of(SoulBurstEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(10)
                    // 每 tick 同步一次位置，高速飞行时客户端插值才不会一跳一跳
                    .updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":soul_burst"));

    /** 灵魂箭（灵魂能量转化的普通箭） */
    public static final RegistryObject<EntityType<SoulArrowEntity>> SOUL_ARROW =
            ENTITY_TYPES.register("soul_arrow", () -> EntityType.Builder
                    .<SoulArrowEntity>of(SoulArrowEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":soul_arrow"));

    /** 灵魂凤凰（满蓄灵魂长弓放出的飞行灵体） */
    public static final RegistryObject<EntityType<SoulPhoenixEntity>> SOUL_PHOENIX =
            ENTITY_TYPES.register("soul_phoenix", () -> EntityType.Builder
                    .<SoulPhoenixEntity>of(SoulPhoenixEntity::new, MobCategory.MISC)
                    .sized(1.4F, 1.4F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":soul_phoenix"));

    /** 镰刀剑气（以玩家为中心扩散的扇形能量环） */
    public static final RegistryObject<EntityType<ScytheWaveEntity>> SCYTHE_WAVE =
            ENTITY_TYPES.register("scythe_wave", () -> EntityType.Builder
                    .<ScytheWaveEntity>of(ScytheWaveEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":scythe_wave"));

    /** 虚空弩矢 */
    public static final RegistryObject<EntityType<VoidBoltEntity>> VOID_BOLT =
            ENTITY_TYPES.register("void_bolt", () -> EntityType.Builder
                    .<VoidBoltEntity>of(VoidBoltEntity::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":void_bolt"));

    /** 虚空爆炸表现动画 */
    public static final RegistryObject<EntityType<VoidExplosionEntity>> VOID_EXPLOSION =
            ENTITY_TYPES.register("void_explosion", () -> EntityType.Builder
                    .<VoidExplosionEntity>of(VoidExplosionEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":void_explosion"));

    public static final RegistryObject<EntityType<VoidMissileEntity>> VOID_MISSILE =
            ENTITY_TYPES.register("void_missile", () -> EntityType.Builder
                    .<VoidMissileEntity>of(VoidMissileEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F).clientTrackingRange(8).updateInterval(1)
                    .noSave().noSummon()
                    .build(GoetyArcanaMod.MOD_ID + ":void_missile"));

    /** 处决 debuff 结束时的专属斩击动画 */

    /** 虚空苦力怕仆从 */
    public static final RegistryObject<EntityType<VoidCreeperServant>> VOID_CREEPER_SERVANT =
            ENTITY_TYPES.register("void_creeper_servant", () -> EntityType.Builder
                    .<VoidCreeperServant>of(VoidCreeperServant::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.7F)
                    .clientTrackingRange(10)
                    .build(GoetyArcanaMod.MOD_ID + ":void_creeper_servant"));

    /** 自然生成的虚空苦力怕（末地外岛，中立） */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.VoidCreeper>> VOID_CREEPER =
            ENTITY_TYPES.register("void_creeper", () -> EntityType.Builder
                    .<com.goetyarcana.entity.VoidCreeper>of(com.goetyarcana.entity.VoidCreeper::new,
                            MobCategory.MONSTER)
                    .sized(0.6F, 1.7F)
                    .clientTrackingRange(10)
                    .build(GoetyArcanaMod.MOD_ID + ":void_creeper"));

    /** 附魔虚空苦力怕仆从（虚空魔杖施法时 30% 替换） */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.EnchantedVoidCreeperServant>>
            ENCHANTED_VOID_CREEPER_SERVANT =
            ENTITY_TYPES.register("enchanted_void_creeper_servant", () -> EntityType.Builder
                    .<com.goetyarcana.entity.EnchantedVoidCreeperServant>of(
                            com.goetyarcana.entity.EnchantedVoidCreeperServant::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.7F)
                    .clientTrackingRange(10)
                    .build(GoetyArcanaMod.MOD_ID + ":enchanted_void_creeper_servant"));

    /** 荆棘藤缚的种子 */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.BrambleSeedEntity>> BRAMBLE_SEED =
            ENTITY_TYPES.register("bramble_seed", () -> EntityType.Builder
                    .<com.goetyarcana.entity.BrambleSeedEntity>of(com.goetyarcana.entity.BrambleSeedEntity::new,
                            MobCategory.MISC)
                    .sized(0.25F, 0.25F)                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build(GoetyArcanaMod.MOD_ID + ":bramble_seed"));

    /** 缠在目标身上的藤蔓 */
    public static final RegistryObject<EntityType<com.goetyarcana.entity.BrambleVinesEntity>> BRAMBLE_VINES =
            ENTITY_TYPES.register("bramble_vines", () -> EntityType.Builder
                    .<com.goetyarcana.entity.BrambleVinesEntity>of(
                            com.goetyarcana.entity.BrambleVinesEntity::new, MobCategory.MISC)
                    .sized(1.2F, 2.2F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build(GoetyArcanaMod.MOD_ID + ":bramble_vines"));

    public static final RegistryObject<EntityType<InfernalFireballEntity>> INFERNAL_FIREBALL =
            ENTITY_TYPES.register("infernal_fireball", () -> EntityType.Builder
                    .<InfernalFireballEntity>of(InfernalFireballEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build(GoetyArcanaMod.MOD_ID + ":infernal_fireball"));

    public static final RegistryObject<EntityType<InfernalPillarEntity>> INFERNAL_PILLAR =
            ENTITY_TYPES.register("infernal_pillar", () -> EntityType.Builder
                    .<InfernalPillarEntity>of(InfernalPillarEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(10)
                    .updateInterval(10)
                    .build(GoetyArcanaMod.MOD_ID + ":infernal_pillar"));

    public static final RegistryObject<EntityType<BrimstoneRainEntity>> BRIMSTONE_RAIN =
            ENTITY_TYPES.register("brimstone_rain", () -> EntityType.Builder
                    .<BrimstoneRainEntity>of(BrimstoneRainEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(4)
                    .updateInterval(20)
                    .build(GoetyArcanaMod.MOD_ID + ":brimstone_rain"));

    private ModEntities() {
    }

    public static void register(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
    }
}


