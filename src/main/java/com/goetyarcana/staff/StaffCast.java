package com.goetyarcana.staff;

import com.Polarice3.Goety.api.magic.ISpell;
import com.Polarice3.Goety.common.events.spell.GoetyEventFactory;
import com.goetyarcana.spell.OmniforgeEdictSpell;
import com.goetyarcana.combat.OmniforgeGear;
import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.network.StaffPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

import static com.goetyarcana.staff.StaffSlots.*;

@Mod.EventBusSubscriber(modid = "goetyarcana")
public final class StaffCast {
    private static final Map<ServerPlayer, StaffCast> ACTIVE = new IdentityHashMap<>();
    private static final ThreadLocal<StaffCast> SPAWNING = new ThreadLocal<>();
    private final ServerPlayer player;
    private final ServerLevel level;
    private final ItemStack wand;
    private final OmniforgeStaff staff;
    private final InteractionHand hand;
    private final boolean advent;
    private final int original;
    private final LivingEntity target;
    private final List<Integer> order = new ArrayList<>();
    private int mask, cursor, wait, projectiles, summons, category;
    private boolean channel, cancelled, casting;

    private StaffCast(ServerPlayer p, InteractionHand hand, boolean advent) {
        this.player = p;
        this.hand = hand;
        this.level = p.serverLevel();
        this.wand = p.getItemInHand(hand);
        this.staff = (OmniforgeStaff)wand.getItem();
        this.original = primary(wand);
        this.advent = advent;
        Vec3 eye = p.getEyePosition();
        Vec3 hit = p.pick(48, 1F, false).getLocation();
        var aimed = ProjectileUtil.getEntityHitResult(level, p, eye, hit, p.getBoundingBox()
                .expandTowards(hit.subtract(eye)).inflate(1), e -> e instanceof LivingEntity
                && e.isAlive() && e.isPickable() && !e.isSpectator());
        target = aimed == null ? null : (LivingEntity) aimed.getEntity();
        var slots = read(wand);
        int[] links = links(wand);
        if (links.length == 0) links = new int[]{ original };
        for (int cat = INSTANT; cat <= MOVE; cat++) {
            for (int i : links) {
                if (i < 0 || i >= COUNT || order.contains(i) || category(slots[i]) != cat) continue;
                order.add(i);
                mask |= 1 << spell(slots[i]).getSpellType().ordinal();
                if (cat == CHANNEL) break;
            }
        }
    }

    static boolean busy(ServerPlayer p) { return ACTIVE.containsKey(p); }

    static void start(ServerPlayer p, InteractionHand hand, boolean advent) {
        if (busy(p) || p.isUsingItem() || p.isSpectator() || !p.isAlive() || p.containerMenu != p.inventoryMenu) return;
        var cast = new StaffCast(p, hand, advent);
        if (cast.order.isEmpty()) return;
        ACTIVE.put(p, cast);
        if (advent) {
            cast.wait = 30;
            var slots = read(cast.wand);
            if (cast.order.stream().anyMatch(i -> category(slots[i]) == CHANNEL))
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.goetyarcana.staff.hold"), true);
            cast.level.playSound(null, p.blockPosition(), com.goetyarcana.registry.ModSounds.OMNIFORGE_BANISH_CHAIN.get(),
                    net.minecraft.sounds.SoundSource.PLAYERS, .7F, .85F);
            StaffPacket.advent(p, StaffPacket.START, cast.staff.tier == 2 ? 1 : 0, cast.mask, 76);
        }
    }

    static void completed(ServerPlayer p, ItemStack stack) {
        var cast = ACTIVE.get(p);
        if (cast != null && cast.channel && cast.wand == stack) {
            cast.channel = false;
            cast.restore();
            cast.wait = 4;
        }
    }

    static void interrupted(ServerPlayer p, ItemStack stack) {
        var cast = ACTIVE.get(p);
        if (cast != null && cast.channel && cast.wand == stack) cast.cancelled = true;
    }

    static void cancel(ServerPlayer p) {
        var cast = ACTIVE.get(p);
        if (cast == null) return;
        cast.cancelled = true;
        if (cast.channel && p.getUseItem() == cast.wand) p.releaseUsingItem();
        if (!cast.casting) cast.close();
    }

    private void restore() {
        if (!wand.isEmpty() && primary(wand) != original) save(wand, read(wand), original);
    }

