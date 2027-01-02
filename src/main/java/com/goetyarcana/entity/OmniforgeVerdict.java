package com.goetyarcana.entity;

import com.goetyarcana.arena.DreamArenaManager;
import com.goetyarcana.arena.DreamArenaSession;
import com.goetyarcana.network.VerdictPacket;
import com.goetyarcana.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

import static com.goetyarcana.arena.OmniforgeConfig.*;

@Mod.EventBusSubscriber(modid = "goetyarcana")
public final class OmniforgeVerdict {
    public static final String FATAL = "goetyarcana.omniforge_verdict_fatal";
    private static final String LOCK = "goetyarcana.verdict_boss";
    private static final String DUE = "goetyarcana.verdict_due";
    // The seal also revives zero-health players on subsequent ticks. Keep only the dead
    // player object excluded, never a persistent flag that could affect a respawned player.
    private static final Set<ServerPlayer> EXECUTED = Collections.newSetFromMap(new WeakHashMap<>());

    public static boolean executed(ServerPlayer p) {
        if (p.isAlive()) return false;
        return EXECUTED.contains(p);
    }

    private final OmniforgeRevenantEntity boss;
    private final Map<ServerPlayer, Trial> trials = new IdentityHashMap<>();

    OmniforgeVerdict(OmniforgeRevenantEntity boss) { this.boss = boss; }

    private static final class Trial {
        long nextDamage, nextRoll;
        int stacks;
        boolean dodge, rolledHeavy;
    }

    private boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && p.level() == boss.level()
                && !p.getPersistentData().hasUUID(LOCK);
    }

    void tick(List<ServerPlayer> players, Vec3 center) {
        double range = boss.radius() + 10;
        trials.entrySet().removeIf(entry -> {
            var p = entry.getKey();
            if (eligible(p) && players.contains(p) && p.getY() >= 46
                    && p.position().subtract(center).horizontalDistance() <= range) return false;
            if (entry.getValue().stacks > 0 && !p.isRemoved() && !p.getPersistentData().hasUUID(LOCK))
                VerdictPacket.send(p, 0, 0);
            return true;
        });
    }

    void beginHeavy(List<ServerPlayer> players) {
        for (var p : players) if (eligible(p)) {
            var t = trials.computeIfAbsent(p, k -> new Trial());
            t.dodge = !DreamArenaManager.protectedNow(p);
            t.rolledHeavy = false;
        }
    }

    void contact(ServerPlayer p) {
        Trial t = trials.get(p);
        if (t != null) t.dodge = false;
    }

    void finishHeavy() {
        trials.forEach((p,t) -> {
            if (t.dodge) cleanse(p, VERDICT_DODGE.get());
            t.dodge = false;
        });
    }

    void cleanse(ServerPlayer p, int count) {
        Trial t = trials.get(p);
        if (t == null || !eligible(p) || t.stacks == 0 || count == 0) return;
        t.stacks = Math.max(0, t.stacks - count);
        VerdictPacket.send(p, t.stacks, 0);
    }

    // Called only for a resolved boss footprint. The two clocks are deliberately independent.
    void hit(ServerPlayer p, DamageSource source, boolean heavy, boolean blocked) {
        if (!eligible(p)) return;
        Trial t = trials.computeIfAbsent(p, k -> new Trial());
        long now = p.level().getGameTime();
        t.dodge = false;
        if (!blocked && (heavy ? !t.rolledHeavy : now >= t.nextRoll)) {
            if (heavy) t.rolledHeavy = true;
            double chance = heavy ? VERDICT_HEAVY_CHANCE.get() : VERDICT_CHANCE.get();
            if (boss.getRandom().nextDouble() < chance) {
                if (!heavy) t.nextRoll = now + VERDICT_INTERVAL.get();
                if (++t.stacks >= VERDICT_LIMIT.get()) {
                    p.getPersistentData().putUUID(LOCK, boss.getUUID());
                    p.getPersistentData().putLong(DUE, now + VERDICT_DELAY.get());
                    DreamArenaSession.get(p.serverLevel()).lockVerdict(p.getUUID(), boss.getUUID());
                    VerdictPacket.send(p, 11, 0);
                } else VerdictPacket.send(p, t.stacks, 0);
            }
        }
        if (now < t.nextDamage || VERDICT_FORCED_RATIO.get() <= 0) return;
        t.nextDamage = now + VERDICT_FORCED_INTERVAL.get();
        float amount = p.getMaxHealth() * VERDICT_FORCED_RATIO.get().floatValue();
        // Reserve the last sliver for the execution animation.
        float left = Math.max(locked(p) ? .01F : 0F, p.getHealth() - amount);
        p.getCombatTracker().recordDamage(source, p.getHealth() - left);
        p.setHealth(left);
        if (left <= 0) p.die(source);
    }

    public static boolean locked(ServerPlayer p) { return p.getPersistentData().hasUUID(LOCK); }

    private static void unlock(ServerPlayer p) {
        p.getPersistentData().remove(LOCK);
        p.getPersistentData().remove(DUE);
        VerdictPacket.send(p, 0, 0);
    }

    // Keep the deadline on the player: neither a stage change nor leaving the arena buys a reprieve.
    @SubscribeEvent
    public static void execute(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !locked(p)) return;
        var tag = p.getPersistentData();
        var level = DreamArenaManager.arena(p);
        if (level == null) return;
        UUID owner = tag.getUUID(LOCK);
        var session = DreamArenaSession.get(level);
        if (!session.hasVerdict(p.getUUID(), owner)) { unlock(p); return; }
        if (level.getGameTime() < tag.getLong(DUE)) return;
        var boss = level.getEntity(owner);
        tag.putBoolean(FATAL, true);
        try {
            p.setAbsorptionAmount(0);
            p.setHealth(0);
            p.die(ModDamageTypes.source(p.serverLevel(), ModDamageTypes.SOVEREIGN_TRUE, boss, boss));
            p.setHealth(0);
            EXECUTED.add(p);
        } finally {
            tag.remove(FATAL);
            session.finishVerdict(p.getUUID(), owner);
            unlock(p);
        }
    }

    void clear(boolean cancelExecution) {
        for (var p : trials.keySet()) if (!p.isRemoved() && !locked(p)) VerdictPacket.send(p, 0, 0);
        trials.clear();
        if (!cancelExecution) return;
        var session = DreamArenaSession.get((net.minecraft.server.level.ServerLevel) boss.level());
        for (var id : session.cancelVerdicts(boss.getUUID())) {
            var p = boss.getServer().getPlayerList().getPlayer(id);
            if (p != null && locked(p) && boss.getUUID().equals(p.getPersistentData().getUUID(LOCK))) unlock(p);
        }
    }
}
