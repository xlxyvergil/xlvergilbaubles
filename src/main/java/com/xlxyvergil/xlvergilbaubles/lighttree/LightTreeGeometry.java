package com.xlxyvergil.xlvergilbaubles.lighttree;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 光树几何烘焙：骨架（主干 / 主枝 / 板根）扫掠成管 + 冠层由球体堆成「花云」。
 *
 * <p><b>为什么冠层不用卡片：</b>卡片是透明的，在明亮的天空背景下加算会直接消失，
 * 用常规半透明又必须解决排序，而且交叉卡片在实体感上永远像「雾」。
 * 参考图的冠是**实心蓬松的粉色云团**，最接近的表达是把一堆球塞进椭球体积里，
 * 球之间互相重叠，明暗由球面法线决定 —— 这是体积云最便宜的近似。</p>
 *
 * <p><b>为什么枝条少而长：</b>枝一多就变成珊瑚。参考图是「一截粗干 + 几根巨枝 + 一大团云」，
 * 骨架的作用只是从云里透出来给人「这有承重结构」的感觉，所以层数压到 5、每层 2~3 个分叉。</p>
 *
 * <p><b>本类不引用任何客户端类</b>，纯数据运算，可单独用 main 跑。</p>
 */
public final class LightTreeGeometry {

    private static final float TAU = (float) (Math.PI * 2.0);

    private LightTreeGeometry() {
    }

    // ------------------------------------------------------------------ 参数

    /** 烘焙参数。单位一律是「方块」。 */
    public static final class Params {
        /** 主干净高：这一段是光秃秃的柱子，之后才开始分叉。 */
        public float trunkLen = 15.0f;
        /** 主干半径。3.4 → 基部直径约 7 格。 */
        public float trunkRadius = 3.4f;
        /** 主干每小段收细比。 */
        public float trunkTaper = 0.99f;
        /** 主干与根之间的过渡裙面外扩系数（只是过渡，真正的根是下面那几条腿）。 */
        public float rootFlare = 1.15f;
        /** 裙面衰减高度。 */
        public float rootFalloff = 2.5f;
        /** 板根条数。 */
        public int rootCount = 7;
        /** 板根平均长度。 */
        public float rootLength = 13.0f;
        /** 板根在树干上的起点高度：必须低，否则会把主干缠死。 */
        public float rootStartHeight = 4.5f;
        /** 板根截面竖直拉伸比（扁鳍）。 */
        public float rootFin = 1.3f;
        /** 分形层数。5 层 ≈ 100 个枝梢，刚好托住冠层，再多就成珊瑚。 */
        public int depth = 5;
        /** 每层长度衰减。 */
        public float lenRatio = 0.72f;
        /** 每层半径衰减。 */
        public float radRatio = 0.70f;
        /** 主干 → 主枝的半径比。 */
        public float trunkToBranchRadius = 0.52f;
        /** 主枝相对主干的张角（度）。 */
        public float mainAngle = 62.0f;
        /** 次级枝张角（度）。 */
        public float subAngle = 34.0f;
        /** 张角抖动（度）。 */
        public float angleJitter = 12.0f;
        /** 主干侧摆幅度。 */
        public float lean = 0.25f;
        /** 固定种子。 */
        public long seed = 20261206L;
        /** 光照源高度：树干中段那个白热过曝点。 */
        public float lightHeight = 15.0f;

        /** 冠层椭球中心高度。 */
        public float cloudCY = 26.0f;
        /** 冠层水平半径。31 → 冠幅 62。 */
        public float cloudRX = 31.0f;
        /** 冠层上半椭球竖直半径。 */
        public float cloudRYTop = 13.0f;
        /** 冠层下半椭球竖直半径（比上半扁，做出伞底）。 */
        public float cloudRYBot = 9.0f;
        /** 冠层球体间距。越小越密、越贵。 */
        public float cloudSpacing = 6.0f;
        /** 单个球的半径范围。必须大于间距的一半，球之间才会互相融合。 */
        public float cloudBallMin = 3.6f;
        public float cloudBallMax = 5.0f;
        /** 球体细分次数：0=20 面，1=80 面。 */
        public int cloudSubdiv = 1;
    }

    // ------------------------------------------------------------------ 产物

