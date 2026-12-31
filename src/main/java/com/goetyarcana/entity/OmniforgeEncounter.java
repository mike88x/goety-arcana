package com.goetyarcana.entity;

import com.goetyarcana.arena.*;
import com.goetyarcana.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.damagesource.DamageSource;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;
import java.util.*;
import static com.goetyarcana.entity.OmniforgeAttack.*;

/** Stage-local objects. Only air is replaced, and cleanup verifies the original temporary block. */
final class OmniforgeEncounter {
    private final OmniforgeRevenantEntity boss;
    private final Map<BlockPos, Block> blocks = new HashMap<>();
    private final Set<BlockPos> tombs = new HashSet<>();
    private final Set<UUID> mobs = new HashSet<>();
    private final List<Mob> dolls = new ArrayList<>();
    private UUID leader, apostle, rime;
    private long nextHornTick;
    private int vizierSpawns;
    static final String OWNER = "goetyarcana.omniforge_owner";
    private static final String UNDEAD = "goetyarcana.omniforge_undead";
    private static final String CAPTAIN = "goetyarcana.omniforge_captain";
    private static final String[] DEAD = {
            "minecraft:zombie","minecraft:husk","minecraft:drowned","minecraft:skeleton","minecraft:stray",
            "minecraft:wither_skeleton","goety:hostile_zombie_vindicator","goety:hostile_zombie_mountaineer",
            "goety:hostile_skeleton_pillager","goety:wraith","goety:border_wraith","goety:muck_wraith",
            "goety:bone_spider","goety:haunt","goety:haunted_armor","goetyarcana:shriek_wraith","goetyarcana:shriek_lanternbearer"
    };
    private static final String[] RAID = {
            "minecraft:vindicator","goety:piker","goety:ripper","goety:crusher","goety:inquillager",
            "minecraft:ravager","minecraft:pillager","minecraft:evoker","minecraft:illusioner",
            "goety:conquillager","goety:storm_caster","goety:envioker","goety:heretic"
    };
    private boolean rolled;
    private long expires, consumedAt;
    // Persisted indices 0..3 belong to old fights. Keep them removable after an upgrade.
    private static final Block[] MATERIALS = {
            Blocks.AMETHYST_BLOCK, Blocks.TINTED_GLASS, Blocks.BLUE_ICE, Blocks.CRYING_OBSIDIAN,
            ModBlocks.OMNIFORGE_GEO_CORE.get(), ModBlocks.OMNIFORGE_GEO_WALL.get(),
            ModBlocks.OMNIFORGE_RIME_PILLAR.get(), ModBlocks.OMNIFORGE_SOUL_TOMB.get()
    };

    OmniforgeEncounter(OmniforgeRevenantEntity boss) { this.boss = boss; }
    private ServerLevel level() { return (ServerLevel)boss.level(); }
    boolean friendly(Entity entity) { return OmniforgeGuests.owns(boss, entity) || mobs.contains(entity.getUUID()) || dolls.contains(entity); }
    boolean guarded() { return leader != null && level().getEntity(leader) instanceof Mob m && m.isAlive(); }
    boolean canHorn() {
        if (boss.unleashed()) return livingAdds() < 40;
        return !guarded() && level().getGameTime() >= nextHornTick;
    }

    private boolean place(BlockPos pos, Block type) {
        if (!level().isEmptyBlock(pos) || !level().getEntities(boss, new AABB(pos), e -> e instanceof LivingEntity).isEmpty()
                || boss.getBoundingBox().intersects(new AABB(pos))) return false;
        if (!level().setBlock(pos, type.defaultBlockState(), Block.UPDATE_CLIENTS)) return false;
        blocks.put(pos, type);
        return true;
    }

    private void removeBlock(BlockPos pos) {
        Block type = blocks.remove(pos);
        if (type != null && level().getBlockState(pos).is(type)) level().removeBlock(pos,false);
    }

    private void clearBlocks() {
        for (var p : List.copyOf(blocks.keySet())) removeBlock(p);
        tombs.clear();
    }

