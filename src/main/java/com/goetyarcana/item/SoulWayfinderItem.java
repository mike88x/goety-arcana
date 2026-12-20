package com.goetyarcana.item;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/** 寻渊魂盘：右键放出青白引魂星轨，指向最近的魂渊古圣所（仅主世界）。 */
public final class SoulWayfinderItem extends Item {
    public static final TagKey<Structure> SOUL_SANCTUM_LOCATOR = TagKey.create(Registries.STRUCTURE,
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_sanctum_locator"));
    private static final int COOLDOWN = 60;
    public static final double ARRIVAL_RADIUS = 32.0D;
    private static final int TRAIL_TICKS = 50;
    private static final double TRAIL_LENGTH = 14.0D;
    private static final String[] DIR_KEYS = {
            "east", "south_east", "south", "south_west",
            "west", "north_west", "north", "north_east"
    };

    public SoulWayfinderItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    @Nullable
    public static GlobalPos getGlobalTarget(Level level, ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("TargetX", Tag.TAG_INT) || !tag.contains("TargetZ", Tag.TAG_INT)
                || !level.dimension().location().equals(ResourceLocation.tryParse(tag.getString("TargetDim")))) {
            return null;
        }
        return GlobalPos.of(level.dimension(), new BlockPos(tag.getInt("TargetX"), 64, tag.getInt("TargetZ")));
    }

    public static double distanceToTarget(Level level, ItemStack stack, @Nullable Entity entity) {
        if (entity == null) return -1.0D;
        GlobalPos target = getGlobalTarget(level, stack);
        if (target == null) return -1.0D;
        return Math.hypot(target.pos().getX() + 0.5D - entity.getX(), target.pos().getZ() + 0.5D - entity.getZ());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.goetyarcana.soul_wayfinder.desc").withStyle(ChatFormatting.AQUA));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.success(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.dimension() != Level.OVERWORLD) {
            player.displayClientMessage(
                    Component.translatable("message.goetyarcana.soul_wayfinder.wrong_dim").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.success(stack);
        }

        player.getCooldowns().addCooldown(this, COOLDOWN);
        BlockPos target = server.findNearestMapStructure(SOUL_SANCTUM_LOCATOR, player.blockPosition(), 100, false);
        if (target == null) {
            player.displayClientMessage(
                    Component.translatable("message.goetyarcana.soul_wayfinder.not_found").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.success(stack);
        }

        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt("TargetX", target.getX());
        tag.putInt("TargetZ", target.getZ());
        tag.putString("TargetDim", level.dimension().location().toString());

        double dx = target.getX() + 0.5D - player.getX();
        double dz = target.getZ() + 0.5D - player.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        Vec3 dir = new Vec3(dx, 0.0D, dz);
        if (dir.lengthSqr() < 0.25D) {
            dir = new Vec3(player.getLookAngle().x, 0.0D, player.getLookAngle().z);
        }
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        }
        dir = dir.normalize();

        boolean underground = distance < ARRIVAL_RADIUS;
        if (underground) {
            player.displayClientMessage(
                    Component.translatable("message.goetyarcana.soul_wayfinder.here").withStyle(ChatFormatting.AQUA), true);
        } else {
            double angle = Math.toDegrees(Math.atan2(dz, dx));
            int index = (int) Math.round(angle / 45.0D) & 7;
            Component where = Component.translatable(
                    "message.goetyarcana.soul_wayfinder.dir." + DIR_KEYS[index]).withStyle(ChatFormatting.AQUA);
            player.displayClientMessage(
                    Component.translatable(distance >= 160.0D
                                    ? "message.goetyarcana.soul_wayfinder.far"
                                    : "message.goetyarcana.soul_wayfinder.near",
                            where, (int) Math.round(distance)).withStyle(ChatFormatting.GRAY), true);
        }

        double eyeY = player.getEyePosition().y;
        Vec3 origin = new Vec3(player.getX(), eyeY - 0.25D, player.getZ()).add(dir.scale(0.6D));
        server.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9F, 0.8F);
        server.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.7F, 0.9F);
        scheduleTrail(server, origin, dir, underground);
        player.swing(hand, true);
        return InteractionResultHolder.success(stack);
    }

    private static void scheduleTrail(ServerLevel level, Vec3 origin, Vec3 dir, boolean underground) {
        MinecraftServer server = level.getServer();
        int start = server.getTickCount();
        for (int i = 0; i < TRAIL_TICKS; i++) {
            int age = i;
            server.tell(new TickTask(start + i, () -> trailTick(level, origin, dir, underground, age)));
        }
    }

    private static void trailTick(ServerLevel level, Vec3 origin, Vec3 dir, boolean underground, int age) {
        if (age < 20) {
            // 星轨在前 20 tick 内从手心长到 14 格；只喷最近一段，让前端持续向前推进。
            double reach = TRAIL_LENGTH * Math.min(1.0D, (age + 1) / 20.0D);
            for (double d = Math.max(0.0D, reach - 3.0D); d <= reach + 1.0E-4D; d += 0.5D) {
                emit(level, pointAt(origin, dir, underground, d), d, 1.0D);
            }
            emit(level, pointAt(origin, dir, underground, reach), reach, 0.0D);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    pointAt(origin, dir, underground, reach).x,
                    pointAt(origin, dir, underground, reach).y,
                    pointAt(origin, dir, underground, reach).z,
                    1, 0.01D, 0.01D, 0.01D, 0.0D);
        } else if (age % 3 == 0) {
            // 后 1 秒仅稀疏补点，保持轨道若隐若现直到散去。
            for (int k = 0; k < 5; k++) {
                double d = TRAIL_LENGTH * ((k + 0.5D) / 5.0D);
                Vec3 p = pointAt(origin, dir, underground, d);
                double j = underground ? 0.12D : 0.22D;
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                        p.x + (level.random.nextDouble() - 0.5D) * j * 2.0D,
                        p.y + (level.random.nextDouble() - 0.5D) * j * 2.0D,
                        p.z + (level.random.nextDouble() - 0.5D) * j * 2.0D,
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    private static void emit(ServerLevel level, Vec3 p, double distance, double density) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                p.x, p.y, p.z, 1, 0.015D, 0.015D, 0.015D, 0.0D);
        if (density > 0.5D) {
            double j = 0.08D + 0.08D * (distance / TRAIL_LENGTH);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    p.x + (level.random.nextDouble() - 0.5D) * j,
                    p.y + (level.random.nextDouble() - 0.5D) * j,
                    p.z + (level.random.nextDouble() - 0.5D) * j,
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private static Vec3 pointAt(Vec3 origin, Vec3 dir, boolean underground, double distance) {
        double s = distance / TRAIL_LENGTH;
        double y = underground
                ? -9.5D * s
                : 1.6D * s + 0.8D * Math.sin(Math.PI * s);
        return new Vec3(origin.x + dir.x * distance, origin.y + y, origin.z + dir.z * distance);
    }
}
