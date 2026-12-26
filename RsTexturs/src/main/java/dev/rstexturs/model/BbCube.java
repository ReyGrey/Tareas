package dev.rstexturs.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import org.joml.Vector3f;

public final class BbCube {
    private final String uuid;
    private final String name;
    private final Vector3f from;
    private final Vector3f to;
    private final Vector3f origin;
    private final Vector3f rotationDeg;
    private final float inflate;
    private final boolean visible;
    private final Map<BbFace.Direction, BbFace> faces;

    public BbCube(
        String uuid,
        String name,
        Vector3f from,
        Vector3f to,
        Vector3f origin,
        Vector3f rotationDeg,
        float inflate,
        boolean visible,
        Map<BbFace.Direction, BbFace> faces
    ) {
        this.uuid = uuid;
        this.name = name;
        this.from = new Vector3f(from);
        this.to = new Vector3f(to);
        this.origin = new Vector3f(origin);
        this.rotationDeg = new Vector3f(rotationDeg);
        this.inflate = inflate;
        this.visible = visible;
        EnumMap<BbFace.Direction, BbFace> copy = new EnumMap<>(BbFace.Direction.class);
        if (faces != null) {
            copy.putAll(faces);
        }

        this.faces = Collections.unmodifiableMap(copy);
    }

    public String getUuid() {
        return this.uuid;
    }

    public String getName() {
        return this.name;
    }

    public Vector3f getFrom() {
        return new Vector3f(this.from);
    }

    public Vector3f getTo() {
        return new Vector3f(this.to);
    }

    public Vector3f getEffectiveFrom() {
        return new Vector3f(this.from.x - this.inflate, this.from.y - this.inflate, this.from.z - this.inflate);
    }

    public Vector3f getEffectiveTo() {
        return new Vector3f(this.to.x + this.inflate, this.to.y + this.inflate, this.to.z + this.inflate);
    }

    public Vector3f getSizePixels() {
        Vector3f ef = this.getEffectiveFrom();
        Vector3f et = this.getEffectiveTo();
        return new Vector3f(Math.abs(et.x - ef.x), Math.abs(et.y - ef.y), Math.abs(et.z - ef.z));
    }

    public Vector3f getCenterPixels() {
        return new Vector3f((this.from.x + this.to.x) * 0.5F, (this.from.y + this.to.y) * 0.5F, (this.from.z + this.to.z) * 0.5F);
    }

    public Vector3f getOrigin() {
        return new Vector3f(this.origin);
    }

    public Vector3f getRotationDeg() {
        return new Vector3f(this.rotationDeg);
    }

    public float getInflate() {
        return this.inflate;
    }

    public boolean isVisible() {
        return this.visible;
    }

    public Map<BbFace.Direction, BbFace> getFaces() {
        return this.faces;
    }

    public BbFace getFace(BbFace.Direction direction) {
        return this.faces.get(direction);
    }

    public boolean hasAnyTexturedFace() {
        for (BbFace face : this.faces.values()) {
            if (face.textureRef() != null) {
                return true;
            }
        }

        return false;
    }
}
