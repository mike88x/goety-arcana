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
 * 灵魂追击飞散灵质碎刺（快爆急停、闪烁淡出）。
 * 对应粒子定义：assets/goetyarcana/particles/soul_pursuit_shard.json
 */
public class SoulPursuitShardParticle extends TextureSheetParticle {

    private final SpriteSet sprites;

    protected SoulPursuitShardParticle(ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 7 + this.random.nextInt(5);
        this.quadSize = 0.14F + this.random.nextFloat() * 0.09F;
        this.friction = 0.80F;
        this.roll = this.random.nextFloat() * Mth.TWO_PI;
        this.oRoll = this.roll;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            this.oRoll = this.roll;
            this.roll += 0.18F;
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / (float) this.lifetime;
            this.alpha = t > 0.45F ? Mth.clamp(1.0F - (t - 0.45F) / 0.55F, 0.0F, 1.0F) : 0.95F;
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
            return new SoulPursuitShardParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
