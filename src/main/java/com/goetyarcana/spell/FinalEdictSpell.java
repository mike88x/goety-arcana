package com.goetyarcana.spell;

import com.goetyarcana.registry.ModSounds;
import net.minecraft.util.Mth;
import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.combat.OmniforgeGear;
import com.goetyarcana.entity.OmniforgeLaws;
import com.goetyarcana.event.OmniforgeLootEvents;
import com.goetyarcana.event.UsurperField;
import com.goetyarcana.registry.ModItems;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import java.util.*;
import static com.goetyarcana.arena.OmniforgeConfig.*;
import static com.goetyarcana.network.OmniforgeLootPacket.*;

@Mod.EventBusSubscriber(modid="goetyarcana")
public final class FinalEdictSpell extends OmniforgeEdictSpell {
    private static final Map<ServerPlayer,Cast> ACTIVE = new WeakHashMap<>();
    private static final Map<ServerLevel,List<Bolt>> FLIGHTS = new IdentityHashMap<>();
    private static final int[] COLORS = {0xe9c45b,0x71e8d8,0xff6020,0x9a88f5,0x92eaff,0xc68b52,
            0xe9ffff,0x84aafa,0x177fe2,0x75db54,0xb653ff};

    public static boolean loaded(ItemStack stack) {
        return stack.getItem() instanceof IWand && IWand.getFocus(stack).is(ModItems.FINAL_EDICT_FOCUS.get());
    }

    @Override public int defaultCastDuration() { return 120; }
    @Override public int castDuration(LivingEntity caster, ItemStack staff) { return FINAL_EDICT_CHANNEL_TICKS.get(); }

    static final class Cast {
        final int duration, interval;
        final Set<UUID> wounded = new HashSet<>(), rolled = new HashSet<>();
        int used, fired, lastVolleySoundTick = -100, volleySoundCount;
        Cast(int duration, int interval) { this.duration=duration; this.interval=interval; }
        boolean firstWound(UUID id) { return wounded.contains(id) && rolled.add(id); }
        int due() {
            int waves = (duration + interval - 1) / interval;
            return (used / interval + 1) * Math.max(11,waves) / waves;
        }
    }

    public static boolean friendly(ServerPlayer p, Entity target) {
        return target == p || target.isAlliedTo(p) || p.isAlliedTo(target)
                || target instanceof OwnableEntity own && p.getUUID().equals(own.getOwnerUUID());
    }

