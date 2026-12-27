package com.nosaki.apochacks.render;

import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Zero-allocation world-to-screen projection utility.
 * Captures matrices once per frame inside RenderLevelStageEvent and supports:
 * - View-space near-plane clipping (z = -0.05f)
 * - 8-corner AABB projection transformed once per box
 * - Liang-Barsky 2D viewport clipping
 * - Numerically stable camera-basis angles for Threat Arrows (even directly above/below)
 */
public final class ProjectionUtil {
    public static final float NEAR_CLIP_Z = -0.05f;

    private static final Matrix4f MODEL_VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static final Vector4f SCRATCH_V4 = new Vector4f();
    private static final Vector4f SCRATCH_A = new Vector4f();
    private static final Vector4f SCRATCH_B = new Vector4f();
    private static final Vector3f CAM_FORWARD = new Vector3f(0, 0, -1);
    private static final Vector3f CAM_RIGHT = new Vector3f(1, 0, 0);
    private static final Vector3f CAM_UP = new Vector3f(0, 1, 0);

    private static double camX, camY, camZ;
    private static boolean valid = false;
    private static long captureFrame = 0L;

    // 12 wireframe cube edges by corner index
    public static final int[][] BOX_EDGES = {
            {0, 1}, {1, 3}, {3, 2}, {2, 0},
            {4, 5}, {5, 7}, {7, 6}, {6, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    // Reusable buffers for 8-corner AABB projection (zero alloc)
    private static final float[] CORNER_VX = new float[8];
    private static final float[] CORNER_VY = new float[8];
    private static final float[] CORNER_VZ = new float[8];
    private static final float[] CORNER_SX = new float[8];
    private static final float[] CORNER_SY = new float[8];
    private static final boolean[] CORNER_FRONT = new boolean[8];

    // Output holder for projectPoint / clipLine2D (reused by callers)
    public static final class ScreenPoint {
        public float x;
        public float y;
        public boolean onScreen;
        public boolean inFront;
        public float dirX;
        public float dirY;
        public float arrowAngleRad;
    }

    public static final class ClippedSegment {
        public float x0, y0, x1, y1;
        public boolean visible;
    }

    @FunctionalInterface
    public interface EdgeConsumer {
        void accept(float x0, float y0, float x1, float y1);
    }

    private ProjectionUtil() {
    }

    public static void capture(Matrix4f modelView, Matrix4f projection, Camera camera) {
        if (modelView == null || projection == null || camera == null) {
            valid = false;
            return;
        }
        Vec3 pos = camera.getPosition();
        if (!Double.isFinite(pos.x) || !Double.isFinite(pos.y) || !Double.isFinite(pos.z)) {
            valid = false;
            return;
        }
        MODEL_VIEW.set(modelView);
        PROJECTION.set(projection);
        VIEW_PROJ.set(projection).mul(modelView);
        camX = pos.x;
        camY = pos.y;
        camZ = pos.z;

        // Extract camera basis directly from camera look/up vectors
        CAM_FORWARD.set(camera.getLookVector());
        CAM_UP.set(camera.getUpVector());
        CAM_RIGHT.set(CAM_FORWARD).cross(CAM_UP);
        if (CAM_RIGHT.lengthSquared() < 1e-6f) {
            CAM_RIGHT.set(1, 0, 0);
        } else {
            CAM_RIGHT.normalize();
        }
        CAM_UP.set(CAM_RIGHT).cross(CAM_FORWARD).normalize();

        valid = true;
        captureFrame++;
    }

    public static void invalidate() {
        valid = false;
    }

    public static boolean isValid() {
        return valid;
    }

    public static long getCaptureFrame() {
        return captureFrame;
    }

    public static double getCamX() {
        return camX;
    }

    public static double getCamY() {
        return camY;
    }

    public static double getCamZ() {
        return camZ;
    }

    public static AABB getInterpolatedBox(Entity entity, float partialTick) {
        double ix = Mth.lerp(partialTick, entity.xo, entity.getX());
        double iy = Mth.lerp(partialTick, entity.yo, entity.getY());
        double iz = Mth.lerp(partialTick, entity.zo, entity.getZ());
        AABB box = entity.getBoundingBox();
        double dx = ix - entity.getX();
        double dy = iy - entity.getY();
        double dz = iz - entity.getZ();
        return box.move(dx, dy, dz);
    }

    public static void fillInterpolatedBounds(Entity entity, float partialTick, double[] out6) {
        double ix = Mth.lerp(partialTick, entity.xo, entity.getX());
        double iy = Mth.lerp(partialTick, entity.yo, entity.getY());
        double iz = Mth.lerp(partialTick, entity.zo, entity.getZ());
        AABB box = entity.getBoundingBox();
        double dx = ix - entity.getX();
        double dy = iy - entity.getY();
        double dz = iz - entity.getZ();
        out6[0] = box.minX + dx;
        out6[1] = box.minY + dy;
        out6[2] = box.minZ + dz;
        out6[3] = box.maxX + dx;
        out6[4] = box.maxY + dy;
        out6[5] = box.maxZ + dz;
    }

    public static boolean projectPoint(double worldX, double worldY, double worldZ,
                                       int screenW, int screenH, ScreenPoint out) {
        if (!valid) {
            out.onScreen = false;
            out.inFront = false;
            return false;
        }
        float rx = (float) (worldX - camX);
        float ry = (float) (worldY - camY);
        float rz = (float) (worldZ - camZ);

        // Camera-basis coordinates for numerically stable Threat Arrows even when directly above/below
        float camRightDot = rx * CAM_RIGHT.x + ry * CAM_RIGHT.y + rz * CAM_RIGHT.z;
        float camUpDot = rx * CAM_UP.x + ry * CAM_UP.y + rz * CAM_UP.z;
        float camFwdDot = rx * CAM_FORWARD.x + ry * CAM_FORWARD.y + rz * CAM_FORWARD.z;

        float screenDirX = camRightDot;
        float screenDirY = -camUpDot;
        float lenSq = screenDirX * screenDirX + screenDirY * screenDirY;
        if (lenSq < 1e-6f) {
            // Directly on view axis: if behind camera, point straight down smoothly
            out.dirX = 0.0f;
            out.dirY = camFwdDot < 0.0f ? 1.0f : -1.0f;
        } else {
            float invLen = (float) (1.0 / Math.sqrt(lenSq));
            out.dirX = screenDirX * invLen;
            out.dirY = screenDirY * invLen;
        }
        out.arrowAngleRad = (float) Math.atan2(out.dirY, out.dirX);

        SCRATCH_V4.set(rx, ry, rz, 1.0f).mul(MODEL_VIEW);
        out.inFront = SCRATCH_V4.z < NEAR_CLIP_Z;
        if (!out.inFront) {
            out.onScreen = false;
            out.x = screenW * 0.5f + out.dirX * (screenW * 0.5f);
            out.y = screenH * 0.5f + out.dirY * (screenH * 0.5f);
            return false;
        }

        SCRATCH_V4.mul(PROJECTION);
        if (Math.abs(SCRATCH_V4.w) < 1e-6f) {
            out.onScreen = false;
            return false;
        }
        float ndcX = SCRATCH_V4.x / SCRATCH_V4.w;
        float ndcY = SCRATCH_V4.y / SCRATCH_V4.w;
        out.x = (ndcX * 0.5f + 0.5f) * screenW;
        out.y = (0.5f - ndcY * 0.5f) * screenH;
        out.onScreen = out.x >= 0 && out.x <= screenW && out.y >= 0 && out.y <= screenH;
        return true;
    }

    /**
     * Transforms all 8 corners of the given world AABB into view space once per box.
     * Returns true if at least one corner is in front of the near clip plane.
     */
    public static boolean transformBoxCorners(double minX, double minY, double minZ,
                                              double maxX, double maxY, double maxZ,
                                              int screenW, int screenH) {
        if (!valid) {
            return false;
        }
        boolean anyFront = false;
        for (int i = 0; i < 8; i++) {
            float rx = (float) (((i & 1) == 0 ? minX : maxX) - camX);
            float ry = (float) (((i & 2) == 0 ? minY : maxY) - camY);
            float rz = (float) (((i & 4) == 0 ? minZ : maxZ) - camZ);

            SCRATCH_V4.set(rx, ry, rz, 1.0f).mul(MODEL_VIEW);
            CORNER_VX[i] = SCRATCH_V4.x;
            CORNER_VY[i] = SCRATCH_V4.y;
            CORNER_VZ[i] = SCRATCH_V4.z;

            if (SCRATCH_V4.z < NEAR_CLIP_Z) {
                CORNER_FRONT[i] = true;
                anyFront = true;
                SCRATCH_V4.mul(PROJECTION);
                if (Math.abs(SCRATCH_V4.w) > 1e-6f) {
                    CORNER_SX[i] = (SCRATCH_V4.x / SCRATCH_V4.w * 0.5f + 0.5f) * screenW;
                    CORNER_SY[i] = (0.5f - SCRATCH_V4.y / SCRATCH_V4.w * 0.5f) * screenH;
                } else {
                    CORNER_FRONT[i] = false;
                }
            } else {
                CORNER_FRONT[i] = false;
            }
        }
        return anyFront;
    }

    /**
     * Computes a 2D bounding rectangle for the last transformed box (for LOD boxes / entity ESP).
     * Writes [minX, minY, maxX, maxY] into outBounds and returns false if completely behind or offscreen.
     */
    public static boolean getTransformedBoxBounds2D(int screenW, int screenH, float[] outBounds) {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        boolean found = false;
        for (int i = 0; i < 8; i++) {
            if (!CORNER_FRONT[i]) {
                continue;
            }
            float sx = CORNER_SX[i];
            float sy = CORNER_SY[i];
            if (sx < minX) minX = sx;
            if (sy < minY) minY = sy;
            if (sx > maxX) maxX = sx;
            if (sy > maxY) maxY = sy;
            found = true;
        }
        if (!found) {
            return false;
        }
        if (maxX < 0 || minX > screenW || maxY < 0 || minY > screenH) {
            return false;
        }
        outBounds[0] = minX;
        outBounds[1] = minY;
        outBounds[2] = maxX;
        outBounds[3] = maxY;
        return true;
    }

    /**
     * Projects the edges of a world-space box and sends their endpoints to a reusable consumer.
     * Endpoints are clipped against the near plane but not against the screen rectangle.
     */
    public static void forEachBoxEdge(double minX, double minY, double minZ,
                                      double maxX, double maxY, double maxZ,
                                      int guiW, int guiH, EdgeConsumer consumer) {
        if (consumer == null || !transformBoxCorners(minX, minY, minZ, maxX, maxY, maxZ, guiW, guiH)) {
            return;
        }
        for (int[] edge : BOX_EDGES) {
            int i0 = edge[0];
            int i1 = edge[1];
            boolean f0 = CORNER_FRONT[i0];
            boolean f1 = CORNER_FRONT[i1];
            if (!f0 && !f1) {
                continue;
            }

            float x0;
            float y0;
            float x1;
            float y1;
            if (f0 && f1) {
                x0 = CORNER_SX[i0];
                y0 = CORNER_SY[i0];
                x1 = CORNER_SX[i1];
                y1 = CORNER_SY[i1];
            } else {
                float vx0 = CORNER_VX[i0];
                float vy0 = CORNER_VY[i0];
                float vz0 = CORNER_VZ[i0];
                float vx1 = CORNER_VX[i1];
                float vy1 = CORNER_VY[i1];
                float vz1 = CORNER_VZ[i1];
                float t = (NEAR_CLIP_Z - vz0) / (vz1 - vz0);
                float cx = vx0 + (vx1 - vx0) * t;
                float cy = vy0 + (vy1 - vy0) * t;
                SCRATCH_A.set(cx, cy, NEAR_CLIP_Z, 1.0f).mul(PROJECTION);
                if (Math.abs(SCRATCH_A.w) < 1e-6f) {
                    continue;
                }
                float clippedSX = (SCRATCH_A.x / SCRATCH_A.w * 0.5f + 0.5f) * guiW;
                float clippedSY = (0.5f - SCRATCH_A.y / SCRATCH_A.w * 0.5f) * guiH;
                if (f0) {
                    x0 = CORNER_SX[i0];
                    y0 = CORNER_SY[i0];
                    x1 = clippedSX;
                    y1 = clippedSY;
                } else {
                    x0 = clippedSX;
                    y0 = clippedSY;
                    x1 = CORNER_SX[i1];
                    y1 = CORNER_SY[i1];
                }
            }
            consumer.accept(x0, y0, x1, y1);
        }
    }

    /**
     * Emits all 12 near-plane-clipped and Liang-Barsky-clipped edges of the last transformed box.
     */
    public static void drawTransformedBoxWireframe(RenderBatch2D batch, int screenW, int screenH,
                                                   float thickness, int argb, ClippedSegment clip) {
        for (int[] edge : BOX_EDGES) {
            int i0 = edge[0];
            int i1 = edge[1];
            boolean f0 = CORNER_FRONT[i0];
            boolean f1 = CORNER_FRONT[i1];
            if (!f0 && !f1) {
                continue;
            }
            float x0, y0, x1, y1;
            if (f0 && f1) {
                x0 = CORNER_SX[i0];
                y0 = CORNER_SY[i0];
                x1 = CORNER_SX[i1];
                y1 = CORNER_SY[i1];
            } else {
                // Near-plane clip in view space at z = NEAR_CLIP_Z
                float vx0 = CORNER_VX[i0], vy0 = CORNER_VY[i0], vz0 = CORNER_VZ[i0];
                float vx1 = CORNER_VX[i1], vy1 = CORNER_VY[i1], vz1 = CORNER_VZ[i1];
                float t = (NEAR_CLIP_Z - vz0) / (vz1 - vz0);
                float cx = vx0 + (vx1 - vx0) * t;
                float cy = vy0 + (vy1 - vy0) * t;
                SCRATCH_A.set(cx, cy, NEAR_CLIP_Z, 1.0f).mul(PROJECTION);
                if (Math.abs(SCRATCH_A.w) < 1e-6f) {
                    continue;
                }
                float clippedSX = (SCRATCH_A.x / SCRATCH_A.w * 0.5f + 0.5f) * screenW;
                float clippedSY = (0.5f - SCRATCH_A.y / SCRATCH_A.w * 0.5f) * screenH;
                if (f0) {
                    x0 = CORNER_SX[i0];
                    y0 = CORNER_SY[i0];
                    x1 = clippedSX;
                    y1 = clippedSY;
                } else {
                    x0 = clippedSX;
                    y0 = clippedSY;
                    x1 = CORNER_SX[i1];
                    y1 = CORNER_SY[i1];
                }
            }

            if (clipLine2D(x0, y0, x1, y1, 0, 0, screenW, screenH, clip)) {
                batch.line(clip.x0, clip.y0, clip.x1, clip.y1, thickness, argb);
            }
        }
    }

    /**
     * Projects and clips an arbitrary 3D world line segment (e.g., tracer line).
     */
    public static boolean projectClippedLine(double wx0, double wy0, double wz0,
                                             double wx1, double wy1, double wz1,
                                             int screenW, int screenH, ClippedSegment out) {
        if (!valid) {
            out.visible = false;
            return false;
        }
        SCRATCH_A.set((float) (wx0 - camX), (float) (wy0 - camY), (float) (wz0 - camZ), 1.0f).mul(MODEL_VIEW);
        SCRATCH_B.set((float) (wx1 - camX), (float) (wy1 - camY), (float) (wz1 - camZ), 1.0f).mul(MODEL_VIEW);

        boolean f0 = SCRATCH_A.z < NEAR_CLIP_Z;
        boolean f1 = SCRATCH_B.z < NEAR_CLIP_Z;
        if (!f0 && !f1) {
            out.visible = false;
            return false;
        }
        if (!f0) {
            float t = (NEAR_CLIP_Z - SCRATCH_A.z) / (SCRATCH_B.z - SCRATCH_A.z);
            SCRATCH_A.set(
                    SCRATCH_A.x + (SCRATCH_B.x - SCRATCH_A.x) * t,
                    SCRATCH_A.y + (SCRATCH_B.y - SCRATCH_A.y) * t,
                    NEAR_CLIP_Z, 1.0f
            );
        } else if (!f1) {
            float t = (NEAR_CLIP_Z - SCRATCH_B.z) / (SCRATCH_A.z - SCRATCH_B.z);
            SCRATCH_B.set(
                    SCRATCH_B.x + (SCRATCH_A.x - SCRATCH_B.x) * t,
                    SCRATCH_B.y + (SCRATCH_A.y - SCRATCH_B.y) * t,
                    NEAR_CLIP_Z, 1.0f
            );
        }

        SCRATCH_A.mul(PROJECTION);
        SCRATCH_B.mul(PROJECTION);
        if (Math.abs(SCRATCH_A.w) < 1e-6f || Math.abs(SCRATCH_B.w) < 1e-6f) {
            out.visible = false;
            return false;
        }
        float sx0 = (SCRATCH_A.x / SCRATCH_A.w * 0.5f + 0.5f) * screenW;
        float sy0 = (0.5f - SCRATCH_A.y / SCRATCH_A.w * 0.5f) * screenH;
        float sx1 = (SCRATCH_B.x / SCRATCH_B.w * 0.5f + 0.5f) * screenW;
        float sy1 = (0.5f - SCRATCH_B.y / SCRATCH_B.w * 0.5f) * screenH;
        return clipLine2D(sx0, sy0, sx1, sy1, 0, 0, screenW, screenH, out);
    }

    /**
     * Liang-Barsky 2D line segment clipping against axis-aligned viewport rectangle.
     */
    public static boolean clipLine2D(float x0, float y0, float x1, float y1,
                                     float minX, float minY, float maxX, float maxY,
                                     ClippedSegment out) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float t0 = 0.0f;
        float t1 = 1.0f;
        float p = -dx;
        float q = x0 - minX;
        float r;
        if (Math.abs(p) < 1e-6f) {
            if (q < 0.0f) {
                out.visible = false;
                return false;
            }
        } else {
            r = q / p;
            if (p < 0.0f) {
                if (r > t1) {
                    out.visible = false;
                    return false;
                }
                if (r > t0) t0 = r;
            } else {
                if (r < t0) {
                    out.visible = false;
                    return false;
                }
                if (r < t1) t1 = r;
            }
        }

        p = dx;
        q = maxX - x0;
        if (Math.abs(p) < 1e-6f) {
            if (q < 0.0f) {
                out.visible = false;
                return false;
            }
        } else {
            r = q / p;
            if (p < 0.0f) {
                if (r > t1) {
                    out.visible = false;
                    return false;
                }
                if (r > t0) t0 = r;
            } else {
                if (r < t0) {
                    out.visible = false;
                    return false;
                }
                if (r < t1) t1 = r;
            }
        }

        p = -dy;
        q = y0 - minY;
        if (Math.abs(p) < 1e-6f) {
            if (q < 0.0f) {
                out.visible = false;
                return false;
            }
        } else {
            r = q / p;
            if (p < 0.0f) {
                if (r > t1) {
                    out.visible = false;
                    return false;
                }
                if (r > t0) t0 = r;
            } else {
                if (r < t0) {
                    out.visible = false;
                    return false;
                }
                if (r < t1) t1 = r;
            }
        }

        p = dy;
        q = maxY - y0;
        if (Math.abs(p) < 1e-6f) {
            if (q < 0.0f) {
                out.visible = false;
                return false;
            }
        } else {
            r = q / p;
            if (p < 0.0f) {
                if (r > t1) {
                    out.visible = false;
                    return false;
                }
                if (r > t0) t0 = r;
            } else {
                if (r < t0) {
                    out.visible = false;
                    return false;
                }
                if (r < t1) t1 = r;
            }
        }

        out.x0 = x0 + t0 * dx;
        out.y0 = y0 + t0 * dy;
        out.x1 = x0 + t1 * dx;
        out.y1 = y0 + t1 * dy;
        out.visible = true;
        return true;
    }
}
