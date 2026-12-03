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
    private static final double TAKEOFF_BOOST = 0.62D;
    /** 起飞最少灵魂，避免空能量蹭飞行。 */
    private static final int TAKEOFF_MIN_SOUL = 2;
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
        // 起跳检测放宽：只要“刚离地 + 明显向上”，不依赖 onGround 的严格跳变（边缘/台阶也生效）
        boolean jumping = !onGround && player.getDeltaMovement().y > 0.18D
                && (wasOnGround || player.getDeltaMovement().y > 0.32D);
        if (!player.level().isClientSide && !glidingNow && jumping
                && SoulArmor.soulEnergy(player) >= TAKEOFF_MIN_SOUL) {
            player.startFallFlying();
            Vec3 m = player.getDeltaMovement();
            // 至少抬到 0.62，确保起跳那一下真的飞得起来
            player.setDeltaMovement(m.x, Math.max(m.y, TAKEOFF_BOOST), m.z);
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

        // 1) 光翼飞行：改为“加速度 + 惯性”，避免直升机式的瞬间垂直移动
        Vec3 motion = player.getDeltaMovement();
        Vec3 look = player.getLookAngle();
        // 抬头才有升力，且留 6° 死区（平飞时不会被微小的抬头拽起来）
        double lift = -Math.sin(Math.toRadians(player.getXRot()));
        double effectiveLift = lift > 0.10D ? (lift - 0.10D) : 0.0D;

        boolean soulForm = SoulArmor.hasSoulForm(player);
        double accel = soulForm ? 0.055D : 0.035D;
        double maxHorizontal = soulForm ? 1.75D : 1.45D;

        // 垂直：用加速度累积，而不是每 tick 直接改速度
        double vy = motion.y + effectiveLift * (soulForm ? 0.085D : 0.075D) - 0.02D;
        vy = net.minecraft.util.Mth.clamp(vy, -1.5D, soulForm ? 0.70D : 0.55D);

        // 水平：朝视线方向缓慢加速，保留惯性（松开按键还会继续滑）
        double hx = motion.x + look.x * accel;
        double hz = motion.z + look.z * accel;
        double hSpeed = Math.sqrt(hx * hx + hz * hz);
        if (hSpeed > maxHorizontal) {
            hx *= maxHorizontal / hSpeed;
            hz *= maxHorizontal / hSpeed;
        }
        // 轻微空气阻力，让速度有“上限感”而不是无限叠加
        hx *= 0.995D;
        hz *= 0.995D;

        player.setDeltaMovement(hx, vy, hz);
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
