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
 * 灵魂追击先导粒子（B：魂矛穿心）。
 * 沿攻击方向高速贯穿目标，仅存 4~5 tick，提供利落的“追击穿刺”方向感。
 * 对应粒子定义：assets/goetyarcana/particles/soul_pursuit_spear.json
 */
public class SoulPursuitSpearParticle extends TextureSheetParticle {

    private final SpriteSet sprites;

    protected SoulPursuitSpearParticle(ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 4 + this.random.nextInt(2);
        this.quadSize = 0.62F + this.random.nextFloat() * 0.14F;
        this.friction = 0.88F;
        this.roll = (this.random.nextFloat() - 0.5F) * 0.35F;
        this.oRoll = this.roll;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / (float) this.lifetime;
            this.alpha = t > 0.45F ? Mth.clamp(1.0F - (t - 0.45F) / 0.55F, 0.0F, 1.0F) : 0.96F;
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
            return new SoulPursuitSpearParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
