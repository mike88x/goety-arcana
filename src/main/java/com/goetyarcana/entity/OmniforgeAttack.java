package com.goetyarcana.entity;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Action ids are stable animation keys. The client and server use the same frozen footprint. */
public enum OmniforgeAttack {
    MOON_CUT(1, 19, 6, false, 0xa6edff),
    CONSTELLATION(2, 27, 7, false, 0xd5a4ff),
    ECLIPSE(3, 44, 9, true, 0xffc362),
    RIME(4, 23, 6, false, 0x60ddff),
    EMBERS(5, 26, 7, false, 0xff722c),
    POLAR_RING(6, 35, 8, false, 0x81beff),
    CONFLUENCE(7, 48, 11, true, 0xffac50),
    ERASURE(8, 54, 12, true, 0xff3867),
    DIAL(9, 28, 4, false, 0xa6edff),
    TOMBS(10, 30, 4, false, 0x83ffce),
    HARVEST(11, 48, 9, true, 0x61d99f),
    HORN(12, 32, 4, false, 0xedba52),
    DECOY(13, 29, 6, false, 0xde92ff),
    CRYSTAL(14, 32, 5, false, 0xc59aff),
    BRIARS(15, 28, 5, false, 0x94d155),
    PRISON(16, 46, 9, true, 0xbdd358),
    FIRESTORM(17, 28, 4, false, 0xff572a),
    GALE(18, 26, 3, false, 0xc2fffb),
    GRID(19, 34, 7, false, 0xfbec81),
    EYE(20, 45, 4, true, 0x65d8ff),
    WAVE(21, 32, 6, false, 0x478cff),
    VORTEX(22, 36, 7, false, 0x873cff),
    JUDGMENT(23, 65, 12, true, 0xffde63),
    QUAKE(24, 31, 5, false, 0xe3ac68),
    ROOTS(25, 25, 4, false, 0x6abc31),
    GUST(26, 24, 4, false, 0xbcefff),
    THUNDER(27, 28, 6, false, 0xffe785),
    UNDERTOW(28, 30, 5, false, 0x4871ec),
    GATES(29, 32, 5, false, 0xae5eff);

    public final int id, windup, damage, color;
    public final boolean heavy;

    OmniforgeAttack(int id, int windup, int damage, boolean heavy, int color) {
        this.id = id;
        this.windup = windup;
        this.damage = damage;
        this.heavy = heavy;
        this.color = color;
    }

    public static OmniforgeAttack byId(int id) {
        return id > 0 && id <= values().length ? values()[id-1] : null;
    }

    private static final OmniforgeAttack[][] ROTATIONS = {
        {}, {MOON_CUT,DIAL,CONSTELLATION,ECLIPSE}, {TOMBS,CONSTELLATION,HARVEST},
        {HORN,DECOY,MOON_CUT,DECOY}, {CRYSTAL,BRIARS,QUAKE,ROOTS,PRISON},
        {RIME,FIRESTORM,EMBERS,POLAR_RING,CONFLUENCE}, {GALE,GRID,GUST,THUNDER,EYE},
        {WAVE,GATES,UNDERTOW,VORTEX,ERASURE}
    };
    private static final OmniforgeAttack[][] SCHOOLS = {
        {MOON_CUT,DIAL}, {TOMBS,HARVEST}, {FIRESTORM,EMBERS}, {HORN,DECOY},
        {RIME,POLAR_RING}, {CRYSTAL,QUAKE}, {GALE,GUST}, {GRID,THUNDER},
        {WAVE,UNDERTOW}, {BRIARS,ROOTS}, {VORTEX,GATES}
    };

    public static OmniforgeAttack choose(int phase, int step, int ticks) {
        if (phase == 8 && step % 4 == 3) return JUDGMENT;
        var moves = phase == 8 ? SCHOOLS[(ticks / 500) % SCHOOLS.length] : ROTATIONS[phase];
        return moves[step % moves.length];
    }

    public static OmniforgeAttack chooseEmpowered(int phase, int previous, boolean harvest, net.minecraft.util.RandomSource rng) {
        return chooseEmpowered(phase, previous, harvest, true, rng);
    }

    public static OmniforgeAttack chooseEmpowered(int phase, int previous, boolean harvest, boolean horn,
                                                   net.minecraft.util.RandomSource rng) {
        List<OmniforgeAttack> choices = new ArrayList<>();
        if (phase == 8) {
            for (var school : SCHOOLS) java.util.Collections.addAll(choices, school);
            // Preserve the finale as a weighted accent among the eleven schools.
            for (int i = 0; i < 7; i++) choices.add(JUDGMENT);
        } else java.util.Collections.addAll(choices, ROTATIONS[phase]);
        choices.removeIf(move -> move.id == previous || move == HARVEST && !harvest || move == HORN && !horn);
        return choices.get(rng.nextInt(choices.size()));
    }

    public int scaledWindup(double scale) {
        return Math.max(10, (int)Math.round(windup * (heavy ? Math.max(.85, scale) : scale)));
    }

    public OmniforgeAttack animation() {
        return switch (this) {
            case DIAL, DECOY, GALE, GUST -> MOON_CUT;
            case HORN, TOMBS, BRIARS, GRID, ROOTS, THUNDER, GATES -> CONSTELLATION;
            case CRYSTAL, WAVE -> RIME;
            case FIRESTORM -> EMBERS;
            case VORTEX, EYE, QUAKE, UNDERTOW -> POLAR_RING;
            case HARVEST, PRISON -> ECLIPSE;
            case JUDGMENT -> ERASURE;
            default -> this;
        };
    }

