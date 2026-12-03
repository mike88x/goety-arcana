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
 * 灵魂凤羽粒子（Phoenix Feather Particle）：
 * 全亮自发光，受微风摇曳旋转，先轻盈上升后缓慢飘落，末尾柔和淡出。
 * 对应粒子定义：assets/goetyarcana/particles/phoenix_feather.json
 */
public class PhoenixFeatherParticle extends TextureSheetParticle {

    private final float spinSpeed;
    private final float swayPhase;

    protected PhoenixFeatherParticle(ClientLevel level, double x, double y, double z,
                                     double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 26 + this.random.nextInt(16);
        this.quadSize = 0.16F + this.random.nextFloat() * 0.10F;
        this.gravity = 0.015F; // 极轻羽毛重力
        this.friction = 0.94F;
        this.hasPhysics = false;

        this.roll = this.random.nextFloat() * Mth.TWO_PI;
        this.oRoll = this.roll;
        this.spinSpeed = (this.random.nextBoolean() ? 1.0F : -1.0F) * (0.06F + this.random.nextFloat() * 0.06F);
        this.swayPhase = this.random.nextFloat() * Mth.TWO_PI;
        this.pickSprite(sprites);
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        this.oRoll = this.roll;

        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }

        // 羽毛轻盈左右摇曳 + 缓慢自转
        float sway = Mth.sin(this.age * 0.28F + this.swayPhase) * 0.008F;
        this.xd += sway;
        this.zd += Mth.cos(this.age * 0.25F + this.swayPhase) * 0.008F;
        this.yd -= this.gravity;
        this.move(this.xd, this.yd, this.zd);
        this.xd *= this.friction;
        this.yd *= 0.96F;
        this.zd *= this.friction;
        this.roll += this.spinSpeed;

        // 后 35% 寿命柔和淡出
        float t = (float) this.age / (float) this.lifetime;
        this.alpha = t > 0.65F ? Mth.clamp(1.0F - (t - 0.65F) / 0.35F, 0.0F, 1.0F) : 1.0F;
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
            return new PhoenixFeatherParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
