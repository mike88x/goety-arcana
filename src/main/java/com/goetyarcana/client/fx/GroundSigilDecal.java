package com.goetyarcana.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.ref.WeakReference;
import java.util.Arrays;

/** Render-thread scratch geometry. Cache only columns actually touched by a decal this tick. */
final class GroundSigilDecal {
    enum Style { DISC, RING, STAR, COLOR }

    private static final int SIZE = 64;
    private static final long[] keys = new long[SIZE * SIZE];
    private static final double[] heights = new double[keys.length];
    private static final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static long tick = Long.MIN_VALUE;

    private final ClientLevel level;
    private final int base;
    private final double refY, lift;
    private final PoseStack.Pose pose;
    private final Vec3 cam;
    private final VertexConsumer vc;
    private final Style style;
    private final int red, green, blue, alpha;

    GroundSigilDecal(ClientLevel level, double refY, double lift, PoseStack.Pose pose, Vec3 cam,
                     VertexConsumer vc, Style style, int red, int green, int blue, int alpha) {
        this.level = level;
        this.refY = refY;
        this.base = Mth.floor(refY + 0.001);
        this.lift = lift;
        this.pose = pose;
        this.cam = cam;
        this.vc = vc;
        this.style = style;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.alpha = alpha;
        if (level != null && (world.get() != level || tick != level.getGameTime())) {
            if (world.get() != level) world = new WeakReference<>(level);
            tick = level.getGameTime();
            Arrays.fill(keys, Long.MIN_VALUE);
        }
    }

    private double height(int x, int z) {
        if (level == null) return refY + lift;
        int slot = (x & (SIZE - 1)) + SIZE * (z & (SIZE - 1));
        long key = BlockPos.asLong(x, base, z);
        if (keys[slot] != key) {
            heights[slot] = surface(level, pos, x, base, z);
            keys[slot] = key;
        }
        return heights[slot] + lift;
    }

