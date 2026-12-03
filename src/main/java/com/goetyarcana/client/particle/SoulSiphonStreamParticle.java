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
 * 群魂汲取 — 苍蓝摄魂丝流粒子（从仰头怪物胸口沿弧线汇入玩家掌心）。
 * 对应粒子定义：assets/goetyarcana/particles/soul_siphon_stream.json
 */
public class SoulSiphonStreamParticle extends TextureSheetParticle {

    private final SpriteSet sprites;

    protected SoulSiphonStreamParticle(ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 10 + this.random.nextInt(4);
        this.quadSize = 0.14F + this.random.nextFloat() * 0.07F;
        this.friction = 0.96F;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / (float) this.lifetime;
            this.alpha = t > 0.65F ? Mth.clamp(1.0F - (t - 0.65F) / 0.35F, 0.0F, 1.0F) : 0.94F;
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
            return new SoulSiphonStreamParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