    boolean breakCore(BlockPos pos) {
        Block type = blocks.get(pos);
        if (tombs.contains(pos)) {
            tombs.remove(pos);
            removeBlock(pos);
        } else if (type == ModBlocks.OMNIFORGE_GEO_CORE.get() || type == Blocks.AMETHYST_BLOCK) {
            clearBlocks();
            if (boss.empowered() && boss.phase() == 4) boss.weaken();
        }
        else return false;
        boss.playLawBreak();
        return true;
    }

    private void dismiss() {
        for (UUID id : mobs) if (level().getEntity(id) instanceof Mob m) {
            if (m instanceof RimecasterLichEntity lich) lich.clearMinions(level());
            m.discard();
        }
        boss.syncGuard(null, 0);
        rolled = false;
        nextHornTick = 0;
        vizierSpawns = 0;
        rime = null;
        mobs.clear();
        leader = apostle = null;
    }

    void clear() {
        clearDecoys();
        clearBlocks();
        dismiss();
    }

    void clearDecoys() {
        for (Mob doll : dolls) doll.discard();
        dolls.clear();
    }

    void decoys(Vec3 aim) {
        clearDecoys();
        for (int lane=-1;lane<=1;lane++) {
            Mob doll = EntityType.VINDICATOR.create(level());
            if (doll == null) continue;
            doll.setNoAi(true);
            doll.setNoGravity(true);
            doll.setInvulnerable(true);
            doll.setSilent(true);
            doll.noPhysics = true;
            doll.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_AXE));
            doll.getPersistentData().putBoolean(DreamArenaManager.TEMPORARY,true);
            doll.getPersistentData().putBoolean("goetyarcana.omniforge_doll",true);
            doll.moveTo(aim.x-13,aim.y,aim.z+lane*4,-90,0);
            doll.setYHeadRot(-90);
            if (level().addFreshEntity(doll)) dolls.add(doll);
        }
    }

    private void cover(OmniforgeAttack move, Vec3 aim) {
        clearBlocks();
        expires = level().getGameTime() + (move == RIME ? 200 : 145);
        BlockPos base = BlockPos.containing(aim);
        boolean swap = level().random.nextBoolean();
        for (int side : new int[]{-1,1}) {
            int span = boss.empowered() && move == CRYSTAL ? 6 : 4;
            for (int i=-span;i<=span;i++) {
                if (move == RIME && Math.abs(i)!=2 || move == CRYSTAL && i==side*2) continue;
                BlockPos foot = swap ? base.offset(side*3,0,i) : base.offset(i,0,side*3);
                for (int y=0;y<3;y++) place(foot.above(y), move == RIME ? ModBlocks.OMNIFORGE_RIME_PILLAR.get() :
                        i==0 && y==1 ? ModBlocks.OMNIFORGE_GEO_CORE.get() : ModBlocks.OMNIFORGE_GEO_WALL.get());
                if (move == PRISON && Math.abs(i)<3)
                    for (int y=0;y<3;y++) place(swap ? base.offset(i,y,side*3) : base.offset(side*3,y,i),ModBlocks.OMNIFORGE_GEO_WALL.get());
            }
        }
    }

    boolean covered(OmniforgeAttack move, LivingEntity target) {
        if (blocks.isEmpty() || move != EMBERS && move != FIRESTORM && move != BRIARS) return false;
        return level().clip(new ClipContext(boss.getEyePosition(),target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,boss)).getType() == HitResult.Type.BLOCK;
    }

    private Mob spawn(EntityType<?> type, Vec3 at, LivingEntity target) {
        return spawn(type, at, target, false);
    }

    private Mob spawn(EntityType<?> type, Vec3 at, LivingEntity target, boolean undead) {
        if (type == null || type == EntityType.PIG || !(type.create(level()) instanceof Mob m)) return null;
        if (undead && (!(m instanceof Enemy) || m.getMobType() != MobType.UNDEAD || m.getMaxHealth() > 80)) return null;
        m.setPos(at);
        for (int i=0;i<4 && !level().noCollision(m);i++) m.setPos(m.position().add(0,1,0));
        if (!level().noCollision(m)) return null;
        m.finalizeSpawn(level(),level().getCurrentDifficultyAt(m.blockPosition()),MobSpawnType.MOB_SUMMONED,null,null);
        if (undead) {
            m.getPersistentData().putBoolean(UNDEAD, true);
            if (m instanceof Zombie zombie) configureZombie(zombie);
        }
        m.getPersistentData().putUUID(OWNER, boss.getUUID());
        m.setPersistenceRequired();
        if (m instanceof PatrollingMonster patrol) patrol.setPatrolLeader(false);
        if (m.getItemBySlot(EquipmentSlot.HEAD).is(Items.WHITE_BANNER)) m.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        if (m instanceof Raider r) { r.setPatrolLeader(false); r.setCanJoinRaid(false); }
        for (EquipmentSlot slot : EquipmentSlot.values()) m.setDropChance(slot,0);
        m.getPersistentData().putBoolean(DreamArenaManager.TEMPORARY,true);
        m.setTarget(target);
        if (!level().addFreshEntity(m)) return null;
        mobs.add(m.getUUID());
        return m;
    }

    private Mob live(UUID id) {
        return id != null && level().getEntity(id) instanceof Mob m && m.isAlive()
                && !(m instanceof RimecasterLichEntity lich && lich.isDying()) ? m : null;
    }

    private long count(String tag) {
        return mobs.stream().map(this::live).filter(m -> m != null && m.getPersistentData().getBoolean(tag)).count();
    }

    private int livingAdds() {
        int count = 0;
        for (UUID id : mobs) {
            Mob mob = live(id);
            if (mob != null && !mob.getPersistentData().getBoolean(UNDEAD)) count++;
        }
        return count;
    }

    boolean canHarvest() { return !tombs.isEmpty() || count(UNDEAD) > 0; }

    private void configureZombie(Zombie z) {
        var hp = z.getAttribute(Attributes.MAX_HEALTH);
        var aid = z.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (aid == null || hp == null) return;
        // finalizeSpawn can independently roll a vanilla leader. Re-roll under the encounter cap.
        for (var attribute : List.of(hp, aid))
            for (var mod : List.copyOf(attribute.getModifiers()))
                if ("Leader zombie bonus".equals(mod.getName())) attribute.removeModifier(mod);
        z.setHealth(z.getMaxHealth());
        if (!boss.empowered() || count(CAPTAIN) >= OmniforgeConfig.EMPOWERED_ZOMBIE_LEADER_CAP.get()
                || level().random.nextDouble() >= OmniforgeConfig.EMPOWERED_ZOMBIE_LEADER_CHANCE.get()) return;
        aid.addPermanentModifier(new AttributeModifier("Leader zombie bonus", .5 + level().random.nextDouble()*.25, AttributeModifier.Operation.ADDITION));
        hp.addPermanentModifier(new AttributeModifier("Leader zombie bonus", 1 + level().random.nextDouble()*3, AttributeModifier.Operation.MULTIPLY_TOTAL));
        z.setHealth(z.getMaxHealth());
        z.setCanBreakDoors(true);
        z.getPersistentData().putBoolean(CAPTAIN, true);
    }

    private static EntityType<?> type(String name) {
        return ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(name));
    }

    void undead(Vec3 at, LivingEntity target) {
        if (count(UNDEAD) >= OmniforgeConfig.UNDEAD_TOTAL_CAP.get()) return;
        int first = level().random.nextInt(DEAD.length);
        for (int i=0;i<DEAD.length;i++)
            if (spawn(type(DEAD[(first+i)%DEAD.length]), at, target, true) != null) return;
    }

    private void clearUndead() {
        mobs.removeIf(id -> {
            if (!(level().getEntity(id) instanceof Mob m) || !m.getPersistentData().getBoolean(UNDEAD)) return false;
            m.discard();
            return true;
        });
    }

    private static void setGuestHealth(Mob mob, double health) {
        var hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(health);
        mob.setHealth(mob.getMaxHealth());
    }

    private Mob cameo(String id, Vec3 pos, LivingEntity target) {
        Mob mob = spawn(ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("goety",id)),pos,target);
        if (mob == null) return null;
        try {
            if (id.equals("vizier")) {
                if (boss.unleashed()) mob.setHealth(mob.getMaxHealth());
                else setGuestHealth(mob, OmniforgeConfig.EMPOWERED_VIZIER_HEALTH.get());
            } else {
                var cls = mob.getClass();
                cls.getMethod("setSecondPhase",boolean.class).invoke(mob,true);
                cls.getMethod("setTitleNumber",Integer.class).invoke(mob,11);
                cls.getMethod("setMonolithPower",boolean.class).invoke(mob,true);
                var effect = cls.getMethod("TitleEffect",Integer.class);
                for (int i=0;i<12;i++) effect.invoke(mob,i);
                if (boss.unleashed()) mob.setHealth(mob.getMaxHealth());
                else setGuestHealth(mob, OmniforgeConfig.EMPOWERED_APOSTLE_HEALTH.get());
            }
            return mob;
        } catch (ReflectiveOperationException | RuntimeException incompatible) {
            mob.discard();
            mobs.remove(mob.getUUID());
            return null;
        }
    }

    private void squad(Vec3 aim, ServerPlayer target) {
        if (!canHorn()) return;
        boss.playSound(ModSounds.OMNIFORGE_SIGIL_INVOKE.get(), 1, 1);
        int count = 4 + level().random.nextInt(2);
        boolean ravager = false;
        if (boss.unleashed()) {
            count = Math.min(count, Math.max(0, 40 - livingAdds()));
            if (count <= 0) return;
            for (UUID id : mobs) {
                Mob mob = live(id);
                if (mob != null && !mob.getPersistentData().getBoolean(UNDEAD)
                        && mob.getType() == EntityType.RAVAGER) {
                    ravager = true;
                    break;
                }
            }
        } else {
            for (UUID id : List.copyOf(mobs)) {
                Mob mob = live(id);
                if (mob == null || mob.getPersistentData().getBoolean(UNDEAD)) continue;
                mob.discard();
                mobs.remove(id);
            }
        }
        for (int i=0; i<count; i++) {
            Vec3 at = aim.add(12,0,i*2-4);
            Mob m = null;
            if (i == 0 && boss.phase() == 3) {
                double chance = boss.empowered() ? OmniforgeConfig.EMPOWERED_VIZIER_CHANCE.get() : .08;
                boolean belowCap = boss.unleashed() || !boss.empowered()
                        || vizierSpawns < OmniforgeConfig.EMPOWERED_VIZIER_PHASE_CAP.get();
                if (belowCap && OmniforgeConfig.VIZIER.get() && level().random.nextDouble() < chance) {
                    m = cameo("vizier",at,target);
                    if (m != null) vizierSpawns++;
                }
                if (m == null) m = spawn(type("goety:minister"),at,target);
                if (m == null) {
                    String elite = switch (level().random.nextInt(3)) {
                        case 0 -> "goety:crusher";
                        case 1 -> "minecraft:evoker";
                        default -> "minecraft:illusioner";
                    };
                    m = spawn(type(elite),at,target);
                }
            }
            if (m == null) {
                var pick = type(RAID[level().random.nextInt(RAID.length)]);
                if (!ravager || pick != EntityType.RAVAGER) m = spawn(pick,at,target);
                if (m == null) m = spawn(EntityType.VINDICATOR,at,target);
            }
            if (m == null) continue;
            if (boss.unleashed()) m.setHealth(m.getMaxHealth());
            ravager |= m.getType() == EntityType.RAVAGER;
            if (i == 0) {
                leader = m.getUUID();
                if (boss.empowered() && boss.phase() == 3 && !vizierAlive() && !boss.unleashed()) {
                    m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(OmniforgeConfig.EMPOWERED_LEADER_HEALTH.get());
                    m.setHealth(m.getMaxHealth());
                }
                m.setCustomNameVisible(false);
            }
        }
        syncGuard();
    }

    boolean vizierAlive() {
        if (guarded() && live(leader).getType() == type("goety:vizier")) return true;
        for (UUID id : mobs) {
            Mob mob = live(id);
            if (mob != null && mob.getType() == type("goety:vizier")) return true;
        }
        return false;
    }
    boolean fire() { return boss.empowered() && live(apostle) != null && OmniforgeConfig.APOSTLE_HELLFIRE_CONVERSION.get(); }
    float frost() { return boss.empowered() && live(rime) != null ? OmniforgeConfig.RIMECASTER_FROST_DAMAGE_MULT.get().floatValue() : 1F; }

    boolean absorb(DamageSource source, float amount) {
        Mob guest = live(apostle);
        if (guest == null) return false;
        float before = guest.getHealth();
        guest.hurt(source, amount);
        if (guest.isAlive() && guest.getHealth() >= before && guest.invulnerableTime <= 0) {
            guest.setHealth(Math.max(0, before - Math.min(2, amount * .1F)));
            guest.invulnerableTime = 10;
            if (guest.getHealth() <= 0) guest.die(source);
        }
        return true;
    }

    private void syncGuard() {
        Mob guard = boss.phase() == 3 ? live(leader) : boss.phase() == 5 && boss.empowered() ? live(apostle) : null;
        if (guard != null) {
            Vec3 delta = guard.position().subtract(boss.center());
            if (delta.horizontalDistance() > boss.radius() || delta.y < -6 || delta.y > 18) {
                Vec3 at = boss.center().add(6, 1, 0);
                for (int i=0;i<5;i++,at=at.add(0,1,0))
                    if (level().noCollision(guard, guard.getBoundingBox().move(at.subtract(guard.position())))) {
                        guard.teleportTo(at.x, at.y, at.z);
                        guard.setDeltaMovement(Vec3.ZERO);
                        break;
                    }
            }
        }
        boss.syncGuard(guard, boss.phase() == 5 ? 3 : boss.empowered() && vizierAlive() ? 2 : 1);
    }

    boolean cast(OmniforgeAttack move, Vec3 aim, ServerPlayer target) {
        switch (move) {
            case TOMBS -> {
                clearBlocks();
                clearUndead();
                expires = level().getGameTime()+300;
                for (var zone : move.zones(aim)) {
                    BlockPos pos = BlockPos.containing(zone.center());
                    if (place(pos,ModBlocks.OMNIFORGE_SOUL_TOMB.get())) {
                        tombs.add(pos);
                        undead(zone.center().add(0,1,0),target);
                    }
                }
            }
            case HARVEST -> {
                boolean empty = count(UNDEAD) == 0;
                clearBlocks();
                clearUndead();
                if (empty) { boss.backlash(); return false; }
            }
            case HORN -> squad(aim,target);
            case CRYSTAL, PRISON, RIME -> cover(move,aim);
            default -> {}
        }
        return true;
    }

    void tick(List<ServerPlayer> players) {
        long now = level().getGameTime();
        if (leader != null && !guarded()) {
            leader = null;
            nextHornTick = now + 400L;
        }
        if (now >= expires && !blocks.isEmpty()) clearBlocks();
        if (now % 50 == 0) {
            mobs.removeIf(id -> level().getEntity(id) instanceof Mob mob && !mob.isAlive());
            for (var tomb : tombs)
                undead(Vec3.atBottomCenterOf(tomb.above()),players.get(0));
        }
        if (boss.phase()==5 && !rolled) {
            rolled = true;
            if (boss.empowered() && level().random.nextDouble() < OmniforgeConfig.EMPOWERED_RIMECASTER_CHANCE.get()) {
                Mob lich = spawn(ModEntities.RIMECASTER_LICH.get(), boss.center().add(10,0,0), players.get(0));
                if (lich != null) {
                    if (boss.unleashed()) lich.setHealth(lich.getMaxHealth());
                    else setGuestHealth(lich, OmniforgeConfig.EMPOWERED_RIMECASTER_HEALTH.get());
                    rime = lich.getUUID();
                }
            }
            double chance = boss.empowered() ? OmniforgeConfig.EMPOWERED_APOSTLE_CHANCE.get() : .015;
            if (OmniforgeConfig.APOSTLE.get() && level().random.nextDouble() < chance) {
                Mob guest = cameo("apostle",boss.center().add(-10,4,0),boss.empowered() ? players.get(0) : boss);
                if (guest != null) {
                    apostle = guest.getUUID();
                    consumedAt = now+900;
                    for (var p : players) p.connection.send(new ClientboundSetTitleTextPacket(
                            Component.translatable("omniforge.goetyarcana.apostle").withStyle(ChatFormatting.DARK_RED)));
                }
            }
        }
        syncGuard();
        if (boss.empowered()) {
            Mob guest = live(apostle);
            if (guest != null && (!(guest.getTarget() instanceof ServerPlayer p) || !players.contains(p)))
                guest.setTarget(players.get(0));
            return;
        }
        if (apostle != null && level().getEntity(apostle) instanceof Mob guest) {
            if (now >= consumedAt || guest.getHealth() <= guest.getMaxHealth()*.7F) {
                for (int i=0;i<40;i++) {
                    Vec3 point = guest.getEyePosition().lerp(boss.getEyePosition(), i/40.);
                    level().sendParticles(new DustParticleOptions(new Vector3f(1,.6F,i%2==0?.05F:1),1.6F),
                            point.x,point.y,point.z,3,.12,.12,.12,0);
                }
                guest.discard();
                mobs.remove(apostle);
                apostle = null;
                boss.trophy("devoured");
                boss.stagger(120);
            } else if (now % 40 == 0) {
                guest.setTarget(boss);
                guest.hurt(boss.damageSources().mobAttack(boss),3);
                Vec3 d = guest.getEyePosition().subtract(boss.getEyePosition());
                for (int i=0;i<20;i++) particle(ParticleTypes.WITCH,boss.getEyePosition().add(d.scale(i*.05)));
            }
        }
    }

    private void particle(ParticleOptions particle, Vec3 pos) {
        level().sendParticles(particle,pos.x,pos.y,pos.z,1,0,0,0,0);
    }

    void field(OmniforgeAttack move, Vec3 aim, int frame, List<Zone> zones, List<ServerPlayer> players) {
        Vec3 eye = zones.get(0).center();
        if (move == DECOY) for (Mob doll : dolls)
            doll.setPos(aim.x+frame*.45,aim.y,doll.getZ());
        if (frame%2 == 0) {
            switch (move) {
                case WAVE -> {
                    for (var zone : zones) {
                        Vec3 c = zone.center();
                        level().sendParticles(ParticleTypes.SPLASH,c.x,c.y+3,c.z,10,.65,1.6,.2,0);
                    }
                    for (int h=0;h<=6;h++) for (int x : new int[]{2,6})
                        particle(ParticleTypes.END_ROD,eye.add(28+x,h,0));
                }
                case FIRESTORM, GALE, VORTEX -> {
                    for (int h=0;h<28;h++) {
                        double a = frame*.35+h*.45;
                        double r = move == VORTEX ? 5 : 1+h*.08;
                        particle(move==FIRESTORM ? ParticleTypes.FLAME : move==GALE ? ParticleTypes.CLOUD : ParticleTypes.PORTAL,
                                eye.add(Math.cos(a)*r,h*.2,Math.sin(a)*r));
                    }
                }
                case DECOY -> {
                    for (int i=-1;i<=1;i++) {
                        Vec3 at = aim.add(frame*.45,1,i*4);
                        level().sendParticles(i==0 ? ParticleTypes.CRIT : ParticleTypes.WITCH,at.x,at.y,at.z,22,.3,.8,.3,.03);
                    }
                }
                case GRID -> {
                    for (int i=-10;i<=10;i++) {
                        particle(ParticleTypes.ELECTRIC_SPARK,aim.add(i,1,0));
                        for (int x : new int[]{-10,10}) particle(ParticleTypes.ELECTRIC_SPARK,aim.add(x,(i+10)*.25,0));
                    }
                }
                case EMBERS -> {
                    for (var z : zones) particle(ParticleTypes.FLAME,z.center().add(0,-frame*.5,0));
                }
                case THUNDER, GATES -> {
                    for (Zone zone : zones) for (int h=0;h<10;h++)
                        particle(move==GATES ? ParticleTypes.PORTAL : ParticleTypes.ELECTRIC_SPARK,
                                zone.center().add(0,h*.45,0));
                }
                case JUDGMENT, EYE, CONFLUENCE -> {
                    for (int i=0;i<40;i++) {
                        double a=i*Math.PI/20;
                        double r = move==JUDGMENT && i%2==0 ? 1.7 : zones.get(0).inner();
                        particle(ParticleTypes.END_ROD,eye.add(Math.cos(a)*r,.35,Math.sin(a)*r));
                    }
                }
                default -> {}
            }
        }
        boolean wave = boss.empowered() && move == WAVE && frame >= 0;
        if ((wave || move == VORTEX || move == GALE) && !DreamArenaSession.get(level()).devGod()) {
            for (var p : players) {
                if (DreamArenaManager.protectedNow(p)) continue;
                Vec3 focus = wave ? aim : eye;
                if (move == GALE && zones.size() == 2 && p.distanceToSqr(zones.get(1).center()) < p.distanceToSqr(eye))
                    focus = zones.get(1).center();
                Vec3 d = p.position().subtract(focus).multiply(1,0,1);
                if (d.length()> (move==GALE ? 9 : 24)) continue;
                p.setDeltaMovement(p.getDeltaMovement().add(d.normalize().scale(wave ? -.025 : move==GALE ? .16 : -.09)));
                p.hurtMarked = true;
            }
        }
    }

    void save(CompoundTag tag) {
        ListTag list = new ListTag();
        blocks.forEach((pos,block) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos",pos.asLong());
            entry.putInt("Material",Arrays.asList(MATERIALS).indexOf(block));
            list.add(entry);
        });
        tag.put("Cover",list);
        tag.putLong("Expires",expires);
        ListTag ids = new ListTag();
        for (UUID id : mobs) ids.add(NbtUtils.createUUID(id));
        tag.put("Adds",ids);
        if (leader != null) tag.putUUID("Leader",leader);
        tag.putLong("NextHornTick", nextHornTick);
        tag.putInt("VizierSpawns", vizierSpawns);
        if (apostle != null) tag.putUUID("Apostle",apostle);
        if (rime != null) tag.putUUID("Rime",rime);
        tag.putBoolean("Rolled",rolled);
        tag.putLong("ConsumedAt",consumedAt);
    }

    void load(CompoundTag tag) {
        for (Tag value : tag.getList("Cover",Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag)value;
            int i = entry.getInt("Material");
            if (i < 0 || i >= MATERIALS.length) continue;
            BlockPos pos = BlockPos.of(entry.getLong("Pos"));
            blocks.put(pos,MATERIALS[i]);
            if (MATERIALS[i] == Blocks.CRYING_OBSIDIAN || MATERIALS[i] == ModBlocks.OMNIFORGE_SOUL_TOMB.get()) tombs.add(pos);
        }
        expires = tag.getLong("Expires");
        for (Tag id : tag.getList("Adds",Tag.TAG_INT_ARRAY)) mobs.add(NbtUtils.loadUUID(id));
        if (tag.hasUUID("Leader")) leader = tag.getUUID("Leader");
        nextHornTick = tag.getLong("NextHornTick");
        vizierSpawns = tag.getInt("VizierSpawns");
        if (tag.hasUUID("Apostle")) apostle = tag.getUUID("Apostle");
        if (tag.hasUUID("Rime")) rime = tag.getUUID("Rime");
        rolled = tag.getBoolean("Rolled");
        consumedAt = tag.getLong("ConsumedAt");
    }
}
