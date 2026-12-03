package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.log.ArcanaLog;
import com.goetyarcana.registry.ModParticles;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 灵魂套鞘翅飞行：
 *
 * <ul>
 *   <li>滑翔中禁用烟花加速（右键直接取消）；</li>
 *   <li>灵魂形态下滑翔速度更快（每 tick 沿视线补一点速度，不扩散到走路）；</li>
 *   <li>滑翔时在左右翼尖刷翼尘/光丝粒子（客户端）。</li>
 * </ul>
 *
 * <p>飞行资格与灵魂扣费在 {@code ArcanaArmorItem#canElytraFly / elytraFlightTick}。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SoulWingsEvents {

    /** 起飞瞬间的垂直加速（格/tick），让"跳一下就能飞起来"。 */
    private static final double TAKEOFF_BOOST = 0.45D;
    /** 起飞最少灵魂，避免空能量蹭飞行。 */
    private static final int TAKEOFF_MIN_SOUL = 20;
    private static final Map<UUID, Boolean> WAS_GLIDING = new HashMap<>();
    private static final Map<UUID, Boolean> WAS_ON_GROUND = new HashMap<>();

    /** 灵魂形态滑翔时每 tick 额外前向速度。 */
    private static final double SOUL_FORM_BOOST = 0.045D;
    /** 滑翔基础速度上限（格/tick），防止叠加到失控。 */
    private static final double MAX_GLIDE_SPEED = 1.7D;

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        // 滑翔中禁止烟花加速
        if (event.getEntity().isFallFlying()
                && event.getItemStack().getItem() instanceof FireworkRocketItem) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Player player = event.player;
        if (!SoulArmor.isFullSet(player)) {
            return;
        }

        // 0) 跳跃即起飞：从地面起跳的那一 tick，直接进入滑翔并给一次向上加速
        boolean onGround = player.onGround();
        boolean wasOnGround = Boolean.TRUE.equals(WAS_ON_GROUND.put(player.getUUID(), onGround));
        boolean glidingNow = player.isFallFlying();
        boolean wasGliding = Boolean.TRUE.equals(WAS_GLIDING.put(player.getUUID(), glidingNow));
        if (!player.level().isClientSide && !glidingNow && wasOnGround && !onGround
                && player.getDeltaMovement().y > 0.18D
                && SoulArmor.soulEnergy(player) >= TAKEOFF_MIN_SOUL) {
            player.startFallFlying();
            Vec3 m = player.getDeltaMovement();
            player.setDeltaMovement(m.x, m.y + TAKEOFF_BOOST, m.z);
            player.hurtMarked = true;
            glidingNow = true;
            WAS_GLIDING.put(player.getUUID(), true);
            ArcanaLog.debug(ArcanaLog.Cat.ARMOR, "soul wings takeoff player=%s",
                    player.getGameProfile().getName());
        }
        // 起飞瞬间（含从高处落下展开）也给一次向上推力，手感更利落
        if (!player.level().isClientSide && glidingNow && !wasGliding) {
            Vec3 m = player.getDeltaMovement();
            if (m.y < TAKEOFF_BOOST) {
                player.setDeltaMovement(m.x, m.y + TAKEOFF_BOOST, m.z);
                player.hurtMarked = true;
            }
        }

        if (!player.isFallFlying()) {
            return;
        }

        // 1) 光翼飞行：抬头爬升、低头俯冲（原版鞘翅只能滑翔，这里给它真正的高度控制）
        Vec3 motion = player.getDeltaMovement();
        double pitchRad = Math.toRadians(player.getXRot());
        // 抬头时为正：xRot < 0（向上看）
        double lift = -Math.sin(pitchRad);
        double vy = motion.y + lift * 0.16D - 0.015D; // 抵消大部分重力
        // 水平：轻微把速度往视线水平方向带，避免“只能直线掉”
        Vec3 look = player.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() > 1.0E-6D) {
            horizontal = horizontal.normalize().scale(Math.sqrt(motion.x * motion.x + motion.z * motion.z));
            motion = new Vec3(
                    motion.x * 0.85D + horizontal.x * 0.15D,
                    motion.y,
                    motion.z * 0.85D + horizontal.z * 0.15D);
        }

        // 灵魂形态：整体更快
        if (SoulArmor.hasSoulForm(player)) {
            motion = motion.add(look.scale(SOUL_FORM_BOOST));
        }

        vy = net.minecraft.util.Mth.clamp(vy, -1.6D, 1.1D);
        Vec3 result = new Vec3(motion.x, vy, motion.z);
        double speed = result.length();
        if (speed > MAX_GLIDE_SPEED) {
            result = result.scale(MAX_GLIDE_SPEED / speed);
        }
        player.setDeltaMovement(result);
        player.hurtMarked = true;

        // 2) 客户端翼尖粒子
        if (player.level().isClientSide) {
            Vec3 right = new Vec3(-look.z, 0.0D, look.x);
            if (right.lengthSqr() < 1.0E-6D) {
                return;
            }
            right = right.normalize().scale(1.15D);
            Vec3 base = player.position().add(0.0D, player.getBbHeight() * 0.68D, 0.0D);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 pos = base.add(right.scale(side));
                player.level().addParticle(ModParticles.SOUL_WING_MOTE.get(),
                        pos.x, pos.y, pos.z, 0.0D, -0.01D, 0.0D);
                if (player.tickCount % 3 == 0) {
                    player.level().addParticle(ModParticles.SOUL_WING_RIBBON.get(),
                            pos.x, pos.y, pos.z, 0.0D, 0.0D, 0.0D);
                }
            }
        }

        if (player.tickCount % 100 == 0) {
            ArcanaLog.debug(ArcanaLog.Cat.ARMOR, "soul wings gliding player=%s soul=%d",
                    player.getGameProfile().getName(), SoulArmor.soulEnergy(player));
        }
    }

    private SoulWingsEvents() {
    }
}
