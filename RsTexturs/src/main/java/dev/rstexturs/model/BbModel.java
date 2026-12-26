package dev.rstexturs.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.joml.Vector3f;

public final class BbModel {
    private final String name;
    private final int resolutionWidth;
    private final int resolutionHeight;
    private final List<BbBone> rootBones;
    private final List<BbCube> allCubes;
    private final Map<String, BbTexture> texturesById;
    private final List<BbTexture> textureList;
    private final Map<String, BbAnimation> animations;
    private final Vector3f boundsMinBlocks;
    private final Vector3f boundsMaxBlocks;
    private final int skippedNonCubeElements;

    public BbModel(
        String name,
        int resolutionWidth,
        int resolutionHeight,
        List<BbBone> rootBones,
        List<BbCube> allCubes,
        Map<String, BbTexture> texturesById,
        List<BbTexture> textureList,
        Map<String, BbAnimation> animations,
        Vector3f boundsMinBlocks,
        Vector3f boundsMaxBlocks,
        int skippedNonCubeElements
    ) {
        this.name = name;
        this.resolutionWidth = Math.max(1, resolutionWidth);
        this.resolutionHeight = Math.max(1, resolutionHeight);
        this.rootBones = List.copyOf(rootBones);
        this.allCubes = List.copyOf(allCubes);
        this.texturesById = Map.copyOf(texturesById);
        this.textureList = List.copyOf(textureList);
        Map<String, BbAnimation> animCopy = new LinkedHashMap<>();
        animCopy.putAll(animations);
        this.animations = Collections.unmodifiableMap(animCopy);
        this.boundsMinBlocks = new Vector3f(boundsMinBlocks);
        this.boundsMaxBlocks = new Vector3f(boundsMaxBlocks);
        this.skippedNonCubeElements = skippedNonCubeElements;
    }

    public String getName() {
        return this.name;
    }

    public int getResolutionWidth() {
        return this.resolutionWidth;
    }

    public int getResolutionHeight() {
        return this.resolutionHeight;
    }

    public List<BbBone> getRootBones() {
        return this.rootBones;
    }

    public List<BbCube> getAllCubes() {
        return this.allCubes;
    }

    public BbTexture resolveTexture(String ref) {
        if (ref == null) {
            return null;
        }

        try {
            int idx = Integer.parseInt(ref.trim());
            if (idx >= 0 && idx < this.textureList.size()) {
                return this.textureList.get(idx);
            }
        } catch (NumberFormatException var3) {
        }

        return this.texturesById.get(ref);
    }

    public List<BbTexture> getTextureList() {
        return this.textureList;
    }

    public Map<String, BbAnimation> getAnimations() {
        return this.animations;
    }

    public BbAnimation getAnimation(String name) {
        if (name == null) {
            return null;
        }

        BbAnimation exact = this.animations.get(name);
        if (exact != null) {
            return exact;
        }

        for (Entry<String, BbAnimation> entry : this.animations.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }

        return null;
    }

    public Vector3f getBoundsMinBlocks() {
        return new Vector3f(this.boundsMinBlocks);
    }

    public Vector3f getBoundsMaxBlocks() {
        return new Vector3f(this.boundsMaxBlocks);
    }

    public float getAutoHitboxWidth() {
        float dx = this.boundsMaxBlocks.x - this.boundsMinBlocks.x;
        float dz = this.boundsMaxBlocks.z - this.boundsMinBlocks.z;
        return Math.max(0.6F, Math.max(dx, dz));
    }

    public float getAutoHitboxHeight() {
        float dy = this.boundsMaxBlocks.y - this.boundsMinBlocks.y;
        return Math.max(0.8F, dy);
    }

    public int getSkippedNonCubeElements() {
        return this.skippedNonCubeElements;
    }
}