    public static void start(ServerPlayer p, int duration) {
        Cast cast = new Cast(duration, FINAL_EDICT_WAVE_INTERVAL_TICKS.get());
        double r = FINAL_EDICT_ERASE_RANGE.get();
        for (var mob : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                e -> !(e instanceof Player) && e.isAlive() && e.distanceToSqr(p)<=r*r && !friendly(p,e)
                        && e.getHealth()<e.getMaxHealth() && !OmniforgeLootEvents.boss(e)))
            cast.wounded.add(mob.getUUID());
        ACTIVE.put(p,cast);
    }

    @Override public void useSpell(ServerLevel level, LivingEntity caster, ItemStack staff, int elapsed, SpellStat stats) {
        if (!(caster instanceof ServerPlayer p)) return;
        Cast cast = ACTIVE.get(p);
        if (cast == null || cast.used >= cast.duration || UsurperField.silenced(p)) return;
        // Pay before the first volley so a cancelled channel cannot fire for free.
        if (cast.used == 0) {
            int cost = p.isCreative() ? 0 : Math.round(240 * OmniforgeGear.costScale(p));
            if (SEHelper.getFocusCoolDown(p).isOnCooldown(ModItems.FINAL_EDICT_FOCUS.get())
                    || cost > 0 && !SEHelper.getSoulsAmount(p,cost)) {
                p.displayClientMessage(Component.translatable("omniforge.goetyarcana.cost",cost),true);
                ACTIVE.remove(p);
                return;
            }
            if (cost>0) SEHelper.decreaseSoulsNoDiscount(p,cost);
            level.playSound(null, p.blockPosition(), ModSounds.OMNIFORGE_EDICT_CHARGE.get(), p.getSoundSource(), .74F, .96F);
            OmniforgeLootEvents.edict(p,((IWand)staff.getItem()).getSpellType(),cost);
        }
        if (cast.used % cast.interval == 0) {
            var enemies = OmniforgeLootEvents.enemies(p,24);
            int due = cast.due();
            // Empty waves do not bank damage for the next enemy to enter range.
            if (enemies.isEmpty()) cast.fired = due;
            else {
                int before = cast.fired;
                while (cast.fired < due) {
                    int index = cast.fired++;
                    FLIGHTS.computeIfAbsent(level,k -> new ArrayList<>()).add(
                            new Bolt(p,enemies.get(index % enemies.size()),cast,index%11));
                }
                if (cast.fired > before && cast.used - cast.lastVolleySoundTick >= 4) {
                    cast.lastVolleySoundTick = cast.used;
                    float pitch = Mth.clamp(.88F + cast.volleySoundCount++ * .035F, .88F, 1.18F);
                    level.playSound(null, p.blockPosition(), ModSounds.OMNIFORGE_EDICT_VOLLEY.get(), p.getSoundSource(), .56F, pitch);
                }
            }
        }
        p.getPersistentData().putInt(FINAL_CHARGE,++cast.used);
        send(p,STATE,0,false);
    }

    public static void finish(ServerPlayer p) {
        Cast cast = ACTIVE.remove(p);
        if (cast != null && cast.used > 0) {
            SEHelper.addCooldown(p,ModItems.FINAL_EDICT_FOCUS.get(),220);
            p.level().playSound(null, p.blockPosition(), ModSounds.OMNIFORGE_EDICT_FINALE.get(), p.getSoundSource(), .88F, 1F);
        }
        if (p.getPersistentData().getInt(FINAL_CHARGE)>0) {
            p.getPersistentData().remove(FINAL_CHARGE);
            send(p,STATE,0,false);
        }
    }

    @Override public void stopSpell(ServerLevel l, LivingEntity caster, ItemStack wand, ItemStack focus, int used, SpellStat stats) {
        if (caster instanceof ServerPlayer p) finish(p);
    }
    @Override public void SpellResult(ServerLevel l, LivingEntity caster, ItemStack wand, SpellStat stats) {
        if (caster instanceof ServerPlayer p) finish(p);
    }

    public static final class LawDamage extends OmniforgeLootEvents.FocusDamage {
        public final int law;
        public final boolean ultimate;
        LawDamage(ServerPlayer p,int law,boolean ultimate) {
            super(p.damageSources().indirectMagic(p,p).typeHolder(),p);
            this.law=law;
            this.ultimate=ultimate;
        }
    }

    public static void hit(ServerPlayer p, LivingEntity e, int law, boolean ultimate) {
        if (!e.isAlive() || friendly(p,e)) return;
        if (!new LawDamage(p,law,ultimate).hit(e,8+p.getRandom().nextInt(7)) || !e.isAlive()) return;
        switch (OmniforgeLaws.school(law)) {
            case NECROMANCY -> SEHelper.increaseSouls(p,1);
            case NETHER -> e.setSecondsOnFire(2);
            case ILL -> e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,40));
            case FROST -> { e.setTicksFrozen(e.getTicksFrozen()+60); e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,40,1)); }
            case GEOMANCY -> e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,15,2));
            case WIND -> e.knockback(.4,p.getX()-e.getX(),p.getZ()-e.getZ());
            case STORM -> e.addEffect(new MobEffectInstance(MobEffects.GLOWING,50));
            case ABYSS -> e.addEffect(new MobEffectInstance(MobEffects.DARKNESS,30));
            case WILD -> e.addEffect(new MobEffectInstance(MobEffects.POISON,40));
            case VOID -> e.addEffect(new MobEffectInstance(MobEffects.LEVITATION,8));
            default -> {}
        }
    }

    // Server-side flight retains the original cast's snapshot even after release or recasting.
    private static final class Bolt {
        final ServerPlayer owner;
        final LivingEntity target;
        final Cast cast;
        final int law;
        final DustParticleOptions dust;
        Vec3 pos,velocity;
        int age;
        Bolt(ServerPlayer p,LivingEntity e,Cast cast,int law) {
            owner=p; target=e; this.cast=cast; this.law=law;
            double angle=p.getRandom().nextDouble()*Math.PI*2;
            var radial=new Vec3(Math.cos(angle),0,Math.sin(angle));
            pos=p.position().add(radial.scale(2.2+p.getRandom().nextDouble()*1.6)).add(0,.8+p.getRandom().nextDouble()*2,0);
            velocity=new Vec3(-radial.z,.25,radial.x);
            int rgb=COLORS[law];
            dust=new DustParticleOptions(new Vector3f((rgb>>16)/255F,((rgb>>8)&255)/255F,(rgb&255)/255F),1.2F);
        }
        boolean tick(ServerLevel level) {
            if (++age>50 || !owner.isAlive() || !target.isAlive() || target.level()!=level || owner.level()!=level
                    || friendly(owner,target)) return true;
            Vec3 delta=target.getBoundingBox().getCenter().subtract(pos);
            velocity=velocity.lerp(delta.normalize().scale(1.55),.38);
            boolean arrives=delta.lengthSqr()<=2.56;
            Vec3 next=pos.add(arrives ? delta : velocity);
            if (level.clip(new ClipContext(pos,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner)).getType()!=HitResult.Type.MISS) return true;
            pos=next;
            level.sendParticles(dust,pos.x,pos.y,pos.z,3,.08,.08,.08,0);
            if (!arrives) return false;
            if (!OmniforgeLootEvents.boss(target) && !(target instanceof Player) && cast.firstWound(target.getUUID())
                    && owner.getRandom().nextDouble()<FINAL_EDICT_ERASE_CHANCE.get()
                    && OmniforgeLootEvents.exile(owner,target,true)) return true;
            hit(owner,target,law,true);
            return true;
        }
    }

    @SubscribeEvent public static void flights(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level)) return;
        var list = FLIGHTS.get(level);
        if (list != null) list.removeIf(b -> b.tick(level));
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload e) {
        if (e.getLevel() instanceof ServerLevel level) FLIGHTS.remove(level);
    }
}
