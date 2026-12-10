package com.goetyarcana.client.sound;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * 尖啸之夜客户端专属 64 秒无缝循环深渊夜风环境声景实例（零 Mixin）。
 *
 * <p>挂载在 {@code SoundSource.AMBIENT} 通道下，受原版“环境/氛围”音量滑条直接控制，
 * 支持入夜平滑淡入、天亮/切维度平滑淡出并在音量归零时自动停止释放。</p>
 */
public final class ShriekNightMusicInstance extends AbstractTickableSoundInstance {

    private float targetVolume = 0.60F;
    private boolean fadingOut = false;

    public ShriekNightMusicInstance(SoundEvent soundEvent) {
        super(soundEvent, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
        this.looping = true;
        this.delay = 0;
        this.volume = 0.02F;
        this.pitch = 1.0F;
        this.relative = true;
        this.attenuation = Attenuation.NONE;
        this.x = 0.0D;
        this.y = 0.0D;
        this.z = 0.0D;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    /** 更新目标音量并取消淡出状态（例如强度变化或重新入夜）。 */
    public void setTargetVolume(float target) {
        this.targetVolume = Mth.clamp(target, 0.0F, 1.0F);
        if (this.targetVolume > 0.01F) {
            this.fadingOut = false;
        }
    }

    /** 触发平滑淡出，音量归零后将在下一个 tick 自动结束。 */
    public void beginFadeOut() {
        this.fadingOut = true;
        this.targetVolume = 0.0F;
    }

    public boolean isFadingOut() {
        return fadingOut;
    }

    /** 立即强制停止播放并释放。 */
    public void stopImmediately() {
        this.volume = 0.0F;
        this.stop();
    }

    @Override
    public void tick() {
        float step = fadingOut ? 0.020F : 0.014F;
        if (this.volume < this.targetVolume) {
            this.volume = Math.min(this.targetVolume, this.volume + step);
        } else if (this.volume > this.targetVolume) {
            this.volume = Math.max(this.targetVolume, this.volume - step);
        }

        if (fadingOut && this.volume <= 0.005F) {
            this.stop();
        }
    }
}