    private void close() {
        if (!ACTIVE.remove(player, this)) return;
        restore();
        if (advent && cancelled) StaffPacket.advent(player, StaffPacket.END, 0, mask, 0);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) cancel(p);
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent e) { ACTIVE.clear(); }

    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        var cast = ACTIVE.get(p);
        if (cast == null) return;
        try {
            cast.step();
        } catch (RuntimeException failure) {
            cast.close();
            com.goetyarcana.GoetyArcanaMod.LOGGER.error("Stopped failed staff chain at slot {}", cast.cursor, failure);
        }
    }

    private void step() {
        if (cancelled || com.goetyarcana.event.UsurperField.silenced(player) || !player.isAlive() || player.isSpectator() || player.serverLevel() != level
                || player.getItemInHand(hand) != wand || wand.isEmpty() || player.containerMenu != player.inventoryMenu) {
            cancel(player);
            return;
        }
        if (channel) {
            // Only the native finishUsingItem callback may release a queued teleport.
            if (player.getUseItem() != wand) cancel(player);
            return;
        }
        if (player.isUsingItem()) { cancel(player); return; }
        if (wait > 0 && --wait > 0) return;
        int fired = 0;
        int first = cursor;
        while (cursor < order.size() && !cancelled && player.isAlive() && player.serverLevel() == level
                && player.getItemInHand(hand) == wand) {
            int index = order.get(cursor);
            ItemStack[] slots = read(wand);
            category = category(slots[index]);
            if (fired > 0 && (!advent || category != INSTANT)) break;
            cursor++;
            if (category == SOLO) continue;
            save(wand, slots, index);
            casting = true;
            try {
                if (castCurrent()) fired++;
            } finally {
                casting = false;
                if (!channel) restore();
            }
            if (channel || category != INSTANT && fired > 0) break;
        }
        if (advent && fired > 0 && first == 0) {
            StaffPacket.advent(player, StaffPacket.VOLLEY, fired, mask, 0);
            player.swing(hand, true);
        }
        if (cancelled || !channel && cursor == order.size()) close();
        else wait = staff.tier == 2 ? 3 : 4;
    }

    private boolean castCurrent() {
        if (category == INSTANT && target != null && (!target.isAlive() || target.level() != level)) return false;
        ISpell current = staff.getSpell(wand);
        if (current == null || staff.cannotCast(player, wand, current)) return false;
        staff.setSpellConditions(current, wand, player);
        int cost = current instanceof OmniforgeEdictSpell ? Math.round(240 * OmniforgeGear.costScale(player))
                : staff.SoulUse(player, wand);
        if (!player.isCreative() && cost > 0 && !SEHelper.getSoulsAmount(player, cost)) return false;
        if (category == CHANNEL) {
            player.startUsingItem(hand);
            channel = player.getUseItem() == wand;
            return channel;
        }
        ISpell result = GoetyEventFactory.onCastSpell(player, current);
        if (result == null || result != current && staff.cannotCast(player, wand, result)) return false;
        staff.setSpellConditions(result, wand, player);
        // Keep the native cost, spell event, focus cooldown and summon restrictions.
        SPAWNING.set(this);
        try {
            staff.MagicResults(wand, level, player, result);
        } finally {
            SPAWNING.remove();
        }
        return true;
    }

    // Only entities spawned synchronously by this slot are eligible. Never move existing mobs.
    @SubscribeEvent public static void spawn(EntityJoinLevelEvent e) {
        var cast = SPAWNING.get();
        if (cast == null || e.getLevel() != cast.level || e.loadedFromDisk()) return;
        var entity = e.getEntity();
        ServerPlayer p = cast.player;
        Vec3 forward = Vec3.directionFromRotation(0, p.getYRot());
        if (cast.category == SUMMON && entity instanceof com.Polarice3.Goety.common.entities.ally.Summoned mob
                && mob.distanceToSqr(p) < 36) {
            for (int step = 0; step < 10; step++) {
                int slot = cast.summons++;
                Vec3 point = p.position().add(forward.yRot(((slot % 5) - 2) * .62F).scale(2.6 + (slot / 5 % 3) * 1.6));
                var box = mob.getBoundingBox().move(point.subtract(mob.position()));
                if (cast.level.getWorldBorder().isWithinBounds(box) && cast.level.noCollision(mob, box)
                        && cast.level.getEntities(mob, box).isEmpty() && (mob.isNoGravity()
                        || !cast.level.noCollision(mob, box.move(0, -.35, 0)))) {
                    mob.setPos(point);
                    return;
                }
            }
        } else if (cast.advent && cast.category == INSTANT && entity instanceof Projectile bolt
                && bolt.getOwner() == p && bolt.distanceToSqr(p) < 9 && bolt.getDeltaMovement().lengthSqr() > .001) {
            double angle = cast.projectiles++ * 2.4;
            Vec3 origin = p.position().add(0, 4 + Math.sin(angle) * 2, 0).subtract(forward.scale(1.65))
                    .add(forward.yRot(1.5708F).scale(Math.cos(angle) * 2));
            if (!cast.level.noCollision(bolt, bolt.getBoundingBox().move(origin.subtract(bolt.position())))) return;
            Vec3 aim = cast.target != null && p.hasLineOfSight(cast.target)
                    ? cast.target.getBoundingBox().getCenter() : p.pick(32, 1F, false).getLocation();
            // Preserve the spread of projectiles fired off the crosshair.
            if (bolt.getDeltaMovement().normalize().dot(p.getLookAngle()) < .995)
                aim = bolt.position().add(bolt.getDeltaMovement().normalize().scale(18));
            if (cast.level.clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), origin,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) return;
            bolt.setDeltaMovement(aim.subtract(origin).normalize().scale(bolt.getDeltaMovement().length()));
            bolt.setPos(origin);
        }
    }
}
