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
    ERASURE(8, 54, 12, true, 0xff3867);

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

    public static OmniforgeAttack choose(int phase, int step) {
        return switch (phase) {
            case 8 -> switch (step % 4) {
                case 0 -> CONSTELLATION;
                case 1 -> EMBERS;
                case 2 -> POLAR_RING;
                default -> ERASURE;
            };
            case 5, 6, 7 -> values()[3 + step % 4];
            default -> values()[step % 3];
        };
    }

    public record Zone(Vec3 center, double inner, double outer) {
        public boolean contains(Vec3 pos) {
            double r = Math.hypot(pos.x - center.x, pos.z - center.z);
            return r >= inner && r <= outer;
        }
    }

    public List<Zone> zones(Vec3 aim) {
        List<Zone> out = new ArrayList<>();
        switch (this) {
            case MOON_CUT -> out.add(new Zone(aim, 0, 2.7));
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
            case CONFLUENCE -> {
                out.add(new Zone(aim, 0, 3.5));
                petals(out, aim, 4, 7, 3.4);
            }
            case ERASURE -> {
                out.add(new Zone(aim, 0, 4.5));
                petals(out, aim, 6, 9, 3.1);
            }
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
