package com.goetyarcana.staff;

import com.Polarice3.Goety.api.magic.ISpell;
import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.common.events.spell.GoetyEventFactory;
import com.goetyarcana.spell.OmniforgeEdictSpell;
import com.goetyarcana.combat.OmniforgeGear;
import com.Polarice3.Goety.utils.SEHelper;
import com.Polarice3.Goety.utils.WandUtil;
import com.goetyarcana.network.StaffPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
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
    private final int slotIndex;
    private ItemStack originalFocus;
    private final LivingEntity target;
    private final List<Integer> order = new ArrayList<>();
    private int mask, cursor, castedThisRound, wait, projectiles, summons, category;
    private boolean channel, cancelled, casting;
    private ISpell channelSpell;
    private int channelTicks, channelDuration;
    private static final ThreadLocal<Boolean> HOLD = ThreadLocal.withInitial(() -> false);

    private StaffCast(ServerPlayer p, InteractionHand hand, boolean advent) {
        this.player = p;
        this.hand = hand;
        this.level = p.serverLevel();
        this.wand = p.getItemInHand(hand);
        this.staff = (OmniforgeStaff)wand.getItem();
        this.original = primary(wand);
        this.slotIndex = hand == InteractionHand.MAIN_HAND ? p.getInventory().selected : 40;
        var slots = read(wand);
        this.originalFocus = slots[original].copy();
        if (!originalFocus.isEmpty() && !StaffSlots.hasStoredPrimary(wand)) save(wand, slots, original);
        this.advent = advent;
        Vec3 eye = p.getEyePosition();
        Vec3 hit = p.pick(48, 1F, false).getLocation();
        var aimed = ProjectileUtil.getEntityHitResult(level, p, eye, hit, p.getBoundingBox()
                .expandTowards(hit.subtract(eye)).inflate(1), e -> e instanceof LivingEntity
                && e.isAlive() && e.isPickable() && !e.isSpectator());
        target = aimed == null ? null : (LivingEntity) aimed.getEntity();
        int[] links = links(wand);
        if (links.length == 0) links = new int[]{ original };
        for (int cat = INSTANT; cat <= MOVE; cat++) {
            for (int i : links) {
                if (i < 0 || i >= COUNT || order.contains(i) || category(slots[i]) != cat) continue;
                order.add(i);
                mask |= 1 << spell(slots[i]).getSpellType().ordinal();
            }
        }
    }

    static boolean busy(ServerPlayer p) { return ACTIVE.containsKey(p); }

    /** A chained cast holds right-click only so a release packet can stop a channel; it must not pick the primary. */
    static void holdUse(net.minecraft.world.entity.player.Player p, InteractionHand hand) {
        HOLD.set(true);
        try { p.startUsingItem(hand); } finally { HOLD.set(false); }
    }

    public static boolean holdingUseStart() { return HOLD.get(); }

    /** The wand whose channel is being simulated while the native using state is absent. */
    public static ItemStack channelWand(ServerPlayer p) {
        var cast = ACTIVE.get(p);
        return cast != null && cast.channel ? cast.wand : ItemStack.EMPTY;
    }

    public static boolean channeling(ServerPlayer p) {
        var cast = ACTIVE.get(p);
        return cast != null && cast.channel;
    }

    /** The authoritative primary focus captured before a cast temporarily mirrors other slots. */
    public static ItemStack originalFocus(ServerPlayer p, ItemStack wand) {
        var cast = ACTIVE.get(p);
        return cast != null && cast.wand == wand ? cast.originalFocus.copy() : ItemStack.EMPTY;
    }

    public static void replaceOriginalFocus(ServerPlayer p, ItemStack wand, ItemStack next) {
        var cast = ACTIVE.get(p);
        if (cast != null && cast.wand == wand) cast.originalFocus = next.copy();
    }

    static void start(ServerPlayer p, InteractionHand hand, boolean advent) {
        if (busy(p) || p.isUsingItem() || p.isSpectator() || !p.isAlive() || p.containerMenu != p.inventoryMenu) return;
        var cast = new StaffCast(p, hand, advent);
        if (cast.order.isEmpty()) return;
        ACTIVE.put(p, cast);
        if (advent) {
            cast.wait = 30;
            cast.level.playSound(null, p.blockPosition(), com.goetyarcana.registry.ModSounds.OMNIFORGE_BANISH_CHAIN.get(),
                    net.minecraft.sounds.SoundSource.PLAYERS, .7F, .85F);
            StaffPacket.advent(p, StaffPacket.START, cast.staff.tier == 2 ? 1 : 0, cast.mask, 76);
        }
    }

    static void completed(ServerPlayer p, ItemStack stack) {
        interrupted(p, stack);
    }

    static void interrupted(ServerPlayer p, ItemStack stack) {
        var cast = ACTIVE.get(p);
        if (cast != null && !cast.advent && cast.wand == stack) cancel(p);
    }

    static void cancel(ServerPlayer p) {
        var cast = ACTIVE.get(p);
        if (cast == null) return;
        cast.cancelled = true;
        if (!cast.casting) cast.close();
    }

    private void restore() {
        if (!wand.isEmpty()) ProtectedStaffCapability.mirror(wand, originalFocus);
    }

    private boolean holdingStaff() {
        var bySlot = player.getInventory().getItem(slotIndex);
        return !wand.isEmpty() && bySlot == wand && player.getItemInHand(hand) == wand;
    }

    private void close() {
        if (!ACTIVE.remove(player, this)) return;
        try { stopChannel(); } finally { restore(); }
        if (player.isUsingItem() && ItemStack.isSameItem(player.getUseItem(), wand)) player.stopUsingItem();
        if (advent && cancelled) StaffPacket.advent(player, StaffPacket.END, 0, mask, 0);
    }

    // The native channel needs a client using state. A queued channel starts late, so advance it here instead.
    private void tickChannel() {
        if (channelSpell == null || !player.isAlive() || player.isSpectator() || player.serverLevel() != level
                || com.goetyarcana.event.UsurperField.silenced(player)
                || player.hasEffect(com.goetyarcana.registry.ModEffects.ENTANGLED.get())
                || !holdingStaff() || wand.isEmpty() || player.containerMenu != player.inventoryMenu) {
            cancel(player);
            return;
        }
        int elapsed = channelTicks++;
        ISpell active = GoetyEventFactory.onCastingSpell(player, wand, channelSpell, elapsed);
        if (active == null) {
            skipChannel();
            return;
        }
        channelSpell = active;
        var stats = WandUtil.getStats(player, active);
        if (elapsed == 1) {
            var sound = staff.CastingSound(wand, player);
            if (sound != null) {
                active.startSpell(level, player, wand, stats);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), sound,
                        net.minecraft.sounds.SoundSource.PLAYERS, staff.castingVolume(wand), staff.castingPitch(wand));
            }
        }
        active.useSpell(level, player, wand, elapsed, stats);
        boolean beam = !(active instanceof com.Polarice3.Goety.api.magic.IChargingSpell upSpell)
                || upSpell.castUp(player, wand) > 0;
        if (beam) staff.useParticles(level, player, wand, active);
        if (channelTicks >= channelDuration) {
            completeChannel();
            return;
        }
        if (active instanceof com.Polarice3.Goety.api.magic.IChargingSpell charging) {
            int up = charging.castUp(player, wand);
            if (up <= 0 || elapsed >= up) {
                CompoundTag tag = wand.getOrCreateTag();
                int cool = tag.getInt("Cool") + 1;
                tag.putInt("Cool", cool);
                if (cool >= staff.Cooldown(wand)) {
                    tag.putInt("Cool", 0);
                    if (charging.shotsNumber(player, wand) > 0) staff.increaseShots(wand);
                    SPAWNING.set(this);
                    try {
                        staff.MagicResults(wand, level, player, charging);
                        castedThisRound++;
                    } finally {
                        SPAWNING.remove();
                    }
                }
            }
        }
        if (!player.isCreative() && !SEHelper.getSoulsAmount(player, active.soulCost(player, wand))) {
            skipChannel();
        }
    }

    private void skipChannel() {
        stopChannel();
        restore();
        wait = 4;
    }

    private void completeChannel() {
        if (!channel) return;
        channel = false;
        ISpell finished = channelSpell;
        channelSpell = null;
        try {
            ISpell result = GoetyEventFactory.onCastSpell(player, finished);
            if (result != null) {
                SPAWNING.set(this);
                staff.MagicResults(wand, level, player, result);
                castedThisRound++;
            }
        } finally {
            SPAWNING.remove();
            clearCharge();
            restore();
        }
        wait = 4;
    }

    private void stopChannel() {
        if (!channel) return;
        channel = false;
        ISpell spell = channelSpell;
        channelSpell = null;
        try {
            if (spell == null || channelTicks == 0) return;
            int remaining = Math.max(0, channelDuration - channelTicks);
            ISpell stop = GoetyEventFactory.onStopSpell(player, wand, spell, channelTicks, remaining);
            if (stop != null) {
                stop.stopSpell(level, player, wand, IWand.getFocus(wand), channelTicks, WandUtil.getStats(player, stop));
            }
        } finally {
            clearCharge();
        }
    }

    private void clearCharge() {
        com.goetyarcana.spell.FinalEdictSpell.finish(player);
        OmniforgeEdictSpell.charge(player, 0);
        player.getPersistentData().remove(OmniforgeEdictSpell.CHARGE + "_duration");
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
        if (!advent && (!player.isUsingItem() || player.getUsedItemHand() != hand)
                || cancelled || com.goetyarcana.event.UsurperField.silenced(player) || !player.isAlive() || player.isSpectator() || player.serverLevel() != level
                || !holdingStaff() || wand.isEmpty() || player.containerMenu != player.inventoryMenu) {
            cancel(player);
            return;
        }
        if (channel) {
            casting = true;
            try { tickChannel(); } finally { casting = false; }
            if (cancelled) close();
            return;
        }
        if (player.isUsingItem() && !ItemStack.isSameItem(player.getUseItem(), wand)) { cancel(player); return; }
        if (wait > 0 && --wait > 0) return;
        int fired = 0;
        int first = cursor;
        while (cursor < order.size() && !cancelled && player.isAlive() && player.serverLevel() == level
                && holdingStaff()) {
            int index = order.get(cursor);
            ItemStack[] slots = read(wand);
            category = category(slots[index]);
            if (fired > 0 && (!advent || category != INSTANT)) break;
            cursor++;
            if (category == SOLO) continue;
            ProtectedStaffCapability.mirror(wand, slots[index]);
            casting = true;
            try {
                if (castCurrent()) {
                    fired++;
                    if (!channel) castedThisRound++;
                }
            } finally {
                casting = false;
                if (!channel) {
                    if (category == CHANNEL) clearCharge();
                    restore();
                }
            }
            if (channel || category != INSTANT && fired > 0) break;
        }
        if (advent && fired > 0 && first == 0) {
            StaffPacket.advent(player, StaffPacket.VOLLEY, fired, mask, 0);
            player.swing(hand, true);
        }
        if (cancelled) close();
        else if (!channel && cursor == order.size()) finishRound(fired > 0);
        else wait = staff.tier == 2 ? 3 : 4;
    }

    private void finishRound(boolean firedNow) {
        if (castedThisRound == 0) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.goetyarcana.staff.empty"), true);
            // Drop all work but keep the native hold until release to suppress vanilla auto-use.
            if (!advent) {
                ACTIVE.remove(player, this);
                return;
            }
        }
        if (advent || !holdingStaff() || !player.isUsingItem() || !OmniforgeStaff.chained(wand)) {
            close();
            return;
        }
        // Refresh aim and slot order only at the round boundary. A final channel already waited.
        var next = new StaffCast(player, hand, false);
        next.wait = firedNow ? (staff.tier == 2 ? 3 : 4) : 0;
        ACTIVE.replace(player, this, next);
    }

    private boolean castCurrent() {
        if (category == INSTANT && target != null && (!target.isAlive() || target.level() != level)) return false;
        if (wand.getTag() != null) {
            wand.getTag().remove("Shots");
            wand.getTag().remove("Cast Time");
            wand.getTag().remove("Cool");
        }
        if (SEHelper.getFocusCoolDown(player).isOnCooldown(IWand.getFocus(wand).getItem())) return false;
        ISpell current = staff.getSpell(wand);
        if (current == null || staff.cannotCast(player, wand, current)) return false;
        staff.setSpellConditions(current, wand, player);
        int cost = current instanceof OmniforgeEdictSpell ? Math.round(240 * OmniforgeGear.costScale(player))
                : staff.SoulUse(player, wand);
        if (!player.isCreative() && cost > 0 && !SEHelper.getSoulsAmount(player, cost)) return false;
        if (category == CHANNEL) {
            int base = Math.max(1, current.castDuration(player, wand));
            var start = new LivingEntityUseItemEvent.Start(player, wand, base);
            MinecraftForge.EVENT_BUS.post(start);
            if (start.isCanceled()) return false;
            ISpell started = GoetyEventFactory.onStartSpell(player, wand, current);
            if (started == null || started != current && staff.cannotCast(player, wand, started)) return false;
            staff.setSpellConditions(started, wand, player);
            channelDuration = Math.max(1, start.getDuration());
            channelTicks = 0;
            channelSpell = started;
            channel = true;
            return true;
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
            Vec3 origin = null;
            // The high ring is preferred; in a low room shrink it toward the shoulder instead of dropping the shot.
            for (int attempt = 0; attempt < 5 && origin == null; attempt++) {
                double squash = 1.0 - attempt * 0.2;
                double height = Math.max(0.8, (4.0 + Math.sin(angle) * 2.0) * squash);
                double behind = 1.65 * (0.35 + 0.65 * squash);
                Vec3 point = p.position().add(0, height, 0).subtract(forward.scale(behind))
                        .add(forward.yRot(1.5708F).scale(Math.cos(angle) * 2.0 * squash));
                if (!cast.level.noCollision(bolt, bolt.getBoundingBox().move(point.subtract(bolt.position())))) continue;
                if (cast.level.clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), point,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                origin = point;
            }
            if (origin == null) return;
            Vec3 aim = cast.target != null && p.hasLineOfSight(cast.target)
                    ? cast.target.getBoundingBox().getCenter() : p.pick(32, 1F, false).getLocation();
            // Preserve the spread of projectiles fired off the crosshair.
            if (bolt.getDeltaMovement().normalize().dot(p.getLookAngle()) < .995)
                aim = bolt.position().add(bolt.getDeltaMovement().normalize().scale(18));
            bolt.setDeltaMovement(aim.subtract(origin).normalize().scale(bolt.getDeltaMovement().length()));
            bolt.setPos(origin);
        }
    }
}
