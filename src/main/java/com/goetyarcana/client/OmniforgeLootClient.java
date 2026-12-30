package com.goetyarcana.client;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.goetyarcana.item.OmniforgeEdictFocus;
import com.goetyarcana.network.OmniforgeLootPacket;
import com.goetyarcana.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.lang.reflect.Method;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class OmniforgeLootClient {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String RENDER = "com.goetyarcana.client.renderer.";

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        if (stack.getItem() instanceof IWand && IWand.getFocus(stack).is(ModItems.OMNIFORGE_EDICT_FOCUS.get()))
            OmniforgeEdictFocus.describe(event.getToolTip(), Math.min(1,event.getToolTip().size()));
    }

    // The art delivery can be installed independently of the server update.
    public static void registerRenderers() {
        bind(ModItems.OMNIFORGE_ROBE.get(), "OmniforgeRobeCurioRenderer");
        bind(ModItems.OMNIFORGE_RESONANCE_CHARM.get(), "OmniforgeCharmCurioRenderer");
        bind(ModItems.USURPER_SEAL.get(), "UsurperSealCurioRenderer");
    }

    private static void bind(net.minecraft.world.item.Item item, String name) {
        try {
            var ctor = Class.forName(RENDER + name).asSubclass(top.theillusivec4.curios.api.client.ICurioRenderer.class)
                    .getConstructor();
            top.theillusivec4.curios.api.client.CuriosRendererRegistry.register(item, () -> {
                try { return ctor.newInstance(); }
                catch (ReflectiveOperationException ex) { throw new IllegalStateException(name, ex); }
            });
        } catch (ReflectiveOperationException ex) { LOG.warn("Missing Curios renderer {}", name); }
    }

    private static final Method[] FX = new Method[6];
    static {
        try {
            Class<?> fx = Class.forName(RENDER + "OmniforgeLootVisualsFX");
            FX[1] = fx.getMethod("triggerEdictBurst", double.class,double.class,double.class,float.class,boolean.class);
            FX[2] = fx.getMethod("triggerEchoWave", double.class,double.class,double.class);
            FX[3] = fx.getMethod("triggerRobeShield", int.class);
            FX[4] = fx.getMethod("triggerUsurperAscension");
            FX[5] = fx.getMethod("triggerUsurperBanish", double.class, double.class, double.class);
        } catch (ReflectiveOperationException ex) { LOG.warn("Omniforge loot visuals unavailable"); }
    }

    public static void apply(OmniforgeLootPacket p) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (p.effect() == OmniforgeLootPacket.BANISH) {
            if (FX[5] != null) try { FX[5].invoke(null, p.x(), p.y(), p.z()); }
            catch (ReflectiveOperationException ex) { LOG.warn("Seal banishment FX failed", ex); }
            return;
        }
        if (level.getEntity(p.id()) == null) return;
        var tag = level.getEntity(p.id()).getPersistentData();
        tag.putBoolean(OmniforgeLootPacket.SEAL, p.usurper());
        tag.putLong(OmniforgeLootPacket.SLOW, p.timeSlowUntil());
        tag.putBoolean("goetyarcana.robe_active", p.robe());
        tag.putInt("goetyarcana.robe_echo_mask", p.mask());
        tag.putInt("goetyarcana.edict_charge", p.charge());
        tag.putInt("goetyarcana.last_spell_type", p.school());
        tag.putLong("goetyarcana.last_spell_until", p.until());
        if (p.effect() <= 0 || p.effect() >= FX.length || FX[p.effect()] == null) return;
        try {
            switch (p.effect()) {
                case 1 -> FX[1].invoke(null, p.x(),p.y(),p.z(),p.radius(),p.full());
                case 2 -> FX[2].invoke(null, p.x(),p.y(),p.z());
                case 3 -> FX[3].invoke(null, p.id());
                case 4 -> { if (Minecraft.getInstance().player == level.getEntity(p.id())) FX[4].invoke(null); }
            }
        } catch (ReflectiveOperationException ex) { LOG.error("Omniforge loot effect failed", ex); }
    }
}
