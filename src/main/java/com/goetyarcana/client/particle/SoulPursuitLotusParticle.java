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
 * 灵魂追击余波粒子（C：苍蓝魂莲绽放）。
 * 低透明度 4 瓣灵魂冰焰莲环轻盈扩开羽化，增添法术余韵而不遮挡目标。
 * 对应粒子定义：assets/goetyarcana/particles/soul_pursuit_lotus.json
 */
public class SoulPursuitLotusParticle extends TextureSheetParticle {

    private final SpriteSet sprites;
    private final float baseSize;

    protected SoulPursuitLotusParticle(ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = 0.0;
        this.yd = 0.015;
        this.zd = 0.0;
        this.lifetime = 8 + this.random.nextInt(2);
        this.baseSize = 0.56F + this.random.nextFloat() * 0.14F;
        this.quadSize = this.baseSize * 0.65F;
        this.alpha = 0.78F;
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
            this.roll += 0.06F;
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / (float) this.lifetime;
            this.quadSize = Mth.lerp(t, this.baseSize * 0.65F, this.baseSize * 1.45F);
            this.alpha = 0.78F * Mth.clamp(1.0F - t * t, 0.0F, 1.0F);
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
            return new SoulPursuitLotusParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