    /** 烘焙结果。两组缓冲都按「到根部的距离」升序排列，画前 N 个就是从根向外生长。 */
    public static final class Baked {
        /** 管状网格：每 quad 12 个 float（4 顶点 × xyz）。 */
        public final float[] tubePos;
        /** 管状颜色：每 quad 12 个 float（4 顶点 × rgb）。 */
        public final float[] tubeCol;
        public final int tubeQuads;
        /** 冠层球体：每三角形 9 个 float（3 顶点 × xyz）。 */
        public final float[] ballPos;
        /** 冠层颜色：每三角形 12 个 float（3 顶点 × rgba）。 */
        public final float[] ballCol;
        public final int ballTris;
        public final int branches;
        public final int tips;
        public final int balls;
        /** 实际顶高与最大水平半径。 */
        public final float top;
        public final float spread;

        private Baked(float[] tubePos, float[] tubeCol, int tubeQuads,
                      float[] ballPos, float[] ballCol, int ballTris,
                      int branches, int tips, int balls, float top, float spread) {
            this.tubePos = tubePos;
            this.tubeCol = tubeCol;
            this.tubeQuads = tubeQuads;
            this.ballPos = ballPos;
            this.ballCol = ballCol;
            this.ballTris = ballTris;
            this.branches = branches;
            this.tips = tips;
            this.balls = balls;
            this.top = top;
            this.spread = spread;
        }
    }

    // ------------------------------------------------------------------ 主流程

    /** 烘焙一棵树。耗时在几十毫秒量级，只该在首次渲染时调用一次。 */
    public static Baked bake(Params p) {
        Random rnd = new Random(p.seed);

        // 1. 骨架
        List<Branch> branches = new ArrayList<>();
        grow(branches, rnd, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, p.trunkLen, p.trunkRadius, 0, p);

        // 2. 扫掠成管
        List<float[]> tubePos = new ArrayList<>();
        List<float[]> tubeCol = new ArrayList<>();
        List<Float> tubeDist = new ArrayList<>();
        for (Branch b : branches) {
            int sides = b.depth == 0 ? 10 : (b.depth <= 2 ? 7 : (b.depth <= 3 ? 5 : 4));
            tube(tubePos, tubeCol, tubeDist, b.pts, sides, 1.0f, p);
        }

        // 3. 板根
        for (int i = 0; i < p.rootCount; i++) {
            tube(tubePos, tubeCol, tubeDist, root(rnd, i, p.rootCount, p), 8, p.rootFin, p);
        }

        // 4. 冠层花云
        List<Triangle> tris = new ArrayList<>();
        List<Float> triDist = new ArrayList<>();
        int balls = cloud(tris, triDist, rnd, p);

        int tips = 0;
        for (Branch b : branches) {
            if (b.depth >= p.depth) {
                tips++;
            }
        }

        float top = 1.0f;
        float spread = 1.0f;
        for (float[] q : tubePos) {
            for (int k = 0; k < 4; k++) {
                top = Math.max(top, q[k * 3 + 1]);
                spread = Math.max(spread, (float) Math.sqrt(q[k * 3] * q[k * 3] + q[k * 3 + 2] * q[k * 3 + 2]));
            }
        }
        for (Triangle t : tris) {
            for (int k = 0; k < 3; k++) {
                top = Math.max(top, t.p[k * 3 + 1]);
                spread = Math.max(spread, (float) Math.sqrt(t.p[k * 3] * t.p[k * 3] + t.p[k * 3 + 2] * t.p[k * 3 + 2]));
            }
        }

        return new Baked(
                packQuads(tubePos, tubeDist), packQuadCol(tubeCol, tubeDist), tubePos.size(),
                packTris(tris, triDist), packTriCol(tris, triDist), tris.size(),
                branches.size(), tips, balls, top, spread);
    }

    // ------------------------------------------------------------------ 分形骨架

    /** 一条枝条：带半径的点序列。点格式 {x, y, z, radius}。 */
    private static final class Branch {
        final List<float[]> pts = new ArrayList<>();
        int depth;
    }

