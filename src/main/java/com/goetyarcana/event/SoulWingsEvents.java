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
    private static final int TAKEOFF_MIN_SOUL = 2;
    private static final Map<UUID, Boolean> WAS_GLIDING = new HashMap<>();
    private static final Map<UUID, Boolean> WAS_ON_GROUND = new HashMap<>();

    /** 灵魂形态滑翔时每 tick 额外前向速度。 */
    private static final double SOUL_FORM_BOOST = 0.045D;
    /** 滑翔基础速度上限（格/tick），防止叠加到失控。 */
    private static final double MAX_GLIDE_SPEED = 1.7D;

    /** 起飞保护期：这段时间内不因"擦地"取消滑翔。 */
    public static final String TAKEOFF_GUARD_TAG = "goetyarcana.wings_takeoff_guard";

    /**
     * 强力原地起飞（由客户端空中二段跳请求）：
     * 强制离地 → 给足升力与前推 → hurtMarked 同步 → 进入滑翔 → 8 tick 保护期。
     */
    public static void tryTakeoff(net.minecraft.server.level.ServerPlayer player) {
        if (!SoulArmor.isFullSet(player) || player.isPassenger() || player.isInWater()) {
            return;
        }
        long now = player.level().getGameTime();
        long last = player.getPersistentData().getLong("goetyarcana.wings_last_takeoff");
        if (now - last < 10L) {
            return;
        }
        if (SoulArmor.soulEnergy(player) < 2) {
            return;
        }
        player.getPersistentData().putLong("goetyarcana.wings_last_takeoff", now);
        player.getPersistentData().putLong(TAKEOFF_GUARD_TAG, now + 8L);

        player.setOnGround(false);
        Vec3 look = player.getLookAngle();
        player.setDeltaMovement(look.x * 0.40D, 0.95D, look.z * 0.40D);
        // 必须同步，否则客户端看不到这股速度，表现为"原地卡住"
        player.hurtMarked = true;
        player.startFallFlying();
        player.fallDistance = 0.0F;

        var level = player.serverLevel();
        level.sendParticles(com.goetyarcana.registry.ModParticles.SOUL_WING_MOTE.get(),
                player.getX(), player.getY() + 0.15D, player.getZ(), 28, 0.7D, 0.15D, 0.7D, 0.02D);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                net.minecraft.sounds.SoundEvents.PHANTOM_FLAP, net.minecraft.sounds.SoundSource.PLAYERS,
                0.9F, 1.35F);
        ArcanaLog.debug(ArcanaLog.Cat.ARMOR, "soul wings takeoff(strong) player=%s",
                player.getGameProfile().getName());
    }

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

        // 起飞保护期：若原版因擦地瞬间取消了滑翔，这里补回一次（不无限续命，最多 8 tick）
        long guardUntil = player.getPersistentData().getLong(TAKEOFF_GUARD_TAG);
        long nowTick = player.level().getGameTime();
        if (!player.level().isClientSide && nowTick <= guardUntil
                && !player.isFallFlying() && !player.onGround()
                && player.getDeltaMovement().y > -0.6D) {
            player.startFallFlying();
            player.hurtMarked = true;
        }

        // 0) 不再自动起飞：由原版规则决定（跳起后在空中再按一次跳跃才会展开滑翔）
        // 起飞瞬间（含从高处落下展开）也给一次向上推力，手感更利落
        boolean glidingNow = player.isFallFlying();
        boolean wasGliding = Boolean.TRUE.equals(WAS_GLIDING.put(player.getUUID(), glidingNow));
        WAS_ON_GROUND.put(player.getUUID(), player.onGround());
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

        if (player.isShiftKeyDown()) {
            return; // Shift 悬停交给 VoidSoulReworkEvents 阻尼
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
