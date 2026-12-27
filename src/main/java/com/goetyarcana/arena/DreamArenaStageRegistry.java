package com.goetyarcana.arena;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

public final class DreamArenaStageRegistry {
    public static final int ARENA_BASE_Y = 64;
    public static final int SLOT_STRIDE = 512;
    // Entries are append-only. Their order is the persistent X coordinate.
    private static final Map<String, DreamArenaStageDef> STAGES = new LinkedHashMap<>();
    static {
        register("pale_moon", 45, 28, 45, 6, 18.5, "PALE_MOON");
        register("frost_inferno", 65, 34, 65, 8, 28.0, "FROST_INFERNO");
        register("necropolis_crypt",     65, 34, 65, 8, 28.0, "NECRO_CRYPT");
        register("illager_masque",       65, 34, 65, 8, 28.0, "BLOOD_ECLIPSE");
        register("wild_oracle",          65, 34, 65, 8, 28.0, "WILD_ORACLE");
        register("storm_tempest",        65, 34, 65, 8, 28.0, "STORM_ABYSS");
        register("abyss_void",           65, 34, 65, 8, 28.0, "VOID_SINGULARITY");
        register("omniforge_apotheosis", 65, 34, 65, 8, 28.0, "APOTHEOSIS_ECLIPSE");
    }

    private static void register(String id, int x, int y, int z, int floor, double radius, String theme) {
        var stage = new DreamArenaStageDef(id, new ResourceLocation(GoetyArcanaMod.MOD_ID,
                "dream_boss_arena_" + id), x, y, z, floor, radius, theme, null);
        if (STAGES.putIfAbsent(id, stage) != null) throw new IllegalArgumentException(id);
    }

    public static DreamArenaStageDef get(String id) { return STAGES.get(id); }
    public static Collection<DreamArenaStageDef> stages() { return Collections.unmodifiableCollection(STAGES.values()); }
    static int indexOf(DreamArenaStageDef stage) {
        int index = 0;
        for (var entry : STAGES.values()) {
            if (entry.equals(stage)) return index;
            index++;
        }
        throw new IllegalArgumentException(stage.id());
    }

    private DreamArenaStageRegistry() {}
}
