package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.VoidScytheBalance;
import com.goetyarcana.item.SoulWayfinderItem;
import com.goetyarcana.registry.ModEntities;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.client.renderer.item.CompassItemPropertyFunction;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端注册：剑气渲染器 + 物品模型/蓄力属性。
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientEvents {
    public static boolean mantaAscending() {
        return Minecraft.getInstance().options.keyJump.isDown();
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> {
            if (tint != 1 && tint != 2) return 0xFFFFFF;
            Minecraft mc = Minecraft.getInstance();
            int idle = tint == 1 ? 0x7040B2 : 0xA876E4;
            if (mc.level == null || mc.player == null) return idle;
            double distance = SoulWayfinderItem.distanceToTarget(mc.level, stack, mc.player);
            long time = mc.level.getGameTime();
            if (distance < 0) return scaleRgb(idle, 0.72F + 0.28F * (float) Math.sin(time * 0.08D));
            if (distance < SoulWayfinderItem.ARRIVAL_RADIUS) return 0xFFFFFF;
            float near = (float) Mth.clamp((300.0D - distance) / (300.0D - SoulWayfinderItem.ARRIVAL_RADIUS), 0, 1);
            double speed = distance >= 300 ? 0.16D : distance >= 100 ? 0.39D : 1.25D;
            float pulse = 0.825F + 0.175F * (float) Math.sin(time * speed);
            int color = tint == 2 ? lerpRgb(0x40A8C8, 0xF2FFFF, near) : lerpRgb(0x1C7694, 0x9CF4FF, near);
            return scaleRgb(color, pulse);
        }, ModItems.SOUL_WAYFINDER.get());
    }

    private static int scaleRgb(int rgb, float scale) {
        return lerpRgb(0, rgb, scale);
    }

    private static int lerpRgb(int start, int end, float t) {
        int rgb = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            rgb |= Math.round(Mth.lerp(t, (start >> shift) & 255, (end >> shift) & 255)) << shift;
        }
        return rgb;
    }


    /** 全局客户端动画计时，用来切换镰刀的 8 张静态帧模型。 */
    private static int animationTick;

    private ClientEvents() {
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        OmniforgeLootClient.registerTrophy(event);
        event.registerEntityRenderer(ModEntities.DREAM_MIMIC.get(), com.goetyarcana.client.renderer.DreamMimicRenderer::new);
        event.registerEntityRenderer(ModEntities.OMNIFORGE_REVENANT.get(), com.goetyarcana.client.renderer.OmniforgeRenderer::new);
        event.registerEntityRenderer(ModEntities.SANCTUM_WARDEN.get(), com.goetyarcana.client.renderer.SanctumWardenRenderer::new);
        event.registerEntityRenderer(ModEntities.DREAM_GAZER.get(), com.goetyarcana.client.renderer.DreamGazerRenderer::new);
        event.registerEntityRenderer(ModEntities.SOUL_TRICKSTER.get(), com.goetyarcana.client.renderer.SoulTricksterRenderer::new);
        event.registerEntityRenderer(ModEntities.MOSS_FAWN.get(), com.goetyarcana.client.renderer.MossFawnRenderer::new);
        event.registerEntityRenderer(ModEntities.LUNAR_HARE.get(), com.goetyarcana.client.renderer.LunarHareRenderer::new);
        event.registerEntityRenderer(ModEntities.LUNAR_SNAIL.get(), com.goetyarcana.client.renderer.LunarSnailRenderer::new);
        event.registerEntityRenderer(ModEntities.DREAM_JELLY.get(), com.goetyarcana.client.renderer.DreamJellyRenderer::new);
        event.registerEntityRenderer(ModEntities.DREAM_MANTA.get(), com.goetyarcana.client.renderer.DreamMantaRenderer::new);
        event.registerEntityRenderer(ModEntities.SOUL_BURST.get(), SoulBurstRenderer::new);
        event.registerEntityRenderer(ModEntities.BRIMSTONE_RAIN.get(),
                net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.SHRIEKMAW_BOLT.get(),
                com.goetyarcana.client.renderer.ShriekmawBoltRenderer::new);
        event.registerEntityRenderer(ModEntities.RIMECASTER_LICH.get(),
                com.goetyarcana.client.renderer.RimecasterLichRenderer::new);
        event.registerEntityRenderer(ModEntities.FALLING_ICICLE.get(),
                com.goetyarcana.client.renderer.FallingIcicleRenderer::new);
        event.registerEntityRenderer(ModEntities.GLACIER_SPIKE.get(),
                com.goetyarcana.client.renderer.GlacierSpikeRenderer::new);
        event.registerEntityRenderer(ModEntities.ICE_BARRIER_PILLAR.get(),
                com.goetyarcana.client.renderer.IceBarrierPillarRenderer::new);
        event.registerEntityRenderer(ModEntities.FROST_ORB.get(),
                com.goetyarcana.client.renderer.FrostOrbRenderer::new);
        event.registerEntityRenderer(ModEntities.SANCTUM_GATE.get(), com.goetyarcana.client.renderer.SanctumGateRenderer::new);
        event.registerEntityRenderer(ModEntities.SOUL_BULWARK.get(), com.goetyarcana.client.renderer.SoulBulwarkRenderer::new);
        event.registerEntityRenderer(ModEntities.SOUL_CANTOR.get(), com.goetyarcana.client.renderer.SoulCantorRenderer::new);
        event.registerEntityRenderer(ModEntities.SHRIEK_AMALGAM.get(),
                com.goetyarcana.client.renderer.ShriekAmalgamRenderer::new);
        event.registerEntityRenderer(ModEntities.SHRIEK_WRAITH.get(),
                com.goetyarcana.client.renderer.ShriekWraithRenderer::new);
        event.registerEntityRenderer(ModEntities.SHRIEK_LANTERNBEARER.get(),
                com.goetyarcana.client.renderer.ShriekLanternbearerRenderer::new);
        event.registerEntityRenderer(ModEntities.RIFT_STALKER.get(),
                com.goetyarcana.client.renderer.RiftStalkerRenderer::new);
        event.registerEntityRenderer(ModEntities.SHRIEK_RIFT.get(),
                net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.INFERNAL_PILLAR.get(),
                net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.INFERNAL_FIREBALL.get(),
                com.goetyarcana.client.renderer.InfernalFireballRenderer::new);
        event.registerEntityRenderer(ModEntities.SCYTHE_WAVE.get(), ScytheWaveRenderer::new);
        event.registerEntityRenderer(ModEntities.VOID_BOLT.get(), VoidBoltRenderer::new);
        event.registerEntityRenderer(ModEntities.VOID_MISSILE.get(), VoidMissileRenderer::new);
        event.registerEntityRenderer(ModEntities.VOID_EXPLOSION.get(), VoidExplosionRenderer::new);
        event.registerEntityRenderer(ModEntities.BRAMBLE_SEED.get(), BrambleSeedRenderer::new);
        event.registerEntityRenderer(ModEntities.BRAMBLE_VINES.get(), BrambleVinesRenderer::new);
        event.registerEntityRenderer(ModEntities.VOID_CREEPER_SERVANT.get(), VoidCreeperServantRenderer::new);
        event.registerEntityRenderer(ModEntities.ENCHANTED_VOID_CREEPER_SERVANT.get(), EnchantedVoidCreeperServantRenderer::new);
        event.registerEntityRenderer(ModEntities.VOID_CREEPER.get(), VoidCreeperRenderer::new);
        event.registerEntityRenderer(ModEntities.SOUL_PHOENIX.get(),
                com.goetyarcana.client.renderer.SoulPhoenixRenderer::new);
        event.registerEntityRenderer(ModEntities.SOUL_ARROW.get(),
                com.goetyarcana.client.renderer.SoulArrowRenderer::new);
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(
            net.minecraftforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(com.goetyarcana.client.model.DreamMimicModel.LAYER_LOCATION, com.goetyarcana.client.model.DreamMimicModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SanctumWardenWarriorModel.LAYER_LOCATION, com.goetyarcana.client.model.SanctumWardenWarriorModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SanctumWardenMageModel.LAYER_LOCATION, com.goetyarcana.client.model.SanctumWardenMageModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SanctumWardenSummonerModel.LAYER_LOCATION, com.goetyarcana.client.model.SanctumWardenSummonerModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SanctumWardenRangerModel.LAYER_LOCATION, com.goetyarcana.client.model.SanctumWardenRangerModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.OmniforgeRevenantModel.LAYER_LOCATION, com.goetyarcana.client.model.OmniforgeRevenantModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.DreamGazerModel.LAYER_LOCATION,
                com.goetyarcana.client.model.DreamGazerModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SoulTricksterModel.LAYER_LOCATION,
                com.goetyarcana.client.model.SoulTricksterModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.MossFawnModel.LAYER_LOCATION,
                com.goetyarcana.client.model.MossFawnModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.LunarHareModel.LAYER_LOCATION,
                com.goetyarcana.client.model.LunarHareModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.LunarSnailModel.LAYER_LOCATION,
                com.goetyarcana.client.model.LunarSnailModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.DreamJellyModel.LAYER_LOCATION,
                com.goetyarcana.client.model.DreamJellyModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.DreamMantaModel.LAYER_LOCATION,
                com.goetyarcana.client.model.DreamMantaModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SoulBulwarkModel.LAYER_LOCATION,
                com.goetyarcana.client.model.SoulBulwarkModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SoulCantorModel.LAYER_LOCATION,
                com.goetyarcana.client.model.SoulCantorModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.RimecasterStaffModel.LAYER_LOCATION,
                com.goetyarcana.client.model.RimecasterStaffModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.RimecasterLichModel.LAYER_LOCATION,
                com.goetyarcana.client.model.RimecasterLichModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.FallingIcicleModel.LAYER_LOCATION,
                com.goetyarcana.client.model.FallingIcicleModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.GlacierSpikeModel.LAYER_LOCATION,
                com.goetyarcana.client.model.GlacierSpikeModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.IceBarrierPillarModel.LAYER_LOCATION,
                com.goetyarcana.client.model.IceBarrierPillarModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.ShriekAmalgamModel.LAYER_LOCATION,
                com.goetyarcana.client.model.ShriekAmalgamModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.ShriekmawModel.LAYER_LOCATION,
                com.goetyarcana.client.model.ShriekmawModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.ShriekWraithModel.LAYER_LOCATION,
                com.goetyarcana.client.model.ShriekWraithModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.ShriekLanternbearerModel.LAYER_LOCATION,
                com.goetyarcana.client.model.ShriekLanternbearerModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.RiftStalkerModel.LAYER_LOCATION,
                com.goetyarcana.client.model.RiftStalkerModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.VoidArmorModel.LAYER,
                com.goetyarcana.client.VoidArmorModel::createLayer);
        event.registerLayerDefinition(com.goetyarcana.client.SoulArmorModel.LAYER,
                com.goetyarcana.client.SoulArmorModel::createLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SoulPhoenixModel.LAYER_LOCATION,
                com.goetyarcana.client.model.SoulPhoenixModel::createBodyLayer);
        event.registerLayerDefinition(com.goetyarcana.client.model.SoulWingsModel.LAYER_LOCATION,
                com.goetyarcana.client.model.SoulWingsModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void onClientSetup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> com.goetyarcana.client.fx.ShriekNightFX.setNightState(false, 0.0F));
        event.enqueueWork(() -> com.goetyarcana.client.fx.ShriekPhase2BFX.bindEffects(
                () -> com.goetyarcana.registry.ModEffects.SHRIEK_FRENZY.get(),
                () -> com.goetyarcana.registry.ModEffects.SHRIEK_EROSION.get()));
        event.enqueueWork(() -> com.goetyarcana.client.fx.LoveHateEffectFX.bindEffects(
                () -> com.goetyarcana.registry.ModEffects.LOVE_IS_HATE.get(),
                () -> com.goetyarcana.registry.ModEffects.HATE_IS_LOVE.get()));
        event.enqueueWork(() -> {
            com.goetyarcana.client.fx.VoidSoulReworkFX.init();
            com.goetyarcana.event.VoidSoulReworkVisuals.bindSubSkillSender(
                    com.goetyarcana.network.ModNetwork::sendArmorSubSkillCast);
            com.goetyarcana.client.SoulSiphonClient.initPoseCallbacks();
            com.goetyarcana.client.fx.SoulFormVisualHandler.setRemainRatioProvider(entity -> {
                var inst = entity.getEffect(com.goetyarcana.registry.ModEffects.SOUL_FORM.get());
                return inst == null ? -1.0D : inst.getDuration() / 200.0D;
            });

        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            var renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer((net.minecraft.client.renderer.entity.layers.RenderLayer) new com.goetyarcana.client.renderer.SoulShieldLayer<
                        net.minecraft.world.entity.player.Player,
                        net.minecraft.client.model.PlayerModel<net.minecraft.world.entity.player.Player>>(
                        (net.minecraft.client.renderer.entity.RenderLayerParent) renderer,
                        (net.minecraft.world.entity.player.Player player)
                                -> com.goetyarcana.combat.SoulArmor.isFullSet(player)
                                ? com.goetyarcana.client.SoulHeartsCache.get(player.getId()) / 10.0D
                                : 0.0D));
                renderer.addLayer(new com.goetyarcana.client.renderer.SoulWingsLayer(renderer,
                        event.getEntityModels(),
                        entity -> entity instanceof net.minecraft.world.entity.player.Player player
                                && com.goetyarcana.combat.SoulArmor.isFullSet(player)));
            }
        }
    }

    @SubscribeEvent
    public static void registerSoulFormOverlays(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("soul_form_vignette",
                new com.goetyarcana.client.fx.SoulFormVisualHandler.VignetteOverlay());
    }

    @SubscribeEvent
    public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.VOID_FLAME.get(), VoidFlameParticle.Provider::new);
        event.registerSpriteSet(ModParticles.BLOOD_DRIP.get(), BloodDripParticle.Provider::new);
        event.registerSpriteSet(ModParticles.WILD_RUNE.get(), WildRuneParticle.Provider::new);
        event.registerSpriteSet(ModParticles.PHOENIX_FEATHER.get(),
                com.goetyarcana.client.particle.PhoenixFeatherParticle.Provider::new);
        event.registerSpriteSet(ModParticles.PHOENIX_SPARK.get(),
                com.goetyarcana.client.particle.PhoenixSparkParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_PURSUIT_CROSS.get(),
                com.goetyarcana.client.particle.SoulPursuitCrossParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_PURSUIT_SPEAR.get(),
                com.goetyarcana.client.particle.SoulPursuitSpearParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_PURSUIT_LOTUS.get(),
                com.goetyarcana.client.particle.SoulPursuitLotusParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_PURSUIT_SHARD.get(),
                com.goetyarcana.client.particle.SoulPursuitShardParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_SIPHON_LOCK.get(),
                com.goetyarcana.client.particle.SoulSiphonLockParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_SIPHON_STREAM.get(),
                com.goetyarcana.client.particle.SoulSiphonStreamParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_SHIELD_HIT.get(),
                com.goetyarcana.client.particle.SoulShieldHitParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_SHIELD_SHARD.get(),
                com.goetyarcana.client.particle.SoulShieldShardParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_FORM_WISP.get(),
                com.goetyarcana.client.particle.SoulFormWispParticle.Provider::new);
        event.registerSpriteSet(ModParticles.SOUL_WING_MOTE.get(),
                com.goetyarcana.client.particle.SoulWingMoteParticle.Provider::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        ItemProperties.register(ModItems.SOUL_WAYFINDER.get(), new ResourceLocation(GoetyArcanaMod.MOD_ID, "angle"),
                new CompassItemPropertyFunction((level, stack, entity) -> SoulWayfinderItem.getGlobalTarget(level, stack)));
        ItemProperties.register(ModItems.SOUL_WAYFINDER.get(), new ResourceLocation(GoetyArcanaMod.MOD_ID, "arrived"),
                (stack, level, entity, seed) -> {
                    if (level == null || entity == null) return 0.0F;
                    double d = SoulWayfinderItem.distanceToTarget(level, stack, entity);
                    return d >= 0 && d < SoulWayfinderItem.ARRIVAL_RADIUS ? 1.0F : 0.0F;
                });
        // ItemProperties 必须在模型烘焙前注册；放进 enqueueWork 会晚于烘焙，override 永远不生效。
        ItemProperties.register(
                ModItems.VOID_SCYTHE.get(),
                new ResourceLocation(GoetyArcanaMod.MOD_ID, "charge"),
                (stack, level, entity, seed) -> chargeOf(stack, entity));
        ItemProperties.register(
                ModItems.VOID_SCYTHE.get(),
                new ResourceLocation(GoetyArcanaMod.MOD_ID, "frame"),
                (stack, level, entity, seed) -> frameOf());
        ItemProperties.register(
                ModItems.VOID_CROSSBOW.get(),
                new ResourceLocation(GoetyArcanaMod.MOD_ID, "frame"),
                (stack, level, entity, seed) -> frameOf());
        // 灵魂长弓：5 档蓄力（分母与 SoulBowItem.FULL_CHARGE_TICKS 一致）
        ItemProperties.register(
                ModItems.SOUL_BOW.get(),
                new ResourceLocation("pull"),
                (stack, level, entity, seed) -> entity instanceof net.minecraft.world.entity.player.Player player
                        ? com.goetyarcana.item.SoulBowItem.charge(stack, player) : 0.0F);
        ItemProperties.register(
                ModItems.SOUL_BOW.get(),
                new ResourceLocation("pulling"),
                (stack, level, entity, seed) -> entity != null && entity.isUsingItem()
                        && entity.getUseItem() == stack ? 1.0F : 0.0F);
        // 模型 override 里的键名要和这里注册的名字一致，否则匹配不上、永远走默认模型。
        // 弩用原版同名属性 "minecraft:charged"（JSON 里写 "charged"），
        // 同时保留带命名空间的一份，两种写法都能命中。
        ItemPropertyFunction charged = (stack, level, entity, seed) ->
                net.minecraft.world.item.CrossbowItem.isCharged(stack) ? 1.0F : 0.0F;
        ItemProperties.register(ModItems.VOID_CROSSBOW.get(), new ResourceLocation("charged"), charged);
        ItemProperties.register(
                ModItems.VOID_CROSSBOW.get(),
                new ResourceLocation(GoetyArcanaMod.MOD_ID, "charged"),
                charged);

        event.enqueueWork(() -> {
            com.goetyarcana.client.SoulSiphonClient.initPoseCallbacks();

            // Curios：护身符的胸口渲染层（Curios 未安装时跳过）
            if (net.minecraftforge.fml.ModList.get().isLoaded("curios")) {
                top.theillusivec4.curios.api.client.CuriosRendererRegistry.register(
                        ModItems.VOID_AMULET.get(), VoidAmuletCurioRenderer::new);
                top.theillusivec4.curios.api.client.CuriosRendererRegistry.register(
                        ModItems.EVERWINTER_PENDANT.get(),
                        com.goetyarcana.client.renderer.EverwinterPendantCurioRenderer::new);
                OmniforgeLootClient.registerRenderers();
            }
            MinecraftForge.EVENT_BUS.addListener(ClientEvents::onClientTick);
        });
    }

    // Compare by identity: duration changes in place and a refreshed instance must get its own grace period.
    private static final java.util.Map<MobEffectInstance, Integer> EXPIRED_DEBUFFS = new java.util.IdentityHashMap<>();

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        animationTick++;
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.isPaused()) {
            EXPIRED_DEBUFFS.clear();
            return;
        }
        // A denied effect may have no server-side instance to send a removal packet for.
        var it = EXPIRED_DEBUFFS.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var effect = entry.getKey();
            if (effect.getDuration() != 0 || player.getEffect(effect.getEffect()) != effect) {
                it.remove();
            } else if (animationTick - entry.getValue() >= 10) {
                it.remove();
                player.removeEffectNoUpdate(effect.getEffect());
            }
        }
        for (var effect : player.getActiveEffects()) {
            if (effect.getDuration() == 0 && effect.getEffect().getCategory() == MobEffectCategory.HARMFUL
                    && !EXPIRED_DEBUFFS.containsKey(effect)) {
                EXPIRED_DEBUFFS.put(effect, animationTick);
            }
        }
    }

    /** 8 帧、每 3 tick 换一帧（1.2 秒一轮）。 */
    private static float frameOf() {
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        long tick = level != null ? level.getGameTime() : animationTick;
        return (tick / 4 % 8) / 8.0F;
    }

    /**
     * 物品模型 predicate 使用：
     * 未蓄力 = 0；蓄力中 = 0.02~0.98；满蓄 = 1.0。
     *
     * <p>模型 JSON 用 0.01 / 0.34 / 0.67 / 0.99 四个阈值切换四档贴图，
     * 让刀片逐步变亮，最后在满蓄时切到发光版本。</p>
     */
    private static float chargeOf(ItemStack stack, LivingEntity entity) {
        if (entity == null) {
            entity = net.minecraft.client.Minecraft.getInstance().player;
        }
        if (entity == null || !entity.isUsingItem()) {
            return 0.0F;
        }
        ItemStack using = entity.getUseItem();
        if (!ItemStack.isSameItemSameTags(stack, using)) {
            return 0.0F;
        }

        int used = entity.getTicksUsingItem();
        if (used < VoidScytheBalance.MIN_CHARGE_TICKS) {
            return 0.0F;
        }

        float ratio = (used - VoidScytheBalance.MIN_CHARGE_TICKS)
                / (float) (VoidScytheBalance.FULL_CHARGE_TICKS - VoidScytheBalance.MIN_CHARGE_TICKS);
        return Mth.clamp(0.02F + 0.98F * ratio, 0.02F, 1.0F);
    }
}





















