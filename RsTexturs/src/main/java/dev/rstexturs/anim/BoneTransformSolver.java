package dev.rstexturs.anim;

import dev.rstexturs.model.BbAnimation;
import dev.rstexturs.model.BbBone;
import dev.rstexturs.model.BbCube;
import dev.rstexturs.model.BbModel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BoneTransformSolver {
    private static final float MIN_CUBE_SCALE = 1.0E-4F;
    private static final Vector3f ZERO = new Vector3f(0.0F, 0.0F, 0.0F);
    private static final Vector3f ONE = new Vector3f(1.0F, 1.0F, 1.0F);

    private BoneTransformSolver() {
    }

    public static Map<String, DisplayTransform> solvePose(BbModel model, BbAnimation animation, float timeSec, Map<String, Boolean> blockDisplayCubes) {
        Map<String, DisplayTransform> out = new LinkedHashMap<>();
        solveRecursive(model.getRootBones(), ZERO, new Matrix4f(), animation, timeSec, blockDisplayCubes, out);
        return out;
    }

    private static void solveRecursive(
        List<BbBone> bones,
        Vector3f parentOriginPx,
        Matrix4f parentMatrixPx,
        BbAnimation animation,
        float timeSec,
        Map<String, Boolean> blockDisplayCubes,
        Map<String, DisplayTransform> out
    ) {
        for (BbBone bone : bones) {
            Vector3f boneOrigin = bone.getOrigin();
            Vector3f relOrigin = new Vector3f(boneOrigin).sub(parentOriginPx);
            Vector3f animPos = ZERO;
            Vector3f animRot = ZERO;
            Vector3f animScale = ONE;
            boolean quatInterp = false;
            if (animation != null) {
                BbAnimation.BoneTimeline tl = animation.findTimeline(bone.getUuid(), bone.getName());
                if (tl != null) {
                    quatInterp = tl.quaternionInterpolation();
                    float len = animation.getLengthSec();
                    BbAnimation.LoopMode loop = animation.getLoopMode();
                    animPos = KeyframeSampler.sample(tl.position(), timeSec, len, loop, ZERO);
                    animRot = KeyframeSampler.sample(tl.rotation(), timeSec, len, loop, ZERO);
                    animScale = KeyframeSampler.sample(tl.scale(), timeSec, len, loop, ONE);
                }
            }

            Vector3f restRot = bone.getRotationDeg();
            Matrix4f boneMat = new Matrix4f(parentMatrixPx).translate(relOrigin.x + animPos.x, relOrigin.y + animPos.y, relOrigin.z + animPos.z);
            if (quatInterp) {
                Quaternionf qRest = zyxDeg(restRot);
                Quaternionf qAnim = zyxDeg(animRot);
                boneMat.rotate(qRest.mul(qAnim));
            } else {
                Vector3f totalRot = new Vector3f(restRot).add(animRot);
                boneMat.rotateZ((float)Math.toRadians(totalRot.z)).rotateY((float)Math.toRadians(totalRot.y)).rotateX((float)Math.toRadians(totalRot.x));
            }

            boneMat.scale(animScale.x, animScale.y, animScale.z);

            for (BbCube cube : bone.getCubes()) {
                boolean useBlockDisplay = blockDisplayCubes != null && Boolean.TRUE.equals(blockDisplayCubes.get(cube.getUuid()));
                DisplayTransform dt = solveCube(cube, boneOrigin, boneMat, useBlockDisplay);
                out.put(cube.getUuid(), dt);
            }

            solveRecursive(bone.getChildren(), boneOrigin, boneMat, animation, timeSec, blockDisplayCubes, out);
        }
    }

    private static DisplayTransform solveCube(BbCube cube, Vector3f parentOriginPx, Matrix4f boneMatPx, boolean blockDisplay) {
        Vector3f cubeOrigin = cube.getOrigin();
        Vector3f relCubeOrigin = new Vector3f(cubeOrigin).sub(parentOriginPx);
        Vector3f cubeRot = cube.getRotationDeg();
        Vector3f cubeCenterPx = cube.getCenterPixels();
        Vector3f centerOffsetFromPivot = cubeCenterPx.sub(cubeOrigin);
        Vector3f sizePx = cube.getSizePixels();
        Matrix4f cubeCenterMatPx = new Matrix4f(boneMatPx)
            .translate(relCubeOrigin)
            .rotateZ((float)Math.toRadians(cubeRot.z))
            .rotateY((float)Math.toRadians(cubeRot.y))
            .rotateX((float)Math.toRadians(cubeRot.x))
            .translate(centerOffsetFromPivot);
        Vector3f translationBlocks = cubeCenterMatPx.getTranslation(new Vector3f()).div(16.0F);
        float sx = Math.max(1.0E-4F, sizePx.x / (blockDisplay ? 16.0F : 8.0F));
        float sy = Math.max(1.0E-4F, sizePx.y / (blockDisplay ? 16.0F : 8.0F));
        float sz = Math.max(1.0E-4F, sizePx.z / (blockDisplay ? 16.0F : 8.0F));
        Matrix3f linear = new Matrix3f();
        cubeCenterMatPx.get3x3(linear);
        linear.scale(sx, sy, sz);
        if (blockDisplay) {
            Vector3f cornerShift = new Vector3f(-0.5F, -0.5F, -0.5F).mul(linear);
            translationBlocks.add(cornerShift);
        }

        return decomposeAffine(translationBlocks, linear);
    }

    static DisplayTransform decomposeAffine(Vector3f translation, Matrix3f a) {
        Vector3f c0 = new Vector3f(a.m00, a.m01, a.m02);
        Vector3f c1 = new Vector3f(a.m10, a.m11, a.m12);
        Vector3f c2 = new Vector3f(a.m20, a.m21, a.m22);
        float len0 = c0.length();
        float len1 = c1.length();
        float len2 = c2.length();
        if (len0 > 1.0E-6F && len1 > 1.0E-6F && len2 > 1.0E-6F) {
            Vector3f u0 = new Vector3f(c0).div(len0);
            Vector3f u1 = new Vector3f(c1).div(len1);
            Vector3f u2 = new Vector3f(c2).div(len2);
            float shear = Math.abs(u0.dot(u1)) + Math.abs(u1.dot(u2)) + Math.abs(u0.dot(u2));
            if (shear < 1.0E-4F) {
                float det = new Matrix3f(u0, u1, u2).determinant();
                if (det < 0.0F) {
                    u0.negate();
                    len0 = -len0;
                }

                Quaternionf leftRot = rotationMatrixToQuat(u0, u1, u2);
                return new DisplayTransform(translation, leftRot, new Vector3f(len0, len1, len2), new Quaternionf());
            }
        }

        return svdDecompose(translation, a);
    }

    private static DisplayTransform svdDecompose(Vector3f translation, Matrix3f a) {
        double[][] g = new double[3][3];
        double[][] am = new double[][]{{a.m00, a.m10, a.m20}, {a.m01, a.m11, a.m21}, {a.m02, a.m12, a.m22}};

        for (int i = 0; i < 3; i++) {
            for (int j = i; j < 3; j++) {
                double sum = 0.0;

                for (int k = 0; k < 3; k++) {
                    sum += am[k][i] * am[k][j];
                }

                g[i][j] = sum;
                g[j][i] = sum;
            }
        }

        double[][] v = new double[][]{{1.0, 0.0, 0.0}, {0.0, 1.0, 0.0}, {0.0, 0.0, 1.0}};

        for (int sweep = 0; sweep < 15; sweep++) {
            for (int p = 0; p < 2; p++) {
                for (int q = p + 1; q < 3; q++) {
                    double gpq = g[p][q];
                    if (!(Math.abs(gpq) < 1.0E-12)) {
                        double tau = (g[q][q] - g[p][p]) / (2.0 * gpq);
                        double t = tau >= 0.0 ? 1.0 / (tau + Math.sqrt(1.0 + tau * tau)) : -1.0 / (-tau + Math.sqrt(1.0 + tau * tau));
                        double c = 1.0 / Math.sqrt(1.0 + t * t);
                        double s = t * c;
                        double gpp = g[p][p];
                        double gqq = g[q][q];
                        g[p][p] = gpp - t * gpq;
                        g[q][q] = gqq + t * gpq;
                        g[p][q] = 0.0;
                        g[q][p] = 0.0;

                        for (int r = 0; r < 3; r++) {
                            if (r != p && r != q) {
                                double grp = g[r][p];
                                double grq = g[r][q];
                                g[r][p] = c * grp - s * grq;
                                g[p][r] = g[r][p];
                                g[r][q] = s * grp + c * grq;
                                g[q][r] = g[r][q];
                            }

                            double vrp = v[r][p];
                            double vrq = v[r][q];
                            v[r][p] = c * vrp - s * vrq;
                            v[r][q] = s * vrp + c * vrq;
                        }
                    }
                }
            }
        }

        double detV = det3(v);
        if (detV < 0.0) {
            v[0][0] = -v[0][0];
            v[1][0] = -v[1][0];
            v[2][0] = -v[2][0];
        }

        double[] sigma = new double[]{Math.sqrt(Math.max(0.0, g[0][0])), Math.sqrt(Math.max(0.0, g[1][1])), Math.sqrt(Math.max(0.0, g[2][2]))};
        Vector3f[] uCols = new Vector3f[3];

        for (int col = 0; col < 3; col++) {
            Vector3f av = new Vector3f(
                (float)(am[0][0] * v[0][col] + am[0][1] * v[1][col] + am[0][2] * v[2][col]),
                (float)(am[1][0] * v[0][col] + am[1][1] * v[1][col] + am[1][2] * v[2][col]),
                (float)(am[2][0] * v[0][col] + am[2][1] * v[1][col] + am[2][2] * v[2][col])
            );
            if (sigma[col] > 1.0E-6) {
                av.div((float)sigma[col]);
            }

            uCols[col] = av;
        }

        orthonormalize(uCols, sigma);
        Quaternionf leftRot = rotationMatrixToQuat(uCols[0], uCols[1], uCols[2]);
        Vector3f vt0 = new Vector3f((float)v[0][0], (float)v[1][0], (float)v[2][0]);
        Vector3f vt1 = new Vector3f((float)v[0][1], (float)v[1][1], (float)v[2][1]);
        Vector3f vt2 = new Vector3f((float)v[0][2], (float)v[1][2], (float)v[2][2]);
        Quaternionf rightRot = rotationMatrixToQuat(vt0, vt1, vt2);
        return new DisplayTransform(translation, leftRot, new Vector3f((float)sigma[0], (float)sigma[1], (float)sigma[2]), rightRot);
    }

    private static void orthonormalize(Vector3f[] u, double[] sigma) {
        if (u[0].lengthSquared() < 1.0E-10F) {
            u[0].set(1.0F, 0.0F, 0.0F);
        } else {
            u[0].normalize();
        }

        u[1].fma(-u[1].dot(u[0]), u[0]);
        if (u[1].lengthSquared() < 1.0E-10F) {
            Vector3f fallback = Math.abs(u[0].x) < 0.9F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 1.0F, 0.0F);
            u[1].set(u[0]).cross(fallback).normalize();
        } else {
            u[1].normalize();
        }

        Vector3f cross = new Vector3f(u[0]).cross(u[1]).normalize();
        if (u[2].lengthSquared() >= 1.0E-10F && u[2].dot(cross) < 0.0F) {
            sigma[2] = -sigma[2];
        }

        u[2].set(cross);
    }

    private static double det3(double[][] m) {
        return m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1])
            - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
            + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
    }

    private static Quaternionf rotationMatrixToQuat(Vector3f c0, Vector3f c1, Vector3f c2) {
        float m00 = c0.x;
        float m01 = c1.x;
        float m02 = c2.x;
        float m10 = c0.y;
        float m11 = c1.y;
        float m12 = c2.y;
        float m20 = c0.z;
        float m21 = c1.z;
        float m22 = c2.z;
        float trace = m00 + m11 + m22;
        float w;
        float x;
        float y;
        float z;
        if (trace > 0.0F) {
            float s = (float)Math.sqrt(trace + 1.0F) * 2.0F;
            w = 0.25F * s;
            x = (m21 - m12) / s;
            y = (m02 - m20) / s;
            z = (m10 - m01) / s;
        } else if (m00 > m11 && m00 > m22) {
            float s = (float)Math.sqrt(1.0F + m00 - m11 - m22) * 2.0F;
            w = (m21 - m12) / s;
            x = 0.25F * s;
            y = (m01 + m10) / s;
            z = (m02 + m20) / s;
        } else if (m11 > m22) {
            float s = (float)Math.sqrt(1.0F + m11 - m00 - m22) * 2.0F;
            w = (m02 - m20) / s;
            x = (m01 + m10) / s;
            y = 0.25F * s;
            z = (m12 + m21) / s;
        } else {
            float s = (float)Math.sqrt(1.0F + m22 - m00 - m11) * 2.0F;
            w = (m10 - m01) / s;
            x = (m02 + m20) / s;
            y = (m12 + m21) / s;
            z = 0.25F * s;
        }

        return new Quaternionf(x, y, z, w).normalize();
    }

    private static Quaternionf zyxDeg(Vector3f deg) {
        return new Quaternionf().rotateZ((float)Math.toRadians(deg.z)).rotateY((float)Math.toRadians(deg.y)).rotateX((float)Math.toRadians(deg.x));
    }
}
