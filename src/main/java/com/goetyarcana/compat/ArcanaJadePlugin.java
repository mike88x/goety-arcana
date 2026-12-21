package com.goetyarcana.compat;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.VinePoisonTracker;
import com.goetyarcana.combat.VoidBlastCurseTracker;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade 软依赖插件：给那些「服务端留不住 MobEffect」的目标补一行诅咒/藤毒倒计时。
 *
 * <p>使徒之类的 BOSS 会当场抹掉效果，Jade 读 activeEffects 自然看不到；
 * 这里直接查我们自己的记账表（{@link VoidBlastCurseTracker} / {@link VinePoisonTracker}），
 * 通过 Jade 的服务端数据通道送过去。Jade 不在时整个类不会被加载。</p>
 */
@WailaPlugin(GoetyArcanaMod.MOD_ID)
public final class ArcanaJadePlugin implements IWailaPlugin {

    private static final ResourceLocation CURSE_UID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "void_blast_curse_info");
    private static final ResourceLocation POISON_UID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "vine_poison_info");

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerEntityDataProvider(new CurseServerData(), LivingEntity.class);
        registration.registerEntityDataProvider(new PoisonServerData(), LivingEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.hideTarget(com.goetyarcana.registry.ModEntities.DREAM_GAZER.get());
        registration.registerEntityComponent(new CurseClientComponent(), LivingEntity.class);
        registration.registerEntityComponent(new PoisonClientComponent(), LivingEntity.class);
    }

    // ---------------------------------------------------------------- 诅咒

    private static final class CurseServerData implements IServerDataProvider<EntityAccessor> {
        @Override
        public void appendServerData(CompoundTag tag, EntityAccessor accessor) {
            if (!(accessor.getEntity() instanceof LivingEntity living)) {
                return;
            }
            if (living.hasEffect(ModEffects.VOID_BLAST_CURSE.get())) {
                return; // Jade 自己已经能显示效果，不重复
            }
            int remain = VoidBlastCurseTracker.remainingTicks(living,
                    (int) living.level().getGameTime());
            if (remain > 0) {
                tag.putInt("ArcanaCurseTicks", remain);
            }
        }

        @Override
        public ResourceLocation getUid() {
            return CURSE_UID;
        }
    }

    private static final class CurseClientComponent implements IEntityComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (data == null || !data.contains("ArcanaCurseTicks")) {
                return;
            }
            int ticks = data.getInt("ArcanaCurseTicks");
            tooltip.add(Component.translatable("jade.potion",
                            Component.translatable("jade.goetyarcana.void_blast_curse"),
                            net.minecraft.util.StringUtil.formatTickDuration(ticks))
                    .withStyle(ChatFormatting.DARK_PURPLE));
        }

        @Override
        public ResourceLocation getUid() {
            return CURSE_UID;
        }
    }

    // ---------------------------------------------------------------- 藤毒

    private static final class PoisonServerData implements IServerDataProvider<EntityAccessor> {
        @Override
        public void appendServerData(CompoundTag tag, EntityAccessor accessor) {
            Entity entity = accessor.getEntity();
            if (!(entity instanceof LivingEntity living)) {
                return;
            }
            if (living.hasEffect(ModEffects.VINE_POISON.get())) {
                return;
            }
            if (VinePoisonTracker.isPoisoned(living, (int) living.level().getGameTime())) {
                tag.putBoolean("ArcanaVinePoison", true);
            }
        }

        @Override
        public ResourceLocation getUid() {
            return POISON_UID;
        }
    }

    private static final class PoisonClientComponent implements IEntityComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (data == null || !data.getBoolean("ArcanaVinePoison")) {
                return;
            }
            tooltip.add(Component.translatable("jade.goetyarcana.vine_poison")
                    .withStyle(ChatFormatting.GREEN));
        }

        @Override
        public ResourceLocation getUid() {
            return POISON_UID;
        }
    }
}
