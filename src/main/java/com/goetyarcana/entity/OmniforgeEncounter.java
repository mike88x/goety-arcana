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
    private UUID leader, apostle;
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
    boolean friendly(Entity entity) { return mobs.contains(entity.getUUID()) || dolls.contains(entity); }
    boolean guarded() { return leader != null && level().getEntity(leader) instanceof Mob m && m.isAlive(); }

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
        } else if (type == ModBlocks.OMNIFORGE_GEO_CORE.get() || type == Blocks.AMETHYST_BLOCK) clearBlocks();
        else return false;
        boss.playLawBreak();
        return true;
    }

    private void dismiss() {
        for (UUID id : mobs) if (level().getEntity(id) instanceof Mob m) m.discard();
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
            for (int i=-4;i<=4;i++) {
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
        if (type == null || type == EntityType.PIG || !(type.create(level()) instanceof Mob m)) return null;
        m.setPos(at);
        for (int i=0;i<4 && !level().noCollision(m);i++) m.setPos(m.position().add(0,1,0));
        if (!level().noCollision(m)) return null;
        m.finalizeSpawn(level(),level().getCurrentDifficultyAt(m.blockPosition()),MobSpawnType.MOB_SUMMONED,null,null);
        if (m instanceof Raider r) { r.setPatrolLeader(false); r.setCanJoinRaid(false); }
        for (EquipmentSlot slot : EquipmentSlot.values()) m.setDropChance(slot,0);
        m.getPersistentData().putBoolean(DreamArenaManager.TEMPORARY,true);
        m.setTarget(target);
        if (!level().addFreshEntity(m)) return null;
        mobs.add(m.getUUID());
        return m;
    }

    private static void hideBar(Mob mob) throws ReflectiveOperationException {
        var field = mob.getClass().getDeclaredField("bossInfo");
        field.setAccessible(true);
        ((ServerBossEvent)field.get(mob)).setVisible(false);
    }

    private Mob cameo(String id, Vec3 pos, LivingEntity target) {
        Mob mob = spawn(ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("goety",id)),pos,target);
        if (mob == null) return null;
        try {
            hideBar(mob);
            if (id.equals("vizier")) {
                mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(150);
                mob.setHealth(150);
            } else {
                var cls = mob.getClass();
                cls.getMethod("setSecondPhase",boolean.class).invoke(mob,true);
                cls.getMethod("setTitleNumber",Integer.class).invoke(mob,11);
                cls.getMethod("setMonolithPower",boolean.class).invoke(mob,true);
                var effect = cls.getMethod("TitleEffect",Integer.class);
                for (int i=0;i<12;i++) effect.invoke(mob,i);
                mob.setHealth(mob.getMaxHealth());
            }
            return mob;
        } catch (ReflectiveOperationException | RuntimeException incompatible) {
            mob.discard();
            mobs.remove(mob.getUUID());
            return null;
        }
    }

    private void squad(Vec3 aim, ServerPlayer target) {
        boss.playSound(ModSounds.OMNIFORGE_SIGIL_INVOKE.get(), 1, 1);
        // Slot zero is the leader. Only a fresh squad can roll the Vizier.
        int occupied = 0;
        if (guarded()) {
            occupied = 1;
            for (UUID id : mobs) {
                if (id.equals(leader) || !(level().getEntity(id) instanceof Mob mob) || !mob.isAlive()) continue;
                if (mob.getType() == EntityType.VINDICATOR || mob.getType() == EntityType.PILLAGER) occupied++;
            }
        } else {
            dismiss();
        }
        int count = 4 + level().random.nextInt(2);
        for (int i=occupied;i<count;i++) {
            Vec3 at = aim.add(12,0,i*2-4);
            Mob m = i==0 && boss.phase()==3 && OmniforgeConfig.VIZIER.get() && level().random.nextFloat()<.08F
                    ? cameo("vizier",at,target) : null;
            boolean phantom = m != null;
            if (m == null) m = spawn(i%2==0 ? EntityType.VINDICATOR : EntityType.PILLAGER,at,target);
            if (i == 0 && m != null) {
                leader = m.getUUID();
                m.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.PURPLE_BANNER));
                m.setCustomName(Component.translatable(phantom ? "omniforge.goetyarcana.vizier" : "omniforge.goetyarcana.leader")
                        .withStyle(phantom ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD));
                m.setCustomNameVisible(true);
            }
        }
    }

    boolean cast(OmniforgeAttack move, Vec3 aim, ServerPlayer target) {
        switch (move) {
            case TOMBS -> {
                clear();
                expires = level().getGameTime()+300;
                for (var zone : move.zones(aim)) {
                    BlockPos pos = BlockPos.containing(zone.center());
                    if (place(pos,ModBlocks.OMNIFORGE_SOUL_TOMB.get())) {
                        tombs.add(pos);
                        spawn(EntityType.ZOMBIE,zone.center().add(0,1,0),target);
                    }
                }
            }
            case HARVEST -> {
                boolean empty = mobs.stream().noneMatch(id -> level().getEntity(id) instanceof Mob m && m.isAlive());
                clear();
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
        if (now >= expires && !blocks.isEmpty()) clearBlocks();
        if (now % 50 == 0) {
            mobs.removeIf(id -> level().getEntity(id) instanceof Mob mob && !mob.isAlive());
            for (var tomb : tombs) if (mobs.size()<10)
                spawn(EntityType.ZOMBIE,Vec3.atBottomCenterOf(tomb.above()),players.get(0));
        }
        if (boss.phase()==5 && !rolled) {
            rolled = true;
            if (OmniforgeConfig.APOSTLE.get() && level().random.nextFloat()<.015F) {
                Mob guest = cameo("apostle",boss.center().add(-10,4,0),boss);
                if (guest != null) {
                    apostle = guest.getUUID();
                    consumedAt = now+900;
                    for (var p : players) p.connection.send(new ClientboundSetTitleTextPacket(
                            Component.translatable("omniforge.goetyarcana.apostle").withStyle(ChatFormatting.DARK_RED)));
                }
            }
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
        if ((move == VORTEX || move == GALE) && !DreamArenaSession.get(level()).devGod()) {
            for (var p : players) {
                if (DreamArenaManager.protectedNow(p)) continue;
                Vec3 d = p.position().subtract(eye).multiply(1,0,1);
                if (d.length()> (move==GALE ? 9 : 24)) continue;
                p.setDeltaMovement(p.getDeltaMovement().add(d.normalize().scale(move==GALE ? .16 : -.09)));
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
        if (apostle != null) tag.putUUID("Apostle",apostle);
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
        if (tag.hasUUID("Apostle")) apostle = tag.getUUID("Apostle");
        rolled = tag.getBoolean("Rolled");
        consumedAt = tag.getLong("ConsumedAt");
    }
}
