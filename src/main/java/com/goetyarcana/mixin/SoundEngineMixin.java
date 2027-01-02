package com.goetyarcana.mixin;

import com.goetyarcana.client.renderer.OmniforgeLootVisualsFX;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    // Forge 1.20.1 production uses SRG names. Keep named targets for development.
    @Shadow(aliases = "f_120226_", remap = false) @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Shadow(aliases = "m_120324_", remap = false)
    private float calculatePitch(SoundInstance sound) { throw new AssertionError(); }

    @Shadow(aliases = "m_120327_", remap = false)
    private float calculateVolume(SoundInstance sound) { throw new AssertionError(); }

    @Unique private boolean goetyarcana$active;
    @Unique private float goetyarcana$slow;

    @Unique
    private static boolean goetyarcana$isMusic(SoundSource source) {
        return source == SoundSource.MUSIC || source == SoundSource.RECORDS;
    }

    @Inject(method = {"tickNonPaused()V", "m_120326_()V"}, at = @At("TAIL"), remap = false)
    private void goetyarcana$updateChannels(CallbackInfo ci) {
        if (!goetyarcana$active) {
            OmniforgeLootVisualsFX.markSoundEngineMixinActive();
            goetyarcana$active = true;
        }
        float previous = goetyarcana$slow;
        float strength = OmniforgeLootVisualsFX.getChronoAudioSlowStrength();
        float slow = strength > 0.001F ? strength : 0.0F;
        goetyarcana$slow = slow;
        if (slow == 0.0F && previous == 0.0F) return;

        // One final pass at zero restores looping channels, including current slider levels.
        for (var entry : instanceToChannel.entrySet()) {
            SoundInstance sound = entry.getKey();
            if (OmniforgeLootVisualsFX.isChronoSlowExempt(sound)) continue;
            SoundSource source = sound.getSource();
            float target = goetyarcana$isMusic(source) ? 0.85F
                    : (source == SoundSource.AMBIENT || source == SoundSource.WEATHER ? 0.48F : 0.78F);
            // calculatePitch already includes the RETURN hook. Never scale the channel's last pitch.
            float pitch = calculatePitch(sound);
            float volume = calculateVolume(sound) * Mth.lerp(slow, 1.0F, target);
            entry.getValue().execute(channel -> {
                channel.setPitch(pitch);
                channel.setVolume(volume);
            });
        }
    }

    @Inject(method = {"calculatePitch(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",
            "m_120324_(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"},
            at = @At("RETURN"), cancellable = true, remap = false)
    private void goetyarcana$slowPitch(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        if (goetyarcana$slow == 0.0F || OmniforgeLootVisualsFX.isChronoSlowExempt(sound)) return;
        SoundSource source = sound.getSource();
        float target = goetyarcana$isMusic(source) ? 0.58F : 0.40F;
        float pitch = cir.getReturnValueF() * Mth.lerp(goetyarcana$slow, 1.0F, target);
        cir.setReturnValue(Mth.clamp(pitch, 0.36F, 2.0F));
    }
}
