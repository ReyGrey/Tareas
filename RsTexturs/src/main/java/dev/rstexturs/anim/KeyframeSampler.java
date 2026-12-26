package dev.rstexturs.anim;

import dev.rstexturs.model.BbAnimation;
import dev.rstexturs.model.BbKeyframe;
import java.util.List;
import org.joml.Vector3f;

public final class KeyframeSampler {
    private KeyframeSampler() {
    }

    public static Vector3f sample(List<BbKeyframe> keyframes, float timeSec, float animLengthSec, BbAnimation.LoopMode loopMode, Vector3f defaultValue) {
        if (keyframes != null && !keyframes.isEmpty()) {
            if (keyframes.size() == 1) {
                return evalExpr(keyframes.get(0).getPostValue(), timeSec, animLengthSec);
            }

            BbKeyframe first = keyframes.get(0);
            if (timeSec <= first.getTimeSec()) {
                return evalExpr(first.getPreValue(), timeSec, animLengthSec);
            }

            int lastIdx = keyframes.size() - 1;
            BbKeyframe last = keyframes.get(lastIdx);
            if (timeSec >= last.getTimeSec()) {
                return evalExpr(last.getPostValue(), timeSec, animLengthSec);
            }

            int lo = 0;
            int hi = lastIdx;

            while (lo + 1 < hi) {
                int mid = lo + hi >>> 1;
                if (keyframes.get(mid).getTimeSec() <= timeSec) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }

            BbKeyframe k1 = keyframes.get(lo);
            BbKeyframe k2 = keyframes.get(lo + 1);
            float dt = k2.getTimeSec() - k1.getTimeSec();
            if (dt <= 1.0E-6F) {
                return evalExpr(k2.getPostValue(), timeSec, animLengthSec);
            }

            float alpha = (timeSec - k1.getTimeSec()) / dt;
            Vector3f v1 = evalExpr(k1.getPostValue(), timeSec, animLengthSec);
            Vector3f v2 = evalExpr(k2.getPreValue(), timeSec, animLengthSec);

            return switch (k1.getInterpolation()) {
                case STEP -> v1;
                case LINEAR -> new Vector3f(v1).lerp(v2, alpha);
                case BEZIER -> sampleBezier(k1, k2, v1, v2, timeSec);
                case CATMULLROM -> sampleCatmullRom(keyframes, lo, v1, v2, alpha, timeSec, animLengthSec, loopMode);
            };
        } else {
            return new Vector3f(defaultValue);
        }
    }

    private static Vector3f sampleCatmullRom(
        List<BbKeyframe> keyframes, int idx1, Vector3f p1, Vector3f p2, float u, float timeSec, float animLengthSec, BbAnimation.LoopMode loopMode
    ) {
        int n = keyframes.size();
        Vector3f p0;
        if (idx1 > 0) {
            p0 = evalExpr(keyframes.get(idx1 - 1).getPostValue(), timeSec, animLengthSec);
        } else if (loopMode == BbAnimation.LoopMode.LOOP && n >= 3) {
            p0 = evalExpr(keyframes.get(n - 2).getPostValue(), timeSec, animLengthSec);
        } else {
            p0 = new Vector3f(p1).mul(2.0F).sub(p2);
        }

        Vector3f p3;
        if (idx1 + 2 < n) {
            p3 = evalExpr(keyframes.get(idx1 + 2).getPreValue(), timeSec, animLengthSec);
        } else if (loopMode == BbAnimation.LoopMode.LOOP && n >= 3) {
            p3 = evalExpr(keyframes.get(1).getPreValue(), timeSec, animLengthSec);
        } else {
            p3 = new Vector3f(p2).mul(2.0F).sub(p1);
        }

        float u2 = u * u;
        float u3 = u2 * u;
        float x = catmullScalar(p0.x, p1.x, p2.x, p3.x, u, u2, u3);
        float y = catmullScalar(p0.y, p1.y, p2.y, p3.y, u, u2, u3);
        float z = catmullScalar(p0.z, p1.z, p2.z, p3.z, u, u2, u3);
        return new Vector3f(x, y, z);
    }

    private static float catmullScalar(float p0, float p1, float p2, float p3, float u, float u2, float u3) {
        return 0.5F * (2.0F * p1 + (-p0 + p2) * u + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * u2 + (-p0 + 3.0F * p1 - 3.0F * p2 + p3) * u3);
    }

    private static Vector3f sampleBezier(BbKeyframe k1, BbKeyframe k2, Vector3f v1, Vector3f v2, float timeSec) {
        float t1 = k1.getTimeSec();
        float t2 = k2.getTimeSec();
        Vector3f brT = k1.getBezierRightTime();
        Vector3f brV = k1.getBezierRightValue();
        Vector3f blT = k2.getBezierLeftTime();
        Vector3f blV = k2.getBezierLeftValue();
        return new Vector3f(
            evalBezierAxis(t1, v1.x, t1 + brT.x, v1.x + brV.x, t2 + blT.x, v2.x + blV.x, t2, v2.x, timeSec),
            evalBezierAxis(t1, v1.y, t1 + brT.y, v1.y + brV.y, t2 + blT.y, v2.y + blV.y, t2, v2.y, timeSec),
            evalBezierAxis(t1, v1.z, t1 + brT.z, v1.z + brV.z, t2 + blT.z, v2.z + blV.z, t2, v2.z, timeSec)
        );
    }

    private static float evalBezierAxis(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, float targetX) {
        float cx1 = Math.max(x0, Math.min(x3, x1));
        float cx2 = Math.max(x0, Math.min(x3, x2));
        float lo = 0.0F;
        float hi = 1.0F;
        float u = (targetX - x0) / Math.max(1.0E-6F, x3 - x0);

        for (int i = 0; i < 16; i++) {
            float x = cubicBezier(x0, cx1, cx2, x3, u);
            float err = x - targetX;
            if (Math.abs(err) < 1.0E-4F) {
                break;
            }

            if (err < 0.0F) {
                lo = u;
            } else {
                hi = u;
            }

            u = 0.5F * (lo + hi);
        }

        return cubicBezier(y0, y1, y2, y3, u);
    }

    private static float cubicBezier(float p0, float p1, float p2, float p3, float u) {
        float inv = 1.0F - u;
        return inv * inv * inv * p0 + 3.0F * inv * inv * u * p1 + 3.0F * inv * u * u * p2 + u * u * u * p3;
    }

    private static Vector3f evalExpr(BbKeyframe.ExprVec3 vec, float animTimeSec, float animLengthSec) {
        return vec.constant()
            ? new Vector3f(vec.xConst(), vec.yConst(), vec.zConst())
            : new Vector3f(
                MolangEvaluator.eval(vec.xExpr(), animTimeSec, animLengthSec),
                MolangEvaluator.eval(vec.yExpr(), animTimeSec, animLengthSec),
                MolangEvaluator.eval(vec.zExpr(), animTimeSec, animLengthSec)
            );
    }
}