    /** 递归长枝。每小段单独扰动才能弯得自然；那一点点固定 +y 是对称破缺。 */
    private static void grow(List<Branch> out, Random rnd,
                             float x, float y, float z,
                             float dx, float dy, float dz,
                             float len, float radius, int depth, Params p) {
        if (depth > p.depth || len < 1.4f || radius < 0.05f) {
            return;
        }
        Branch b = new Branch();
        b.depth = depth;
        int steps = depth == 0 ? 5 : 4;
        float step = len / steps;
        for (int i = 0; i <= steps; i++) {
            float rr = radius;
            if (depth == 0) {
                rr = radius * (1.0f + p.rootFlare * (float) Math.exp(-y / p.rootFalloff));
            }
            b.pts.add(new float[]{x, y, z, rr});
            if (i == steps) {
                break;
            }
            dx += (rnd.nextFloat() - 0.5f) * 0.22f;
            dy += (rnd.nextFloat() - 0.5f) * 0.10f + 0.06f;
            dz += (rnd.nextFloat() - 0.5f) * 0.22f;
            float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (l < 1.0E-4f) {
                dx = 0.0f;
                dy = 1.0f;
                dz = 0.0f;
                l = 1.0f;
            }
            dx /= l;
            dy /= l;
            dz /= l;
            float nx = x + dx * step;
            float ny = y + dy * step;
            float nz = z + dz * step;
            if (depth == 0) {
                float sway = (float) Math.sin((i + 1.0f) / (steps + 1.0f) * Math.PI) * p.lean;
                nx += sway * step * 0.6f;
                nz += sway * step * 0.35f;
            }
            if (ny < 0.0f) {
                ny = 0.0f;
            }
            x = nx;
            y = ny;
            z = nz;
            radius *= depth == 0 ? p.trunkTaper : 0.95f;
        }
        out.add(b);

        float[] u = new float[3];
        float[] v = new float[3];
        basis(dx, dy, dz, u, v);

        // 主干只分 4 根主枝，主枝分 3，其余 2 —— 层次少才像树，多了像珊瑚
        int children = depth == 0 ? 4 : (depth == 1 ? 3 : 2);
        float center = depth == 0 ? p.mainAngle : p.subAngle;
        for (int c = 0; c < children; c++) {
            double roll = c / (double) children * TAU + rnd.nextGaussian() * 0.20;
            double angle = Math.toRadians(center + (rnd.nextFloat() - 0.5f) * 2.0 * p.angleJitter);
            double ca = Math.cos(angle);
            double sa = Math.sin(angle);
            double cr = Math.cos(roll) * sa;
            double sr = Math.sin(roll) * sa;
            float ndx = (float) (dx * ca + u[0] * cr + v[0] * sr);
            float ndy = (float) (dy * ca + u[1] * cr + v[1] * sr);
            float ndz = (float) (dz * ca + u[2] * cr + v[2] * sr);
            // 枝条不许朝下长：夹住竖直分量，深度越大越接近水平，正好是伞面
            if (ndy < 0.10f) {
                ndy = 0.10f;
                float nl = (float) Math.sqrt(ndx * ndx + ndy * ndy + ndz * ndz);
                ndx /= nl;
                ndy /= nl;
                ndz /= nl;
            }
            float nrad = radius * (depth == 0 ? p.trunkToBranchRadius : p.radRatio);
            grow(out, rnd, x, y, z, ndx, ndy, ndz,
                    len * p.lenRatio * (0.90f + rnd.nextFloat() * 0.20f),
                    nrad, depth + 1, p);
        }
    }

    // ------------------------------------------------------------------ 板根

    /** 一条板根：从树干内部出发，向下向外弯到地面。径向 s^0.85、竖向 (1-s)^1.7。 */
    private static List<float[]> root(Random rnd, int index, int count, Params p) {
        float baseAngle = index / (float) count * TAU + (rnd.nextFloat() - 0.5f) * 0.30f;
        float len = p.rootLength * (0.78f + rnd.nextFloat() * 0.44f);
        float startH = p.rootStartHeight * (0.8f + rnd.nextFloat() * 0.4f);
        float r0 = p.trunkRadius * 0.5f;
        float phase = rnd.nextFloat() * TAU;
        int steps = 12;

        List<float[]> pts = new ArrayList<>(steps);
        for (int i = 0; i <= steps; i++) {
            float s = i / (float) steps;
            float rad = r0 + (len - r0) * (float) Math.pow(s, 0.85f);
            float sway = (float) Math.sin(s * Math.PI * 1.5f + phase) * 0.7f * s;
            float ang = baseAngle + sway * 0.05f;
            float x = (float) Math.cos(ang) * rad;
            float z = (float) Math.sin(ang) * rad;
            float y = startH * (float) Math.pow(1.0f - s, 1.7f) + 0.35f;
            float r = lerp(1.95f, 0.55f, (float) Math.pow(s, 0.65f));
            pts.add(new float[]{x, y, z, r});
        }
        return pts;
    }