    private static double surface(ClientLevel level, BlockPos.MutableBlockPos pos, int x, int base, int z) {
        for (int y = base + 1; y >= base - 2; y--) {
            pos.set(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            // Snow collision is one layer below its visible top, even for stacked snow.
            if (state.getBlock() instanceof SnowLayerBlock)
                return y + state.getValue(SnowLayerBlock.LAYERS) / 8.0;
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                if (!state.getFluidState().isEmpty())
                    return y + state.getFluidState().getHeight(level, pos);
                // Carpet / moss carpet / other no-collision thin walkable blocks: use the visual top so the
                // decal sits on them instead of silently falling to the floor and hiding inside them.
                VoxelShape vis = state.getShape(level, pos);
                if (!vis.isEmpty()) {
                    double visTop = vis.max(Direction.Axis.Y);
                    boolean fullXZ = vis.min(Direction.Axis.X) <= 0.05D && vis.max(Direction.Axis.X) >= 0.95D
                            && vis.min(Direction.Axis.Z) <= 0.05D && vis.max(Direction.Axis.Z) >= 0.95D;
                    if (fullXZ && visTop > 0.0D && visTop <= 0.6D) {
                        return y + visTop;
                    }
                }
                continue;
            }
            if (y > base) return Double.NaN; // wall or ceiling
            if (shape.min(Direction.Axis.X) > 0 || shape.max(Direction.Axis.X) < 1
                    || shape.min(Direction.Axis.Z) > 0 || shape.max(Direction.Axis.Z) < 1) continue;
            return y + shape.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    // Intersection of a convex quad and a block top has at most eight vertices.
    private static final class Polygon {
        final double[] x = new double[8], z = new double[8];
        final double[] u = new double[8], v = new double[8];
        int count;

        void add(double px, double pz, double pu, double pv) {
            u[count] = pu;
            v[count] = pv;
            x[count] = px;
            z[count++] = pz;
        }

        void clip(Polygon src, boolean alongX, double edge, int sign) {
            count = 0;
            double[] axis = alongX ? src.x : src.z;
            for (int i = 0, j = src.count - 1; i < src.count; j = i++) {
                double a = (axis[j] - edge) * sign, b = (axis[i] - edge) * sign;
                if (a * b < 0) {
                    double t = a / (a - b);
                    add(alongX ? edge : Mth.lerp(t, src.x[j], src.x[i]),
                        alongX ? Mth.lerp(t, src.z[j], src.z[i]) : edge,
                        Mth.lerp(t, src.u[j], src.u[i]), Mth.lerp(t, src.v[j], src.v[i]));
                }
                if (b >= 0) add(src.x[i], src.z[i], src.u[i], src.v[i]);
            }
        }
    }


    private final Polygon source = new Polygon(), tmp = new Polygon(), face = new Polygon();

    void disc(double x, double z, float radius, float angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        double u = radius * (c - s), v = radius * (c + s);
        source.count = 0;
        source.add(x - u, z - v, 0, 0);
        source.add(x - v, z + u, 0, 1);
        source.add(x + u, z + v, 1, 1);
        source.add(x + v, z - u, 1, 0);
        // All disc textures are transparent outside the inscribed circle.
        project(x - radius, x + radius, z - radius, z + radius);
    }

    void strip(double x0, double z0, double x1, double z1, double x2, double z2, double x3, double z3) {
        source.count = 0;
        source.add(x0, z0, 0, 0);
        source.add(x1, z1, 1, 0);
        source.add(x2, z2, 1, 1);
        source.add(x3, z3, 0, 1);
        project(Math.min(Math.min(x0, x1), Math.min(x2, x3)), Math.max(Math.max(x0, x1), Math.max(x2, x3)),
                Math.min(Math.min(z0, z1), Math.min(z2, z3)), Math.max(Math.max(z0, z1), Math.max(z2, z3)));
    }

    private void project(double minX, double maxX, double minZ, double maxZ) {
        for (int x = Mth.floor(minX); x < maxX; x++) {
            for (int z = Mth.floor(minZ); z < maxZ; z++) {
                tmp.clip(source, true, x, 1);
                face.clip(tmp, true, x + 1, -1);
                tmp.clip(face, false, z, 1);
                face.clip(tmp, false, z + 1, -1);
                if (face.count < 3) continue;
                double top = height(x, z);
                if (Double.isNaN(top)) continue;
                // Pair fan triangles into quads, degenerating the last triangle if necessary.
                for (int i = 1; i + 1 < face.count; i += 2) {
                    quad(0, i, i + 1, Math.min(i + 2, face.count - 1), top, top, 0, 0);
                }
                for (int i = 0, j = face.count - 1; i < face.count; j = i++) {
                    int dx = 0, dz = 0;
                    if (face.x[i] == face.x[j]) {
                        if (face.x[i] == x) dx = -1;
                        else if (face.x[i] == x + 1) dx = 1;
                    } else if (face.z[i] == face.z[j]) {
                        if (face.z[i] == z) dz = -1;
                        else if (face.z[i] == z + 1) dz = 1;
                    }
                    if (dx == 0 && dz == 0) continue;
                    double bottom = height(x + dx, z + dz);
                    // Only the higher tile owns a short riser. Bias its foot off the snow face.
                    if (top > bottom && top - bottom <= 0.501)
                        quad(j, i, i, j, top, bottom, dx * 0.003, dz * 0.003);
                }
            }
        }
    }

    private void quad(int a, int b, int c, int d, double top, double bottom, double ox, double oz) {
        vertex(a, top, 0, 0, 1);
        vertex(b, top, 0, 0, 1);
        vertex(c, bottom, ox, oz, 1);
        vertex(d, bottom, ox, oz, 1);
        if (style == Style.RING || style == Style.STAR) {
            vertex(b, top, 0, 0, -1);
            vertex(a, top, 0, 0, -1);
            vertex(d, bottom, ox, oz, -1);
            vertex(c, bottom, ox, oz, -1);
        }
    }

    private void vertex(int i, double y, double ox, double oz, int normal) {
        int a = style == Style.RING ? (int) Math.round(alpha * (1 - face.v[i])) : alpha;
        vc.vertex(pose.pose(), (float) (face.x[i] - cam.x + ox), (float) (y - cam.y), (float) (face.z[i] - cam.z + oz))
                .color(red, green, blue, a);
        if (style != Style.COLOR) {
            vc.uv((float) face.u[i], (float) face.v[i]).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(0x00F000F0).normal(pose.normal(), 0, normal, 0);
        }
        vc.endVertex();
    }
}
