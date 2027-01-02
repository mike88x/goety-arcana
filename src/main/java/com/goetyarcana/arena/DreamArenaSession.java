package com.goetyarcana.arena;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class DreamArenaSession extends SavedData {
    private static final boolean DEV_BUILD = DreamArenaSession.class.getResource("/com/goetyarcana/dev/DevBootstrap.class") != null;
    private Boolean devGod;

    public boolean devGod() { return devGod == null ? DEV_BUILD : devGod; }
    public void setDevGod(boolean enabled) { devGod = enabled; setDirty(); }
    public record ReturnPoint(ResourceLocation dimension, Vec3 position, float yaw, float pitch) {
        static ReturnPoint of(ServerPlayer player) {
            return new ReturnPoint(player.level().dimension().location(), player.position(),
                    player.getYRot(), player.getXRot());
        }
    }

    public static final class Instance {
        String activeStageId = "";
        final Set<String> placedStages = new HashSet<>();
        long transitionUntil;
        final Set<UUID> bosses = new HashSet<>();
        private int empoweredPhase, empoweredUses;
        public int empoweredStart() {
            return empoweredUses > 0 && (empoweredPhase == 4 || empoweredPhase == 7) ? empoweredPhase : 1;
        }
        private int checkpointPhase, checkpointUsesLeft;
        public int checkpointPhase() { return checkpointPhase; }
        public int checkpointUsesLeft() { return checkpointUsesLeft; }
        public boolean canResume() {
            return (checkpointPhase == 4 || checkpointPhase == 7) && checkpointUsesLeft > 0;
        }

        public DreamArenaStageDef stage() { return DreamArenaStageRegistry.get(activeStageId); }
        public int transitionTicks(long now) { return (int) Math.max(0, transitionUntil - now); }
        public boolean fighting() { return !bosses.isEmpty(); }
    }

    final Map<UUID, ReturnPoint> returns = new HashMap<>();
    final Map<UUID, Integer> players = new HashMap<>();
    final Map<Integer, Instance> instances = new HashMap<>();

    public static DreamArenaSession get(ServerLevel arena) {
        return arena.getDataStorage().computeIfAbsent(DreamArenaSession::load, DreamArenaSession::new,
                "goetyarcana_dream_arena");
    }

    public int instanceOf(UUID player) { return players.getOrDefault(player, -1); }
    public Instance instance(int index) { return instances.get(index); }

    // Preserve a locked sentence across logout, and allow a banish/admin stop to
    // revoke it for offline players without editing their player data.
    private final Map<UUID, UUID> verdicts = new HashMap<>();

    public void lockVerdict(UUID player, UUID boss) {
        verdicts.put(player, boss);
        setDirty();
    }

    public boolean hasVerdict(UUID player, UUID boss) {
        return boss.equals(verdicts.get(player));
    }

    public void finishVerdict(UUID player, UUID boss) {
        if (verdicts.remove(player, boss)) setDirty();
    }

    public Set<UUID> cancelVerdicts(UUID boss) {
        Set<UUID> ids = new HashSet<>();
        verdicts.forEach((id, owner) -> { if (owner.equals(boss)) ids.add(id); });
        if (verdicts.keySet().removeAll(ids)) setDirty();
        return ids;
    }

    private boolean empoweredUnlocked;
    private final Map<UUID, Integer> normalLootMask = new HashMap<>();

    public boolean hasBanished(UUID player) { return normalLootMask.containsKey(player); }

    public int rollNormalLoot(UUID id, net.minecraft.util.RandomSource random) {
        int mask = normalLootMask.getOrDefault(id, 0);
        int pool = mask == 15 ? 15 : 15 & ~mask;
        int skip = random.nextInt(Integer.bitCount(pool));
        while (skip-- > 0) pool &= pool - 1;
        int bit = Integer.lowestOneBit(pool);
        if ((mask & bit) == 0) {
            normalLootMask.put(id, mask | bit);
            setDirty();
        }
        return Integer.numberOfTrailingZeros(bit);
    }
    public boolean empoweredUnlocked() { return empoweredUnlocked; }
    public boolean unlockEmpowered() {
        if (empoweredUnlocked) return false;
        empoweredUnlocked = true;
        setDirty();
        return true;
    }

    public void empoweredCheckpoint(int index, int phase) {
        Instance slot = instance(index);
        if (phase != 0 && (phase <= slot.empoweredPhase || phase != 4 && phase != 7)) return;
        slot.empoweredPhase = phase;
        slot.empoweredUses = phase == 0 ? 0 : 3;
        setDirty();
    }

    public void consumeEmpowered(int index) {
        Instance slot = instance(index);
        if (slot.empoweredStart() == 1) throw new IllegalStateException("No empowered checkpoint");
        slot.empoweredUses--;
        setDirty();
    }

    public void checkpoint(int index, int phase) {
        Instance slot = instance(index);
        if (phase != 0 && (phase <= slot.checkpointPhase || phase != 4 && phase != 7)) return;
        slot.checkpointPhase = phase;
        slot.checkpointUsesLeft = phase == 0 ? 0 : 3;
        setDirty();
    }

    public void consumeCheckpoint(int index) {
        Instance slot = instance(index);
        if (!slot.canResume()) throw new IllegalStateException("No arena checkpoint");
        slot.checkpointUsesLeft--;
        setDirty();
    }

    // The encounter owns this association, including removal when a fight ends.
    public void setBoss(int index, UUID boss, boolean active) {
        Instance slot = instances.get(index);
        if (slot != null && (active ? slot.bosses.add(boss) : slot.bosses.remove(boss))) setDirty();
    }

    public void removeBoss(UUID id) {
        for (Instance slot : instances.values()) if (slot.bosses.remove(id)) setDirty();
    }

    public void forget(UUID id) {
        players.remove(id);
        returns.remove(id);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag root) {
        CompoundTag locks = new CompoundTag();
        verdicts.forEach((player, boss) -> locks.putUUID(player.toString(), boss));
        root.put("Verdicts", locks);
        root.putBoolean("EmpoweredUnlocked", empoweredUnlocked);
        CompoundTag masks = new CompoundTag();
        normalLootMask.forEach((id, mask) -> masks.putInt(id.toString(), mask));
        root.put("NormalLootMask", masks);
        if (devGod != null) root.putBoolean("DevGod", devGod);
        ListTag members = new ListTag();
        players.forEach((id, index) -> {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Player", id);
            tag.putInt("Instance", index);
            ReturnPoint point = returns.get(id);
            if (point != null) {
                tag.putString("ReturnDim", point.dimension.toString());
                tag.putDouble("X", point.position.x);
                tag.putDouble("Y", point.position.y);
                tag.putDouble("Z", point.position.z);
                tag.putFloat("Yaw", point.yaw);
                tag.putFloat("Pitch", point.pitch);
            }
            members.add(tag);
        });
        root.put("Players", members);
        ListTag slots = new ListTag();
        instances.forEach((index, slot) -> {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Instance", index);
            tag.putString("Stage", slot.activeStageId);
            tag.putInt("EmpoweredPhase", slot.empoweredPhase);
            tag.putInt("EmpoweredUses", slot.empoweredUses);
            tag.putInt("CheckpointPhase", slot.checkpointPhase);
            tag.putInt("CheckpointUsesLeft", slot.checkpointUsesLeft);
            tag.putLong("TransitionUntil", slot.transitionUntil);
            CompoundTag placed = new CompoundTag();
            slot.placedStages.forEach(id -> placed.putBoolean(id, true));
            tag.put("Placed", placed);
            ListTag bosses = new ListTag();
            slot.bosses.forEach(id -> bosses.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
            tag.put("Bosses", bosses);
            slots.add(tag);
        });
        root.put("Instances", slots);
        return root;
    }

    public static DreamArenaSession load(CompoundTag root) {
        var data = new DreamArenaSession();
        CompoundTag locks = root.getCompound("Verdicts");
        for (String key : locks.getAllKeys()) {
            if (!locks.hasUUID(key)) continue;
            try { data.verdicts.put(UUID.fromString(key), locks.getUUID(key)); }
            catch (IllegalArgumentException ignored) { /* Skip malformed player keys. */ }
        }
        data.empoweredUnlocked = root.getBoolean("EmpoweredUnlocked");
        CompoundTag masks = root.getCompound("NormalLootMask");
        for (String id : masks.getAllKeys()) {
            try { data.normalLootMask.put(UUID.fromString(id), masks.getInt(id) & 15); }
            catch (IllegalArgumentException ignored) { /* Skip malformed player keys. */ }
        }
        if (root.contains("DevGod")) data.devGod = root.getBoolean("DevGod");
        for (Tag entry : root.getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag tag = (CompoundTag) entry;
            UUID id = tag.getUUID("Player");
            data.players.put(id, tag.getInt("Instance"));
            var dim = ResourceLocation.tryParse(tag.getString("ReturnDim"));
            if (dim != null && tag.contains("ReturnDim") && tag.contains("X") && tag.contains("Y") && tag.contains("Z"))
                data.returns.put(id, new ReturnPoint(dim, new Vec3(tag.getDouble("X"), tag.getDouble("Y"),
                        tag.getDouble("Z")), tag.getFloat("Yaw"), tag.getFloat("Pitch")));
        }
        for (Tag entry : root.getList("Instances", Tag.TAG_COMPOUND)) {
            CompoundTag tag = (CompoundTag) entry;
            Instance slot = new Instance();
            slot.activeStageId = tag.getString("Stage");
            slot.empoweredPhase = tag.getInt("EmpoweredPhase");
            slot.empoweredUses = Math.min(3, Math.max(0, tag.getInt("EmpoweredUses")));
            slot.checkpointPhase = tag.getInt("CheckpointPhase");
            slot.checkpointUsesLeft = Math.min(3, Math.max(0, tag.getInt("CheckpointUsesLeft")));
            slot.transitionUntil = tag.getLong("TransitionUntil");
            slot.placedStages.addAll(tag.getCompound("Placed").getAllKeys());
            for (Tag boss : tag.getList("Bosses", Tag.TAG_INT_ARRAY)) slot.bosses.add(net.minecraft.nbt.NbtUtils.loadUUID(boss));
            data.instances.put(tag.getInt("Instance"), slot);
        }
        return data;
    }
}
