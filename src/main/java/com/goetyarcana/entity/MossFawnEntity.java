package com.goetyarcana.entity;

import com.goetyarcana.registry.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.EnumSet;

public final class MossFawnEntity extends DreamLandMob {
    public MossFawnEntity(EntityType<? extends MossFawnEntity> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder createAttributes() { return attributes(12, 0.24); }
    @Override protected SoundEvent getAmbientSound() { return ModSounds.MOSS_FAWN_AMBIENT.get(); }

    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new StartleGoal());
    }

    private final class StartleGoal extends Goal {
        private LivingEntity threat;
        private Vec3 escape;
        private int until, next, lastHit;

        StartleGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() {
            if (tickCount < next || !onGround()) return false;
            threat = getLastHurtByMobTimestamp() != lastHit ? getLastHurtByMob()
                    : level().getNearestPlayer(MossFawnEntity.this, 4);
            if (threat == null || !threat.isAlive() || threat instanceof Player p
                    && (p.isCreative() || p.isSpectator() || p.isShiftKeyDown())) return false;
            for (int i = 0; i < 5; i++) {
                escape = DefaultRandomPos.getPosAway(MossFawnEntity.this, 8, 3, threat.position());
                if (escape == null) continue;
                double d = escape.subtract(position()).horizontalDistance();
                if (d >= 6 && d <= 8 && navigation.createPath(escape.x, escape.y, escape.z, 0) != null) return true;
            }
            next = tickCount + 10;
            return false;
        }

        @Override public void start() {
            lastHit = getLastHurtByMobTimestamp();
            until = tickCount + 54;
            next = until + 40;
            navigation.moveTo(escape.x, escape.y, escape.z, 1.6);
            jumpFromGround();
        }

        @Override public boolean canContinueToUse() { return tickCount < until && threat.isAlive(); }
        @Override public void tick() {
            if (navigation.isDone() || tickCount >= until - 24) {
                navigation.stop();
                lookControl.setLookAt(threat, 45, 30);
            }
        }
    }
}
