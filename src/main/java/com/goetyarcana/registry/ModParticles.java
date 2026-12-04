package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本模组的自定义粒子。
 *
 * <p>目前只有一种：{@code void_flame} —— 虚空火。它是自制贴图 + 自制
 * {@code VoidFlameParticle}，用于代替原版灵魂火来做虚空镰刀的环绕光效、
 * 蓄力收束与剑气拖尾。</p>
 */
public final class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, GoetyArcanaMod.MOD_ID);

    public static final RegistryObject<SimpleParticleType> VOID_FLAME =
            PARTICLE_TYPES.register("void_flame", () -> new SimpleParticleType(false));

    /** 流血：会往下滴的血滴。 */
    public static final RegistryObject<SimpleParticleType> BLOOD_DRIP =
            PARTICLE_TYPES.register("blood_drip", () -> new SimpleParticleType(false));

    /** 荒野符文：仿附魔符文笔画的荒野字形，用作荆棘藤缚的范围指示。 */
    public static final RegistryObject<SimpleParticleType> WILD_RUNE =
            PARTICLE_TYPES.register("wild_rune", () -> new SimpleParticleType(false));

    /** 凤凰恩赐复活：飘升的灵魂凤羽。 */
    public static final RegistryObject<SimpleParticleType> PHOENIX_FEATHER =
            PARTICLE_TYPES.register("phoenix_feather", () -> new SimpleParticleType(false));

    /** 凤凰恩赐复活：十字星芒。 */
    public static final RegistryObject<SimpleParticleType> PHOENIX_SPARK =
            PARTICLE_TYPES.register("phoenix_spark", () -> new SimpleParticleType(false));

    /** 灵魂光翼滑翔时的翼尘。 */
    public static final RegistryObject<SimpleParticleType> SOUL_WING_MOTE =
            PARTICLE_TYPES.register("soul_wing_mote", () -> new SimpleParticleType(false));

    /** 翼尖气流光丝。 */
    public static final RegistryObject<SimpleParticleType> SOUL_WING_RIBBON =
            PARTICLE_TYPES.register("soul_wing_ribbon", () -> new SimpleParticleType(false));

    /** 灵魂追击：魂刃十字。 */
    public static final RegistryObject<SimpleParticleType> SOUL_PURSUIT_CROSS =
            PARTICLE_TYPES.register("soul_pursuit_cross", () -> new SimpleParticleType(false));
    /** 灵魂追击：魂矛穿心。 */
    public static final RegistryObject<SimpleParticleType> SOUL_PURSUIT_SPEAR =
            PARTICLE_TYPES.register("soul_pursuit_spear", () -> new SimpleParticleType(false));
    /** 灵魂追击：魂莲绽放。 */
    public static final RegistryObject<SimpleParticleType> SOUL_PURSUIT_LOTUS =
            PARTICLE_TYPES.register("soul_pursuit_lotus", () -> new SimpleParticleType(false));
    /** 灵魂追击：碎刺。 */
    public static final RegistryObject<SimpleParticleType> SOUL_PURSUIT_SHARD =
            PARTICLE_TYPES.register("soul_pursuit_shard", () -> new SimpleParticleType(false));

    /** 群魂汲取：锁魂印记。 */
    public static final RegistryObject<SimpleParticleType> SOUL_SIPHON_LOCK =
            PARTICLE_TYPES.register("soul_siphon_lock", () -> new SimpleParticleType(false));
    /** 群魂汲取：摄魂丝流。 */
    public static final RegistryObject<SimpleParticleType> SOUL_SIPHON_STREAM =
            PARTICLE_TYPES.register("soul_siphon_stream", () -> new SimpleParticleType(false));

    /** 灵魂护盾：受击波纹。 */
    public static final RegistryObject<SimpleParticleType> SOUL_SHIELD_HIT =
            PARTICLE_TYPES.register("soul_shield_hit", () -> new SimpleParticleType(false));
    /** 灵魂护盾：破盾碎晶。 */
    public static final RegistryObject<SimpleParticleType> SOUL_SHIELD_SHARD =
            PARTICLE_TYPES.register("soul_shield_shard", () -> new SimpleParticleType(false));
    /** 灵魂形态：蒸腾灵火。 */
    public static final RegistryObject<SimpleParticleType> SOUL_FORM_WISP =
            PARTICLE_TYPES.register("soul_form_wisp", () -> new SimpleParticleType(false));

    private ModParticles() {
    }

    public static void register(IEventBus modBus) {
        PARTICLE_TYPES.register(modBus);
    }
}
