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
 * 灵魂濒死形态 — 向上蒸腾飘散的苍蓝残魂灵火粒子。
 * 对应粒子定义：assets/goetyarcana/particles/soul_form_wisp.json
 */
public class SoulFormWispParticle extends TextureSheetParticle {

    private final SpriteSet sprites;

    protected SoulFormWispParticle(ClientLevel level, double x, double y, double z,
                                   double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 16 + this.random.nextInt(10);
        this.quadSize = 0.13F + this.random.nextFloat() * 0.08F;
        this.friction = 0.94F;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            this.yd += 0.004; // 轻盈向上蒸腾
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / (float) this.lifetime;
            this.alpha = t > 0.55F ? Mth.clamp(1.0F - (t - 0.55F) / 0.45F, 0.0F, 1.0F) : 0.92F;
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
            return new SoulFormWispParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
