package dev.rstexturs.model;

import java.util.List;
import org.joml.Vector3f;

public final class BbBone {
    private final String uuid;
    private final String name;
    private final Vector3f origin;
    private final Vector3f rotationDeg;
    private final boolean visible;
    private final List<BbBone> children;
    private final List<BbCube> cubes;

    public BbBone(String uuid, String name, Vector3f origin, Vector3f rotationDeg, boolean visible, List<BbBone> children, List<BbCube> cubes) {
        this.uuid = uuid;
        this.name = name;
        this.origin = new Vector3f(origin);
        this.rotationDeg = new Vector3f(rotationDeg);
        this.visible = visible;
        this.children = List.copyOf(children);
        this.cubes = List.copyOf(cubes);
    }

    public String getUuid() {
        return this.uuid;
    }

    public String getName() {
        return this.name;
    }

    public Vector3f getOrigin() {
        return new Vector3f(this.origin);
    }

    public Vector3f getRotationDeg() {
        return new Vector3f(this.rotationDeg);
    }

    public boolean isVisible() {
        return this.visible;
    }

    public List<BbBone> getChildren() {
        return this.children;
    }

    public List<BbCube> getCubes() {
        return this.cubes;
    }
}
