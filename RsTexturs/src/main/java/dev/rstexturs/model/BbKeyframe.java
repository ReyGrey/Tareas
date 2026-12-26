package dev.rstexturs.model;

import org.joml.Vector3f;

public final class BbKeyframe {
    private final BbKeyframe.Channel channel;
    private final float timeSec;
    private final BbKeyframe.Interpolation interpolation;
    private final BbKeyframe.ExprVec3 preValue;
    private final BbKeyframe.ExprVec3 postValue;
    private final Vector3f bezierLeftTime;
    private final Vector3f bezierLeftValue;
    private final Vector3f bezierRightTime;
    private final Vector3f bezierRightValue;

    public BbKeyframe(
        BbKeyframe.Channel channel,
        float timeSec,
        BbKeyframe.Interpolation interpolation,
        BbKeyframe.ExprVec3 preValue,
        BbKeyframe.ExprVec3 postValue,
        Vector3f bezierLeftTime,
        Vector3f bezierLeftValue,
        Vector3f bezierRightTime,
        Vector3f bezierRightValue
    ) {
        this.channel = channel;
        this.timeSec = timeSec;
        this.interpolation = interpolation;
        this.preValue = preValue;
        this.postValue = postValue != null ? postValue : preValue;
        this.bezierLeftTime = bezierLeftTime != null ? new Vector3f(bezierLeftTime) : new Vector3f(-0.1F);
        this.bezierLeftValue = bezierLeftValue != null ? new Vector3f(bezierLeftValue) : new Vector3f();
        this.bezierRightTime = bezierRightTime != null ? new Vector3f(bezierRightTime) : new Vector3f(0.1F);
        this.bezierRightValue = bezierRightValue != null ? new Vector3f(bezierRightValue) : new Vector3f();
    }

    public BbKeyframe.Channel getChannel() {
        return this.channel;
    }

    public float getTimeSec() {
        return this.timeSec;
    }

    public BbKeyframe.Interpolation getInterpolation() {
        return this.interpolation;
    }

    public BbKeyframe.ExprVec3 getPreValue() {
        return this.preValue;
    }

    public BbKeyframe.ExprVec3 getPostValue() {
        return this.postValue;
    }

    public Vector3f getBezierLeftTime() {
        return this.bezierLeftTime;
    }

    public Vector3f getBezierLeftValue() {
        return this.bezierLeftValue;
    }

    public Vector3f getBezierRightTime() {
        return this.bezierRightTime;
    }

    public Vector3f getBezierRightValue() {
        return this.bezierRightValue;
    }

    public boolean usesMolang() {
        return !this.preValue.constant() || !this.postValue.constant();
    }

    public enum Channel {
        ROTATION,
        POSITION,
        SCALE;
    }

    public record ExprVec3(String xExpr, String yExpr, String zExpr, float xConst, float yConst, float zConst, boolean constant) {
        public static BbKeyframe.ExprVec3 ofConstant(float x, float y, float z) {
            return new BbKeyframe.ExprVec3(null, null, null, x, y, z, true);
        }
    }

    public enum Interpolation {
        LINEAR,
        CATMULLROM,
        STEP,
        BEZIER;
    }
}