    // ------------------------------------------------------------------ 扫掠管

    /**
     * 沿点序列扫一个锥形管。环朝向用平行传输（上一切线→当前切线的最小旋转）搬过来，
     * 否则每段独立用 basis() 会让管面出现螺旋扭曲。
     */
    private static void tube(List<float[]> outPos, List<float[]> outCol, List<Float> outDist,
                             List<float[]> pts, int sides, float fin, Params p) {
        int n = pts.size();
        if (n < 2 || sides < 3) {
            return;
        }
        float[][] ring = new float[n][sides * 3];
        float[][] nrm = new float[n][sides * 3];

        float[] u = new float[3];
        float[] v = new float[3];
        boolean init = false;
        float ptx = 0.0f;
        float pty = 0.0f;
        float ptz = 0.0f;

        for (int i = 0; i < n; i++) {
            int i0 = Math.max(0, i - 1);
            int i1 = Math.min(n - 1, i + 1);
            float tx = pts.get(i1)[0] - pts.get(i0)[0];
            float ty = pts.get(i1)[1] - pts.get(i0)[1];
            float tz = pts.get(i1)[2] - pts.get(i0)[2];
            float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1.0E-5f) {
                tx = 0.0f;
                ty = 1.0f;
                tz = 0.0f;
            } else {
                tx /= tl;
                ty /= tl;
                tz /= tl;
            }
            if (!init) {
                basis(tx, ty, tz, u, v);
                init = true;
            } else {
                float cx = pty * tz - ptz * ty;
                float cy = ptz * tx - ptx * tz;
                float cz = ptx * ty - pty * tx;
                float cl = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                float dot = clamp(ptx * tx + pty * ty + ptz * tz, -1.0f, 1.0f);
                if (cl > 1.0E-5f) {
                    float ang = (float) Math.acos(dot);
                    rotate(u, cx / cl, cy / cl, cz / cl, ang);
                    rotate(v, cx / cl, cy / cl, cz / cl, ang);
                }
                float du = u[0] * tx + u[1] * ty + u[2] * tz;
                u[0] -= tx * du;
                u[1] -= ty * du;
                u[2] -= tz * du;
                float ul = (float) Math.sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2]);
                if (ul < 1.0E-5f) {
                    basis(tx, ty, tz, u, v);
                } else {
                    u[0] /= ul;
                    u[1] /= ul;
                    u[2] /= ul;
                }
                v[0] = ty * u[2] - tz * u[1];
                v[1] = tz * u[0] - tx * u[2];
                v[2] = tx * u[1] - ty * u[0];
            }
            ptx = tx;
            pty = ty;
            ptz = tz;

            float r = pts.get(i)[3];
            float px = pts.get(i)[0];
            float py = pts.get(i)[1];
            float pz = pts.get(i)[2];
            for (int k = 0; k < sides; k++) {
                float ang = k * TAU / sides;
                float ca = (float) Math.cos(ang);
                float sa = (float) Math.sin(ang);
                float ox = u[0] * ca + v[0] * sa;
                float oy = u[1] * ca + v[1] * sa;
                float oz = u[2] * ca + v[2] * sa;
                ring[i][k * 3] = px + ox * r;
                ring[i][k * 3 + 1] = py + oy * r * fin;
                ring[i][k * 3 + 2] = pz + oz * r;
                float nx = ox;
                float ny = oy * fin;
                float nz = oz;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nrm[i][k * 3] = nx / nl;
                nrm[i][k * 3 + 1] = ny / nl;
                nrm[i][k * 3 + 2] = nz / nl;
            }
        }

        for (int i = 0; i < n - 1; i++) {
            for (int k = 0; k < sides; k++) {
                int k2 = (k + 1) % sides;
                float[] qp = new float[12];
                float[] qc = new float[12];
                put(qp, 0, ring[i], k);
                put(qp, 3, ring[i], k2);
                put(qp, 6, ring[i + 1], k2);
                put(qp, 9, ring[i + 1], k);
                shade(qc, 0, qp, 0, nrm[i], k, p);
                shade(qc, 3, qp, 3, nrm[i], k2, p);
                shade(qc, 6, qp, 6, nrm[i + 1], k2, p);
                shade(qc, 9, qp, 9, nrm[i + 1], k, p);
                outPos.add(qp);
                outCol.add(qc);
                outDist.add(distOf(qp, 4, 3));
            }
        }
    }

    private static void put(float[] quad, int off, float[] ring, int k) {
        quad[off] = ring[k * 3];
        quad[off + 1] = ring[k * 3 + 1];
        quad[off + 2] = ring[k * 3 + 2];
    }

    /** 顶点色 = 高度基色 × 点光源明暗（光源在树干中段）。 */
    private static void shade(float[] out, int off, float[] posQuad, int posOff,
                              float[] normal, int k, Params p) {
        float vx = posQuad[posOff];
        float vy = posQuad[posOff + 1];
        float vz = posQuad[posOff + 2];
        float lx = -vx;
        float ly = p.lightHeight - vy;
        float lz = -vz;
        float ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        float d = 0.5f;
        if (ll > 1.0E-4f) {
            d = normal[k * 3] * (lx / ll) + normal[k * 3 + 1] * (ly / ll) + normal[k * 3 + 2] * (lz / ll);
        }
        float shade = 0.62f + 0.38f * clamp01(0.5f + 0.5f * d);
        float[] base = gradient(clamp01(vy / 40.0f));
        out[off] = clamp01(base[0] * shade);
        out[off + 1] = clamp01(base[1] * shade);
        out[off + 2] = clamp01(base[2] * shade);
    }

    // ------------------------------------------------------------------ 冠层花云

    /** 一个三角形：位置 9 float + 颜色 12 float。 */
    private static final class Triangle {
        final float[] p = new float[9];
        final float[] c = new float[12];
    }

    /**
     * 在椭球里撒球体，堆成蓬松花云，返回球体数量。
     *
     * <p>撒点用「抖动晶格」而不是纯随机：纯随机会出现空隙与结块，抖动晶格既均匀又有机。
     * 椭球上下的竖直半径分开（{@link Params#cloudRYTop}/{@link Params#cloudRYBot}），
     * 下半更扁就是参考图那种伞底。</p>
     */
    private static int cloud(List<Triangle> out, List<Float> dist, Random rnd, Params p) {
        float[][] sphere = sphereVerts();
        int[] tri = sphereTris();
        int n = (int) Math.ceil(p.cloudRX / p.cloudSpacing);
        int count = 0;

        for (int ix = -n; ix <= n; ix++) {
            for (int iz = -n; iz <= n; iz++) {
                for (int iy = -n; iy <= n; iy++) {
                    float x = (ix + (rnd.nextFloat() - 0.5f) * 0.75f) * p.cloudSpacing;
                    float z = (iz + (rnd.nextFloat() - 0.5f) * 0.75f) * p.cloudSpacing;
                    float yOff = (iy + (rnd.nextFloat() - 0.5f) * 0.75f) * p.cloudSpacing;
                    float ry = yOff >= 0.0f ? p.cloudRYTop : p.cloudRYBot;
                    float y = p.cloudCY + yOff;
                    float e = (x / p.cloudRX) * (x / p.cloudRX)
                            + (yOff / ry) * (yOff / ry)
                            + (z / p.cloudRX) * (z / p.cloudRX);
                    if (e > 1.0f) {
                        continue;
                    }
                    // 树干正上方也留一点空，让主枝从云里穿出来能被看见
                    if (Math.abs(x) < 3.0f && Math.abs(z) < 3.0f && yOff < 2.0f) {
                        continue;
                    }
                    float rr = (float) Math.sqrt(e);
                    float radius = lerp(p.cloudBallMax, p.cloudBallMin, rr) * (0.82f + rnd.nextFloat() * 0.36f);
                    // 中心近白、外缘偏粉
                    float[] col = cloudColor(rr);
                    ball(out, dist, sphere, tri, x, y, z, radius, col, p);
                    count++;
                }
            }
        }
        return count;
    }

    private static float[] cloudColor(float edge) {
        float k = (float) Math.pow(clamp01(edge), 0.7f);
        return new float[]{
                lerp(1.00f, 1.00f, k),
                lerp(0.94f, 0.66f, k),
                lerp(0.95f, 0.80f, k)};
    }

    /** 把一个球体写进三角形缓冲。每个顶点单独算明暗，球才有体积。 */
    private static void ball(List<Triangle> out, List<Float> dist,
                             float[][] sphere, int[] tri,
                             float cx, float cy, float cz, float r, float[] col, Params p) {
        for (int i = 0; i < tri.length; i += 3) {
            Triangle t = new Triangle();
            for (int k = 0; k < 3; k++) {
                int vi = tri[i + k];
                float nx = sphere[vi][0];
                float ny = sphere[vi][1];
                float nz = sphere[vi][2];
                float vx = cx + nx * r;
                float vy = cy + ny * r;
                float vz = cz + nz * r;
                t.p[k * 3] = vx;
                t.p[k * 3 + 1] = vy;
                t.p[k * 3 + 2] = vz;

                float lx = -vx;
                float ly = p.lightHeight - vy;
                float lz = -vz;
                float ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
                float d = ll > 1.0E-4f ? (nx * lx + ny * ly + nz * lz) / ll : 0.0f;
                float shade = 0.70f + 0.30f * clamp01(0.5f + 0.5f * d);
                t.c[k * 4] = clamp01(col[0] * shade);
                t.c[k * 4 + 1] = clamp01(col[1] * shade);
                t.c[k * 4 + 2] = clamp01(col[2] * shade);
                t.c[k * 4 + 3] = 0.90f;
            }
            out.add(t);
            dist.add(distOf(t.p, 3, 3));
        }
    }

    // ------------------------------------------------------------------ 单位球

    private static float[][] sphereVerts;
    private static int[] sphereTris;

    /** 二十面体细分后的单位球顶点方向。首次调用时构建，之后复用。 */
    private static float[][] sphereVerts() {
        buildSphere();
        return sphereVerts;
    }

    /** 与 {@link #sphereVerts()} 配对的三角形面表，每三个 int 一个面。 */
    private static int[] sphereTris() {
        buildSphere();
        return sphereTris;
    }

    /**
     * 只做一次 1 级细分（80 面）：0 级是 20 面，看着像钻石；2 级是 320 面，
     * 几百个球叠起来顶点数会翻到六位数。
     */
    private static void buildSphere() {
        if (sphereVerts == null) {
            float t = (float) ((1.0 + Math.sqrt(5.0)) / 2.0);
            List<float[]> base = new ArrayList<>();
            float[][] v = {
                    {-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0},
                    {0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t},
                    {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
            for (float[] a : v) {
                base.add(normalize(a[0], a[1], a[2]));
            }
            List<int[]> faces = new ArrayList<>();
            for (int i = 0; i < RAW_FACES.length; i += 3) {
                faces.add(new int[]{RAW_FACES[i], RAW_FACES[i + 1], RAW_FACES[i + 2]});
            }
            for (int s = 0; s < 1; s++) {
                List<int[]> next = new ArrayList<>();
                for (int[] f : faces) {
                    int a = f[0];
                    int b = f[1];
                    int c = f[2];
                    int ab = midpoint(base, a, b);
                    int bc = midpoint(base, b, c);
                    int ca = midpoint(base, c, a);
                    next.add(new int[]{a, ab, ca});
                    next.add(new int[]{b, bc, ab});
                    next.add(new int[]{c, ca, bc});
                    next.add(new int[]{ab, bc, ca});
                }
                faces = next;
            }
            sphereVerts = base.toArray(new float[0][]);
            sphereTris = new int[faces.size() * 3];
            for (int i = 0; i < faces.size(); i++) {
                System.arraycopy(faces.get(i), 0, sphereTris, i * 3, 3);
            }
        }
    }

    private static final int[] RAW_FACES = {
            0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11,
            1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8,
            3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9,
            4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1};

    /** 取 a、b 的中点并归一化到单位球，返回新顶点的下标。 */
    private static int midpoint(List<float[]> verts, int a, int b) {
        float[] va = verts.get(a);
        float[] vb = verts.get(b);
        float x = (va[0] + vb[0]) * 0.5f;
        float y = (va[1] + vb[1]) * 0.5f;
        float z = (va[2] + vb[2]) * 0.5f;
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        verts.add(new float[]{x / l, y / l, z / l});
        return verts.size() - 1;
    }

    private static float[] normalize(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    // ------------------------------------------------------------------ 颜色

    /** 高度 t∈[0,1] → 象牙白 → 粉 → 浅粉。 */
    private static float[] gradient(float t) {
        if (t < 0.28f) {
            float k = t / 0.28f;
            return new float[]{1.0f, lerp(0.97f, 0.88f, k), lerp(0.93f, 0.90f, k)};
        }
        float k = (t - 0.28f) / 0.72f;
        if (k < 0.60f) {
            float j = k / 0.60f;
            return new float[]{1.0f, lerp(0.88f, 0.72f, j), lerp(0.90f, 0.82f, j)};
        }
        float j = (k - 0.60f) / 0.40f;
        return new float[]{1.0f, lerp(0.72f, 0.80f, j), lerp(0.82f, 0.90f, j)};
    }

    // ------------------------------------------------------------------ 打包

    private static float[] packQuads(List<float[]> quads, List<Float> dist) {
        if (quads.isEmpty()) {
            return new float[0];
        }
        Integer[] order = order(dist);
        float[] out = new float[quads.size() * 12];
        for (int i = 0; i < order.length; i++) {
            System.arraycopy(quads.get(order[i]), 0, out, i * 12, 12);
        }
        return out;
    }

    private static float[] packQuadCol(List<float[]> cols, List<Float> dist) {
        if (cols.isEmpty()) {
            return new float[0];
        }
        Integer[] order = order(dist);
        float[] out = new float[cols.size() * 12];
        for (int i = 0; i < order.length; i++) {
            System.arraycopy(cols.get(order[i]), 0, out, i * 12, 12);
        }
        return out;
    }

    private static float[] packTris(List<Triangle> tris, List<Float> dist) {
        if (tris.isEmpty()) {
            return new float[0];
        }
        Integer[] order = order(dist);
        float[] out = new float[tris.size() * 9];
        for (int i = 0; i < order.length; i++) {
            System.arraycopy(tris.get(order[i]).p, 0, out, i * 9, 9);
        }
        return out;
    }

    private static float[] packTriCol(List<Triangle> tris, List<Float> dist) {
        if (tris.isEmpty()) {
            return new float[0];
        }
        Integer[] order = order(dist);
        float[] out = new float[tris.size() * 12];
        for (int i = 0; i < order.length; i++) {
            System.arraycopy(tris.get(order[i]).c, 0, out, i * 12, 12);
        }
        return out;
    }

    private static Integer[] order(List<Float> dist) {
        Integer[] order = new Integer[dist.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Float.compare(dist.get(a), dist.get(b)));
        return order;
    }

    /** 一组点的形心到原点距离（顶点数 / 每点 float 数由调用方给出）。 */
    private static float distOf(float[] arr, int verts, int stride) {
        float cx = 0.0f;
        float cy = 0.0f;
        float cz = 0.0f;
        for (int k = 0; k < verts; k++) {
            cx += arr[k * stride];
            cy += arr[k * stride + 1];
            cz += arr[k * stride + 2];
        }
        cx /= verts;
        cy /= verts;
        cz /= verts;
        return (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
    }

    // ------------------------------------------------------------------ 小工具

    private static void basis(float dx, float dy, float dz, float[] u, float[] v) {
        float ax = Math.abs(dy) < 0.9f ? 0.0f : 1.0f;
        float ay = Math.abs(dy) < 0.9f ? 1.0f : 0.0f;
        float az = 0.0f;
        float ux = ay * dz - az * dy;
        float uy = az * dx - ax * dz;
        float uz = ax * dy - ay * dx;
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (ul < 1.0E-4f) {
            ux = 1.0f;
            uy = 0.0f;
            uz = 0.0f;
            ul = 1.0f;
        }
        u[0] = ux / ul;
        u[1] = uy / ul;
        u[2] = uz / ul;
        v[0] = dy * u[2] - dz * u[1];
        v[1] = dz * u[0] - dx * u[2];
        v[2] = dx * u[1] - dy * u[0];
    }

    private static void rotate(float[] o, float ax, float ay, float az, float ang) {
        float c = (float) Math.cos(ang);
        float s = (float) Math.sin(ang);
        float x = o[0];
        float y = o[1];
        float z = o[2];
        float dot = x * ax + y * ay + z * az;
        float cx = ay * z - az * y;
        float cy = az * x - ax * z;
        float cz = ax * y - ay * x;
        o[0] = x * c + cx * s + ax * dot * (1.0f - c);
        o[1] = y * c + cy * s + ay * dot * (1.0f - c);
        o[2] = z * c + cz * s + az * dot * (1.0f - c);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
