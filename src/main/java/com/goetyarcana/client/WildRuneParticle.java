package com.goetyarcana.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 荒野符文粒子（适配 32x32 古森荧光卢恩贴图）：
 * <ul>
 *   <li>适当放大粒子尺寸至 {@code 0.15~0.21F}，让古木刻纹、种瞳秘印与盘根古符在草地上依然清晰；</li>
 *   <li>使用 {@link SpriteSet#get(RandomSource)} 均匀随机挑选三枚古森符文；</li>
 *   <li>收敛随机倒置角度为柔和微倾摇曳，使三种荒野字形直立可读。</li>
 * </ul>
 */
public class WildRuneParticle extends TextureSheetParticle {

    private final float baseTilt;

    protected WildRuneParticle(ClientLevel level, double x, double y, double z,
                               double vx, double vy, double vz,
                               SpriteSet sprites, RandomSource random) {
        super(level, x, y, z);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.quadSize = 0.15F + random.nextFloat() * 0.06F;
        this.lifetime = 18 + random.nextInt(10);
        this.gravity = -0.0028F;
        this.friction = 0.96F;
        this.hasPhysics = false;
        this.alpha = 0.0F;
        // 保持正立微倾，不再随机整圈倒立
        this.baseTilt = (random.nextFloat() - 0.5F) * 0.52F;
        this.roll = this.baseTilt;
        this.oRoll = this.roll;
        this.setSprite(sprites.get(random));
    }

    @Override
    public void tick() {
        this.oRoll = this.roll;
        super.tick();
        if (this.removed) {
            return;
        }
        float t = Mth.clamp(this.age / (float) this.lifetime, 0.0F, 1.0F);
        this.alpha = 0.95F * Mth.clamp(t / 0.14F, 0.0F, 1.0F) * Mth.clamp((1.0F - t) / 0.45F, 0.0F, 1.0F);
        this.quadSize *= 0.992F;
        this.roll = this.baseTilt + Mth.sin((this.age + this.baseTilt * 10.0F) * 0.25F) * 0.08F;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    /** 供 {@code RegisterParticleProvidersEvent#registerSpriteSet} 使用。 */
    public static class Provider implements ParticleProvider<SimpleParticleType> {

        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new WildRuneParticle(level, x, y, z, vx, vy, vz, this.sprites, level.random);
        }
    }
}
