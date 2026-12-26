package dev.rstexturs.bake;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import dev.rstexturs.anim.BakedAnimation;
import dev.rstexturs.anim.BoneTransformSolver;
import dev.rstexturs.anim.DisplayTransform;
import dev.rstexturs.model.BbAnimation;
import dev.rstexturs.model.BbCube;
import dev.rstexturs.model.BbModel;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

public final class BakedModel {
    private final BbModel sourceModel;
    private final Map<String, BakedModel.BakedPart> parts;
    private final Map<String, Boolean> blockDisplayFlags;
    private final Map<String, DisplayTransform> restPose;
    private final Map<String, BakedAnimation> animations;
    private volatile boolean fullyBaked;
    private static volatile boolean sendSignature = true;

    public BakedModel(
        BbModel sourceModel,
        Map<String, BakedModel.BakedPart> parts,
        Map<String, Boolean> blockDisplayFlags,
        Map<String, DisplayTransform> restPose,
        Map<String, BakedAnimation> animations,
        boolean fullyBaked
    ) {
        this.sourceModel = sourceModel;
        this.parts = new LinkedHashMap<>(parts);
        this.blockDisplayFlags = Collections.unmodifiableMap(blockDisplayFlags);
        this.restPose = Collections.unmodifiableMap(restPose);
        this.animations = Collections.unmodifiableMap(animations);
        this.fullyBaked = fullyBaked;
    }

    public BbModel getSourceModel() {
        return this.sourceModel;
    }

    public synchronized Map<String, BakedModel.BakedPart> getPartsSnapshot() {
        return new LinkedHashMap<>(this.parts);
    }

    public synchronized void updatePartItem(String cubeUuid, ItemStack itemStack) {
        BakedModel.BakedPart existing = this.parts.get(cubeUuid);
        if (existing != null && !existing.blockDisplay()) {
            this.parts.put(cubeUuid, existing.withHeadItem(itemStack));
        }
    }

    public synchronized int updateItemsByHash(String textureSha256, ItemStack headItem) {
        if (textureSha256 != null && headItem != null) {
            int updated = 0;

            for (Entry<String, BakedModel.BakedPart> entry : this.parts.entrySet()) {
                BakedModel.BakedPart part = entry.getValue();
                if (!part.blockDisplay() && textureSha256.equals(part.textureSha256())) {
                    entry.setValue(part.withHeadItem(headItem.clone()));
                    updated++;
                }
            }

            return updated;
        } else {
            return 0;
        }
    }

    public Map<String, Boolean> getBlockDisplayFlags() {
        return this.blockDisplayFlags;
    }

    public Map<String, DisplayTransform> getRestPose() {
        return this.restPose;
    }

    public BakedAnimation getAnimation(String name) {
        if (name == null) {
            return null;
        }

        BakedAnimation exact = this.animations.get(name);
        if (exact != null) {
            return exact;
        }

        for (Entry<String, BakedAnimation> entry : this.animations.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }

        return null;
    }

    public String findDefaultIdleAnimationName() {
        for (String key : this.animations.keySet()) {
            if (key.equalsIgnoreCase("idle") || key.toLowerCase().endsWith(".idle")) {
                return key;
            }
        }

        return null;
    }

    public Map<String, BakedAnimation> getAnimations() {
        return this.animations;
    }

    public boolean isFullyBaked() {
        return this.fullyBaked;
    }

    public void setFullyBaked(boolean fullyBaked) {
        this.fullyBaked = fullyBaked;
    }

    public static BakedModel createInitial(
        BbModel model,
        Map<String, CubeSkinBaker.BakedCubeTexture> bakedTextures,
        SkinCache skinCache,
        boolean solidColorBlockDisplay,
        double solidColorTolerance,
        int sampleIntervalTicks,
        boolean precomputeAnimations
    ) {
        Map<String, BakedModel.BakedPart> parts = new LinkedHashMap<>();
        Map<String, Boolean> blockDisplayFlags = new LinkedHashMap<>();
        boolean allResolved = true;

        for (BbCube cube : model.getAllCubes()) {
            CubeSkinBaker.BakedCubeTexture tex = bakedTextures.get(cube.getUuid());
            if (tex != null && !tex.empty()) {
                if (solidColorBlockDisplay && tex.uniformRgb() != null) {
                    Material mat = SolidColorBlockMatcher.match(tex.uniformRgb(), solidColorTolerance);
                    if (mat != null) {
                        blockDisplayFlags.put(cube.getUuid(), true);
                        parts.put(
                            cube.getUuid(), new BakedModel.BakedPart(cube.getUuid(), cube.getName(), true, mat, tex.sha256(), null, mat.createBlockData())
                        );
                        continue;
                    }
                }

                blockDisplayFlags.put(cube.getUuid(), false);
                SkinCache.CachedTexture cached = skinCache.get(tex.sha256());
                ItemStack headItem;
                if (cached != null) {
                    headItem = createHeadItem(cached);
                } else {
                    allResolved = false;
                    headItem = new ItemStack(Material.PLAYER_HEAD);
                }

                parts.put(cube.getUuid(), new BakedModel.BakedPart(cube.getUuid(), cube.getName(), false, null, tex.sha256(), headItem, null));
            }
        }

        Map<String, DisplayTransform> restPose = BoneTransformSolver.solvePose(model, null, 0.0F, blockDisplayFlags);
        Map<String, BakedAnimation> anims = new LinkedHashMap<>();

        for (BbAnimation bbAnim : model.getAnimations().values()) {
            anims.put(bbAnim.getName(), BakedAnimation.bake(model, bbAnim, blockDisplayFlags, sampleIntervalTicks, precomputeAnimations));
        }

        return new BakedModel(model, parts, blockDisplayFlags, restPose, anims, allResolved);
    }

    public static void setSendSignature(boolean send) {
        sendSignature = send;
    }

    public static ItemStack createHeadItem(SkinCache.CachedTexture tex) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        String value = textureValue(tex);
        if (value == null) {
            return head;
        }

        SkullMeta meta = (SkullMeta)head.getItemMeta();
        if (meta == null) {
            return head;
        }

        UUID id = profileIdFor(value);
        PlayerProfile profile = Bukkit.createProfile(id, profileNameFor(id));
        String signature = sendSignature && tex.signature() != null && !tex.signature().isBlank() ? tex.signature() : null;
        profile.setProperty(signature != null ? new ProfileProperty("textures", value, signature) : new ProfileProperty("textures", value));
        meta.setPlayerProfile(profile);
        head.setItemMeta(meta);
        return head;
    }

    private static String textureValue(SkinCache.CachedTexture tex) {
        if (tex == null) {
            return null;
        } else if (tex.value() != null && !tex.value().isBlank()) {
            return tex.value();
        } else if (tex.url() != null && !tex.url().isBlank()) {
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + tex.url() + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        } else {
            return null;
        }
    }

    private static UUID profileIdFor(String textureValue) {
        return UUID.nameUUIDFromBytes(("rstexturs:" + textureValue).getBytes(StandardCharsets.UTF_8));
    }

    private static String profileNameFor(UUID id) {
        return "hn" + id.toString().replace("-", "").substring(0, 14);
    }

    public record BakedPart(
        String cubeUuid, String cubeName, boolean blockDisplay, Material blockMaterial, String textureSha256, ItemStack itemStack, BlockData blockData
    ) {
        public BakedModel.BakedPart withHeadItem(ItemStack newItem) {
            return new BakedModel.BakedPart(this.cubeUuid, this.cubeName, false, null, this.textureSha256, newItem, null);
        }
    }
}
