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
 * 灵魂翼尘粒子（Soul Wing Mote）：
 * 滑翔时从双翼后缘与翼尖散落的轻盈星尘，全亮自发光，4 帧柔和闪烁消散。
 * 对应粒子定义：assets/goetyarcana/particles/soul_wing_mote.json
 */
public class SoulWingMoteParticle extends TextureSheetParticle {

    private final SpriteSet sprites;

    protected SoulWingMoteParticle(ClientLevel level, double x, double y, double z,
                                   double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 16 + this.random.nextInt(12);
        this.quadSize = 0.12F + this.random.nextFloat() * 0.08F;
        this.friction = 0.92F;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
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
            return new SoulWingMoteParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
