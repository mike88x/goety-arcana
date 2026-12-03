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
        if (!player.isFallFlying() || !SoulArmor.isFullSet(player)) {
            return;
        }

        // 1) 灵魂形态：滑翔更快
        if (SoulArmor.hasSoulForm(player)) {
            Vec3 look = player.getLookAngle();
            Vec3 motion = player.getDeltaMovement();
            Vec3 boosted = new Vec3(
                    motion.x + look.x * SOUL_FORM_BOOST,
                    motion.y + look.y * SOUL_FORM_BOOST * 0.35D,
                    motion.z + look.z * SOUL_FORM_BOOST);
            double speed = boosted.length();
            if (speed > MAX_GLIDE_SPEED) {
                boosted = boosted.scale(MAX_GLIDE_SPEED / speed);
            }
            player.setDeltaMovement(boosted);
            player.hurtMarked = true;
        }

        // 2) 客户端翼尖粒子
        if (player.level().isClientSide) {
            Vec3 look = player.getLookAngle();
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
