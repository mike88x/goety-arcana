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

/** Per-cast surface cache shared by the two Soul Siphon passes. */
final class SoulSiphonDecal {
    private double cx, cz;
    private int originX, originZ, baseY, size;
    private long tick = Long.MIN_VALUE;
    private double[] heights = new double[0];

    void prepare(ClientLevel level, double x, double y, double z, float radius) {
        cx = x;
        cz = z;
        int pad = Mth.ceil(radius);
        int left = Mth.floor(x) - pad, back = Mth.floor(z) - pad;
        int base = Mth.floor(y + 0.001);
        if (tick == level.getGameTime() && originX == left && originZ == back && baseY == base) return;
        tick = level.getGameTime();
        originX = left;
        originZ = back;
        baseY = base;
        size = 2 * pad + 1;
        if (heights.length != size * size) heights = new double[size * size];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < heights.length; i++) {
            heights[i] = surface(level, pos, left + i % size, base, back + i / size);
        }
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
                continue;
            }
            if (y > base) return Double.NaN; // wall or ceiling
            if (shape.min(Direction.Axis.X) > 0 || shape.max(Direction.Axis.X) < 1
                    || shape.min(Direction.Axis.Z) > 0 || shape.max(Direction.Axis.Z) < 1) continue;
            return y + shape.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    // Intersection of a rotated texture square and a block top has at most eight vertices.
    private static final class Polygon {
        final double[] x = new double[8], z = new double[8];
        int count;

        void add(double px, double pz) {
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
                        alongX ? Mth.lerp(t, src.z[j], src.z[i]) : edge);
                }
                if (b >= 0) add(src.x[i], src.z[i]);
            }
        }
    }

    private final Polygon square = new Polygon(), tmp = new Polygon(), face = new Polygon();
    private double cosScale, sinScale;

    void draw(PoseStack.Pose pose, Vec3 cam, VertexConsumer vc, float radius, float angle,
              double lift, int red, int green, int blue, float opacity) {
        if (radius <= 0 || opacity <= 0) return;
        int alpha = Math.round(255 * opacity);
        double c = Math.cos(angle), s = Math.sin(angle);
        cosScale = c / (2 * radius);
        sinScale = s / (2 * radius);
        double u = radius * (c - s), v = radius * (c + s);
        square.count = 0;
        square.add(cx - u, cz - v);
        square.add(cx - v, cz + u);
        square.add(cx + u, cz + v);
        square.add(cx + v, cz - u);
        for (int k = 0; k < heights.length; k++) {
            double top = heights[k] + lift;
            if (Double.isNaN(top)) continue;
            int x = originX + k % size, z = originZ + k / size;
            // The corners outside the texture's inscribed circle are transparent.
            if (x > cx + radius || x + 1 < cx - radius || z > cz + radius || z + 1 < cz - radius) continue;
            tmp.clip(square, true, x, 1);
            face.clip(tmp, true, x + 1, -1);
            tmp.clip(face, false, z, 1);
            face.clip(tmp, false, z + 1, -1);
            if (face.count < 3) continue;

            // Pair adjacent fan triangles into quads. Duplicate the last vertex for odd tails.
            for (int i = 1; i + 1 < face.count; i += 2) {
                vertex(pose, cam, vc, 0, top, red, green, blue, alpha);
                vertex(pose, cam, vc, i, top, red, green, blue, alpha);
                vertex(pose, cam, vc, i + 1, top, red, green, blue, alpha);
                vertex(pose, cam, vc, Math.min(i + 2, face.count - 1), top, red, green, blue, alpha);
            }
            // Only the higher tile draws the shared riser. Never stretch over cliffs.
            for (int i = 0, j = face.count - 1; i < face.count; j = i++) {
                int neighbor;
                if (face.x[i] == face.x[j] && face.x[i] == x && k % size > 0) neighbor = k - 1;
                else if (face.x[i] == face.x[j] && face.x[i] == x + 1 && k % size < size - 1) neighbor = k + 1;
                else if (face.z[i] == face.z[j] && face.z[i] == z && k >= size) neighbor = k - size;
                else if (face.z[i] == face.z[j] && face.z[i] == z + 1 && k + size < heights.length) neighbor = k + size;
                else continue;
                double bottom = heights[neighbor] + lift;
                if (!(top > bottom && top - bottom <= 0.501)) continue;
                vertex(pose, cam, vc, j, top, red, green, blue, alpha);
                vertex(pose, cam, vc, i, top, red, green, blue, alpha);
                // Tilt the lower edge slightly outward to avoid coplanar snow faces.
                double ox = (neighbor % size - k % size) * 0.003;
                double oz = (neighbor / size - k / size) * 0.003;
                vertex(pose, cam, vc, i, bottom, red, green, blue, alpha, ox, oz);
                vertex(pose, cam, vc, j, bottom, red, green, blue, alpha, ox, oz);
            }
        }
    }

    private void vertex(PoseStack.Pose pose, Vec3 cam, VertexConsumer vc, int i, double y,
                        int r, int g, int b, int a) {
        vertex(pose, cam, vc, i, y, r, g, b, a, 0, 0);
    }

    private void vertex(PoseStack.Pose pose, Vec3 cam, VertexConsumer vc, int i, double y,
                        int r, int g, int b, int a, double ox, double oz) {
        double dx = face.x[i] - cx, dz = face.z[i] - cz;
        float u = (float) (0.5 + dx * cosScale + dz * sinScale);
        float v = (float) (0.5 + dz * cosScale - dx * sinScale);
        vc.vertex(pose.pose(), (float) (face.x[i] - cam.x + ox), (float) (y - cam.y), (float) (face.z[i] - cam.z + oz))
                .color(r, g, b, a).uv(Mth.clamp(u, 0, 1), Mth.clamp(v, 0, 1))
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0x00F000F0)
                .normal(pose.normal(), 0, 1, 0).endVertex();
    }
}
