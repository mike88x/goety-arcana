package com.goetyarcana.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * 灵魂追击核心粒子（A：魂刃十字裂空）。
 * 6~7 tick 凌厉爆亮收束，全亮自发光，高辨识度且绝不糊屏。
 * 对应粒子定义：assets/goetyarcana/particles/soul_pursuit_cross.json
 */
public class SoulPursuitCrossParticle extends TextureSheetParticle {

    private final SpriteSet sprites;
    private final float maxSize;

    protected SoulPursuitCrossParticle(ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd * 0.15;
        this.yd = yd * 0.15;
        this.zd = zd * 0.15;
        this.lifetime = 6 + this.random.nextInt(2);
        this.maxSize = 0.68F + this.random.nextFloat() * 0.18F;
        this.quadSize = this.maxSize * 0.55F;
        this.roll = (this.random.nextFloat() - 0.5F) * 0.65F;
        this.oRoll = this.roll;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            this.oRoll = this.roll;
            this.roll += 0.04F;
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / (float) this.lifetime;
            // 前 35% 迅速劈开至峰值，随后略微收缩淡出
            this.quadSize = t < 0.35F
                    ? Mth.lerp(t / 0.35F, this.maxSize * 0.55F, this.maxSize)
                    : Mth.lerp((t - 0.35F) / 0.65F, this.maxSize, this.maxSize * 0.82F);
            this.alpha = t > 0.55F ? Mth.clamp(1.0F - (t - 0.55F) / 0.45F, 0.0F, 1.0F) : 1.0F;
        }
    }

    @Override
    public int getLightColor(float partialTick) {
        return LightTexture.FULL_BRIGHT;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new SoulPursuitCrossParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