    public int duration() {
        return switch (this) {
            case MOON_CUT -> 16;
            case DIAL, FIRESTORM, GALE -> 48;
            case QUAKE, UNDERTOW -> 32;
            case EYE, WAVE -> 80;
            default -> 0;
        };
    }

    public int duration(boolean empowered) {
        return this == MOON_CUT && empowered ? 28 : duration();
    }

    public boolean pulse(int frame, boolean empowered) {
        if (this == MOON_CUT && empowered)
            return frame >= 0 && frame <= 28 && frame % 14 == 0;
        return pulse(frame);
    }

    public boolean pulse(int frame) {
        return frame >= 0 && frame <= duration() && frame % (this == WAVE ? 4 : this == EYE ? 16 : 8) == 0;
    }

    public Vec3 origin(Vec3 center, Vec3 target) {
        return switch (this) {
            case DIAL, WAVE, CONFLUENCE, VORTEX, EYE, TOMBS, HORN -> center;
            case JUDGMENT -> target.lerp(center, .65);
            case POLAR_RING, PRISON, GRID, GATES -> target.lerp(center, .3);
            default -> target;
        };
    }

    public record Zone(Vec3 center, double inner, double outer) {
        public boolean contains(Vec3 pos) {
            double r = Math.hypot(pos.x - center.x, pos.z - center.z);
            return r >= inner && r <= outer;
        }
    }

    public List<Zone> zones(Vec3 aim) {
        return zones(aim, 0);
    }

    public List<Zone> zones(Vec3 aim, int frame) {
        return zones(aim, frame, false);
    }

    public List<Zone> zones(Vec3 aim, int frame, boolean empowered) {
        int t = Math.max(0, Math.min(frame, duration(empowered)));
        List<Zone> out = new ArrayList<>();
        switch (this) {
            case MOON_CUT, DECOY -> {
                double a = t * Math.PI / (this == MOON_CUT && empowered ? 42.0 : 24.0);
                for (int i=-3;i<=3;i++) out.add(new Zone(aim.add(2*i*Math.cos(a),0,2*i*Math.sin(a)),0,1.5));
            }
            case DIAL -> {
                for (int r=2;r<=20;r+=3) for (int i=0;i<4;i++) {
                    double a = t*.029 * (empowered ? 1.45 : 1) + i*Math.PI/2;
                    out.add(new Zone(aim.add(r*Math.cos(a),0,r*Math.sin(a)),0,1.65));
                }
            }
            case TOMBS, HORN -> petals(out, aim, 2, 14, 2);
            case HARVEST, CRYSTAL -> out.add(new Zone(aim,0,4));
            case BRIARS -> { petals(out,aim,7,5,2.5); out.add(new Zone(aim,0,3)); }
            case PRISON -> out.add(new Zone(aim,1.8,7));
            case FIRESTORM, GALE -> {
                Vec3 offset = new Vec3(Math.sin(t*.12)*4,0,t*.18-4);
                out.add(new Zone(aim.add(offset),0,3.6));
                if (empowered && this == GALE) out.add(new Zone(aim.subtract(offset),0,3.6));
            }
            case GRID -> {
                for (int i=-5;i<=5;i++) {
                    out.add(new Zone(aim.add(i*2,0,0),0,1.45));
                    if (empowered && i != 0) {
                        double d = i * 1.48;
                        out.add(new Zone(aim.add(d,0,d),0,1.45));
                        out.add(new Zone(aim.add(d,0,-d),0,1.45));
                    }
                    if (i != 0) out.add(new Zone(aim.add(0,0,i*2),0,1.45));
                }
            }
            case EYE -> out.add(new Zone(aim.add(Math.sin(t*.055)*6,0,Math.cos(t*.055)*6),5,48));
            case WAVE -> {
                for (int i=-14;i<=14;i++) if (Math.abs(i-2)>1)
                    out.add(new Zone(aim.add(i*2,0,t*.7-28),0,1.65));
            }
            case VORTEX -> out.add(new Zone(aim,0,7));
            case QUAKE -> out.add(new Zone(aim,t*.32,t*.32+3));
            case UNDERTOW -> out.add(new Zone(aim,10-t*.3,13-t*.3));
            case ROOTS -> { out.add(new Zone(aim,0,2.2)); petals(out,aim,5,4,1.45); }
            case GUST -> {
                for (int i=-5;i<=5;i++) out.add(new Zone(aim.add(0,0,i*2),0,2));
            }
            case THUNDER -> { out.add(new Zone(aim,0,2.7)); petals(out,aim,6,6,1.8); }
            case GATES -> petals(out,aim,2,4,3);
            case JUDGMENT -> out.add(new Zone(aim,3.5,48));
            case CONSTELLATION -> {
                out.add(new Zone(aim, 0, 2.3));
                petals(out, aim, 3, 5, 2.2);
            }
            case ECLIPSE -> {
                out.add(new Zone(aim, 0, 3.6));
                out.add(new Zone(aim, 7, 10));
            }
            case RIME -> out.add(new Zone(aim, 0, 3.3));
            case EMBERS -> {
                for (int i = -3; i <= 3; i++) out.add(new Zone(aim.add(3*i, 0, 0), 0, 1.9));
            }
            case POLAR_RING -> out.add(new Zone(aim, 2.5, 8));
            case CONFLUENCE -> out.add(new Zone(aim,3.5,48));
            case ERASURE -> out.add(new Zone(aim, 0, 48));
        }
        return out;
    }

    private static void petals(List<Zone> out, Vec3 aim, int count, double radius, double width) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            out.add(new Zone(aim.add(Math.cos(a)*radius, 0, Math.sin(a)*radius), 0, width));
        }
    }
}
