package dev.rstexturs.anim;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class DisplayTransform {
    private final Vector3f translation;
    private final Quaternionf leftRotation;
    private final Vector3f scale;
    private final Quaternionf rightRotation;

    public DisplayTransform(Vector3f translation, Quaternionf leftRotation, Vector3f scale, Quaternionf rightRotation) {
        this.translation = new Vector3f(translation);
        this.leftRotation = new Quaternionf(leftRotation).normalize();
        this.scale = new Vector3f(scale);
        this.rightRotation = new Quaternionf(rightRotation).normalize();
    }

    public Vector3f getTranslation() {
        return new Vector3f(this.translation);
    }

    public Quaternionf getLeftRotation() {
        return new Quaternionf(this.leftRotation);
    }

    public Vector3f getScale() {
        return new Vector3f(this.scale);
    }

    public Quaternionf getRightRotation() {
        return new Quaternionf(this.rightRotation);
    }

    public DisplayTransform withRootYawAndScale(float yawDegrees, float npcScale) {
        Quaternionf rootRot = new Quaternionf().rotateY((float)Math.toRadians(180.0 - yawDegrees));
        Vector3f t = new Vector3f(this.translation).mul(npcScale).rotate(rootRot);
        Quaternionf l = new Quaternionf(rootRot).mul(this.leftRotation).normalize();
        Vector3f s = new Vector3f(this.scale).mul(npcScale);
        return new DisplayTransform(t, l, s, this.rightRotation);
    }

    public DisplayTransform alignHemisphere(DisplayTransform previous) {
        if (previous == null) {
            return this;
        }

        Quaternionf l = new Quaternionf(this.leftRotation);
        if (dot(l, previous.leftRotation) < 0.0F) {
            l.set(-l.x, -l.y, -l.z, -l.w);
        }

        Quaternionf r = new Quaternionf(this.rightRotation);
        if (dot(r, previous.rightRotation) < 0.0F) {
            r.set(-r.x, -r.y, -r.z, -r.w);
        }

        return new DisplayTransform(this.translation, l, this.scale, r);
    }

    public boolean approximatelyEquals(DisplayTransform other, float eps) {
        return other == null
            ? false
            : vecEqual(this.translation, other.translation, eps)
                && vecEqual(this.scale, other.scale, eps)
                && quatEqual(this.leftRotation, other.leftRotation, eps)
                && quatEqual(this.rightRotation, other.rightRotation, eps);
    }

    private static boolean vecEqual(Vector3f a, Vector3f b, float eps) {
        return Math.abs(a.x - b.x) <= eps && Math.abs(a.y - b.y) <= eps && Math.abs(a.z - b.z) <= eps;
    }

    private static boolean quatEqual(Quaternionf a, Quaternionf b, float eps) {
        float dot = Math.abs(dot(a, b));
        return 1.0F - dot <= eps * eps;
    }

    /**
     * Producto escalar de dos cuaterniones. Se calcula a mano porque Quaternionf.dot cambió de firma
     * entre JOML 1.10.8 (Paper 1.21.x) y 1.10.9 (Paper 26.x), y llamarlo rompe el plugin en una de las dos.
     */
    private static float dot(Quaternionf a, Quaternionf b) {
        return a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w;
    }
}
