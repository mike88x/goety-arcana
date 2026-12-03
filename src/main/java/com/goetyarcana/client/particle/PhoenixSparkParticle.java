package com.goetyarcana.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * 灵魂涅槃十字星芒粒子（Phoenix Spark Particle）：
 * 全亮自发光，按寿命自动播完 4 帧耀芒闪烁（phoenix_spark_0..3）并柔和消散。
 * 对应粒子定义：assets/goetyarcana/particles/phoenix_spark.json
 */
public class PhoenixSparkParticle extends TextureSheetParticle {

    private final SpriteSet sprites;

    protected PhoenixSparkParticle(ClientLevel level, double x, double y, double z,
                                   double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 12 + this.random.nextInt(8);
        this.quadSize = 0.22F + this.random.nextFloat() * 0.14F;
        this.friction = 0.90F;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / (float) this.lifetime;
            this.alpha = t > 0.6F ? (1.0F - (t - 0.6F) / 0.4F) : 1.0F;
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
            return new PhoenixSparkParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
