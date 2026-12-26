package dev.rstexturs.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class BbModelParser {
    private BbModelParser() {
    }

    public static BbModel parse(File file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            String fallbackName = stripExtension(file.getName());
            return parse(root, fallbackName, file.getParentFile());
        }
    }

    public static BbModel parse(String json, String modelName) throws IOException {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        return parse(root, modelName, null);
    }

    public static BbModel parse(JsonObject root, String fallbackName, File baseDir) throws IOException {
        String name = getString(root, "name", fallbackName);
        if (name == null || name.isBlank()) {
            name = fallbackName;
        }

        int resWidth = 64;
        int resHeight = 64;
        if (root.has("resolution") && root.get("resolution").isJsonObject()) {
            JsonObject res = root.getAsJsonObject("resolution");
            resWidth = Math.max(1, getInt(res, "width", 64));
            resHeight = Math.max(1, getInt(res, "height", 64));
        }

        Map<String, BbTexture> texturesById = new LinkedHashMap<>();
        List<BbTexture> textureList = new ArrayList<>();
        if (root.has("textures") && root.get("textures").isJsonArray()) {
            JsonArray texArr = root.getAsJsonArray("textures");

            for (int i = 0; i < texArr.size(); i++) {
                JsonElement el = texArr.get(i);
                if (el.isJsonObject()) {
                    JsonObject texObj = el.getAsJsonObject();
                    String texId = getString(texObj, "id", String.valueOf(i));
                    String texName = getString(texObj, "name", "texture_" + i);
                    int uvW = getInt(texObj, "uv_width", resWidth);
                    int uvH = getInt(texObj, "uv_height", resHeight);
                    BufferedImage image = decodeTextureImage(texObj, baseDir);
                    BbTexture tex = new BbTexture(texId, texName, uvW, uvH, image);
                    texturesById.put(texId, tex);
                    textureList.add(tex);
                }
            }
        }

        Map<String, BbCube> cubesByUuid = new LinkedHashMap<>();
        int skippedNonCubes = 0;
        if (root.has("elements") && root.get("elements").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("elements")) {
                if (el.isJsonObject()) {
                    JsonObject obj = el.getAsJsonObject();
                    String type = getString(obj, "type", "cube");
                    if (!"cube".equalsIgnoreCase(type)) {
                        skippedNonCubes++;
                    } else {
                        boolean export = getBoolean(obj, "export", true);
                        boolean visibility = getBoolean(obj, "visibility", true);
                        if (export) {
                            BbCube cube = parseCube(obj, visibility);
                            cubesByUuid.put(cube.getUuid(), cube);
                        }
                    }
                }
            }
        }

        Map<String, JsonObject> groupDefsByUuid = new HashMap<>();
        if (root.has("groups") && root.get("groups").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("groups")) {
                if (el.isJsonObject()) {
                    JsonObject grp = el.getAsJsonObject();
                    String uuid = getString(grp, "uuid", null);
                    if (uuid != null) {
                        groupDefsByUuid.put(uuid, grp);
                    }
                }
            }
        }

        List<BbBone> rootBones = new ArrayList<>();
        List<BbCube> ungroupedCubes = new ArrayList<>();
        List<BbCube> orderedCubes = new ArrayList<>();
        if (root.has("outliner") && root.get("outliner").isJsonArray()) {
            for (JsonElement entry : root.getAsJsonArray("outliner")) {
                parseOutlinerEntry(entry, true, groupDefsByUuid, cubesByUuid, rootBones, ungroupedCubes, orderedCubes);
            }
        } else {
            for (BbCube cube : cubesByUuid.values()) {
                if (cube.isVisible()) {
                    ungroupedCubes.add(cube);
                    orderedCubes.add(cube);
                }
            }
        }

        if (!ungroupedCubes.isEmpty()) {
            rootBones.add(new BbBone("__implicit_root__", "__implicit_root__", new Vector3f(), new Vector3f(), true, List.of(), ungroupedCubes));
        }

        Map<String, BbAnimation> animations = new LinkedHashMap<>();
        if (root.has("animations") && root.get("animations").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("animations")) {
                if (el.isJsonObject()) {
                    BbAnimation anim = parseAnimation(el.getAsJsonObject());
                    if (anim != null) {
                        animations.put(anim.getName(), anim);
                    }
                }
            }
        }

        Vector3f minBlocks = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f maxBlocks = new Vector3f(Float.NEGATIVE_INFINITY);
        computeRestBounds(rootBones, new Vector3f(), new Matrix4f(), minBlocks, maxBlocks);
        if (!Float.isFinite(minBlocks.x)) {
            minBlocks.set(-0.4F, 0.0F, -0.4F);
            maxBlocks.set(0.4F, 1.8F, 0.4F);
        }

        return new BbModel(name, resWidth, resHeight, rootBones, orderedCubes, texturesById, textureList, animations, minBlocks, maxBlocks, skippedNonCubes);
    }

    private static void parseOutlinerEntry(
        JsonElement entry,
        boolean parentVisible,
        Map<String, JsonObject> groupDefsByUuid,
        Map<String, BbCube> cubesByUuid,
        List<BbBone> targetBones,
        List<BbCube> targetCubes,
        List<BbCube> orderedCubes
    ) {
        if (entry != null) {
            if (entry.isJsonPrimitive()) {
                String uuid = entry.getAsString();
                BbCube cube = cubesByUuid.get(uuid);
                if (cube != null && parentVisible && cube.isVisible()) {
                    targetCubes.add(cube);
                    orderedCubes.add(cube);
                }
            } else if (entry.isJsonObject()) {
                JsonObject node = entry.getAsJsonObject();
                String uuid = getString(node, "uuid", UUID.randomUUID().toString());
                JsonObject def = groupDefsByUuid.get(uuid);
                boolean export = getGroupBoolean(node, def, "export", true);
                if (export) {
                    boolean visible = parentVisible && getGroupBoolean(node, def, "visibility", true);
                    String name = getGroupString(node, def, "name", "bone");
                    Vector3f origin = getGroupVec3(node, def, "origin", new Vector3f());
                    Vector3f rotation = getGroupVec3(node, def, "rotation", new Vector3f());
                    List<BbBone> childBones = new ArrayList<>();
                    List<BbCube> childCubes = new ArrayList<>();
                    if (node.has("children") && node.get("children").isJsonArray()) {
                        for (JsonElement child : node.getAsJsonArray("children")) {
                            parseOutlinerEntry(child, visible, groupDefsByUuid, cubesByUuid, childBones, childCubes, orderedCubes);
                        }
                    }

                    targetBones.add(new BbBone(uuid, name, origin, rotation, visible, childBones, childCubes));
                }
            }
        }
    }

    private static BbCube parseCube(JsonObject obj, boolean visible) {
        String uuid = getString(obj, "uuid", UUID.randomUUID().toString());
        String name = getString(obj, "name", "cube");
        Vector3f from = getVec3(obj, "from", new Vector3f());
        Vector3f to = getVec3(obj, "to", new Vector3f());
        Vector3f origin = getVec3(obj, "origin", new Vector3f());
        Vector3f rotation = getVec3(obj, "rotation", new Vector3f());
        float inflate = getFloat(obj, "inflate", 0.0F);
        EnumMap<BbFace.Direction, BbFace> faces = new EnumMap<>(BbFace.Direction.class);
        if (obj.has("faces") && obj.get("faces").isJsonObject()) {
            JsonObject facesObj = obj.getAsJsonObject("faces");

            for (BbFace.Direction dir : BbFace.Direction.values()) {
                String key = dir.name().toLowerCase();
                if (facesObj.has(key) && facesObj.get(key).isJsonObject()) {
                    JsonObject faceObj = facesObj.getAsJsonObject(key);
                    String texRef = parseTextureRef(faceObj.get("texture"));
                    float u1 = 0.0F;
                    float v1 = 0.0F;
                    float u2 = 0.0F;
                    float v2 = 0.0F;
                    if (faceObj.has("uv") && faceObj.get("uv").isJsonArray()) {
                        JsonArray uv = faceObj.getAsJsonArray("uv");
                        if (uv.size() >= 4) {
                            u1 = uv.get(0).getAsFloat();
                            v1 = uv.get(1).getAsFloat();
                            u2 = uv.get(2).getAsFloat();
                            v2 = uv.get(3).getAsFloat();
                        }
                    }

                    int rot = getInt(faceObj, "rotation", 0);
                    faces.put(dir, new BbFace(dir, u1, v1, u2, v2, rot, texRef));
                }
            }
        }

        return new BbCube(uuid, name, from, to, origin, rotation, inflate, visible, faces);
    }

    private static String parseTextureRef(JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return null;
        } else if (!el.isJsonPrimitive()) {
            return null;
        } else if (el.getAsJsonPrimitive().isBoolean()) {
            return el.getAsBoolean() ? "0" : null;
        } else {
            return el.getAsString();
        }
    }

    private static BufferedImage decodeTextureImage(JsonObject texObj, File baseDir) throws IOException {
        String source = getString(texObj, "source", null);
        if (source != null && !source.isBlank()) {
            String base64 = source;
            int commaIdx = source.indexOf(44);
            if (source.startsWith("data:") && commaIdx >= 0) {
                base64 = source.substring(commaIdx + 1);
            }

            byte[] bytes = Base64.getMimeDecoder().decode(base64.trim());
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img != null) {
                return img;
            }
        }

        if (baseDir != null) {
            for (String key : new String[]{"relative_path", "path", "name"}) {
                String pathStr = getString(texObj, key, null);
                if (pathStr != null && !pathStr.isBlank()) {
                    File candidate = new File(pathStr);
                    if (!candidate.isAbsolute()) {
                        candidate = new File(baseDir, pathStr);
                    }

                    if (!candidate.isFile()) {
                        candidate = new File(baseDir, new File(pathStr).getName());
                    }

                    if (candidate.isFile()) {
                        BufferedImage img = ImageIO.read(candidate);
                        if (img != null) {
                            return img;
                        }
                    }
                }
            }
        }

        int w = Math.max(1, getInt(texObj, "width", 16));
        int h = Math.max(1, getInt(texObj, "height", 16));
        return new BufferedImage(w, h, 2);
    }

    private static BbAnimation parseAnimation(JsonObject animObj) {
        String name = getString(animObj, "name", null);
        if (name != null && !name.isBlank()) {
            BbAnimation.LoopMode loopMode = BbAnimation.LoopMode.parse(getString(animObj, "loop", "once"));
            float length = getFloat(animObj, "length", 0.0F);
            float maxKfTime = 0.0F;
            Map<String, BbAnimation.BoneTimeline> byUuid = new LinkedHashMap<>();
            Map<String, BbAnimation.BoneTimeline> byName = new LinkedHashMap<>();
            if (animObj.has("animators") && animObj.get("animators").isJsonObject()) {
                JsonObject animators = animObj.getAsJsonObject("animators");

                for (Entry<String, JsonElement> entry : animators.entrySet()) {
                    if (!"effects".equalsIgnoreCase(entry.getKey()) && entry.getValue().isJsonObject()) {
                        JsonObject animatorObj = entry.getValue().getAsJsonObject();
                        String type = getString(animatorObj, "type", "bone");
                        if ("bone".equalsIgnoreCase(type)) {
                            String boneName = getString(animatorObj, "name", entry.getKey());
                            boolean quatInterp = getBoolean(animatorObj, "quaternion_interpolation", false);
                            List<BbKeyframe> rot = new ArrayList<>();
                            List<BbKeyframe> pos = new ArrayList<>();
                            List<BbKeyframe> scale = new ArrayList<>();
                            if (animatorObj.has("keyframes") && animatorObj.get("keyframes").isJsonArray()) {
                                for (JsonElement kfEl : animatorObj.getAsJsonArray("keyframes")) {
                                    if (kfEl.isJsonObject()) {
                                        BbKeyframe kf = parseKeyframe(kfEl.getAsJsonObject());
                                        if (kf != null) {
                                            maxKfTime = Math.max(maxKfTime, kf.getTimeSec());
                                            switch (kf.getChannel()) {
                                                case ROTATION:
                                                    rot.add(kf);
                                                    break;
                                                case POSITION:
                                                    pos.add(kf);
                                                    break;
                                                case SCALE:
                                                    scale.add(kf);
                                            }
                                        }
                                    }
                                }
                            }

                            Comparator<BbKeyframe> byTime = Comparator.comparingDouble(BbKeyframe::getTimeSec);
                            rot.sort(byTime);
                            pos.sort(byTime);
                            scale.sort(byTime);
                            if (!rot.isEmpty() || !pos.isEmpty() || !scale.isEmpty()) {
                                BbAnimation.BoneTimeline tl = new BbAnimation.BoneTimeline(
                                    entry.getKey(), boneName, quatInterp, List.copyOf(rot), List.copyOf(pos), List.copyOf(scale)
                                );
                                byUuid.put(entry.getKey(), tl);
                                if (boneName != null) {
                                    byName.put(boneName.toLowerCase(), tl);
                                }
                            }
                        }
                    }
                }
            }

            if (length <= 0.0F && maxKfTime > 0.0F) {
                length = maxKfTime;
            }

            return new BbAnimation(name, loopMode, length, byUuid, byName);
        } else {
            return null;
        }
    }

    private static BbKeyframe parseKeyframe(JsonObject kfObj) {
        String channelStr = getString(kfObj, "channel", "");

        BbKeyframe.Channel channel = switch (channelStr.toLowerCase()) {
            case "rotation" -> BbKeyframe.Channel.ROTATION;
            case "position" -> BbKeyframe.Channel.POSITION;
            case "scale" -> BbKeyframe.Channel.SCALE;
            default -> null;
        };
        if (channel == null) {
            return null;
        }

        float time = getFloat(kfObj, "time", 0.0F);
        String interpStr = getString(kfObj, "interpolation", "linear");

        BbKeyframe.Interpolation interp = switch (interpStr.toLowerCase()) {
            case "catmullrom" -> BbKeyframe.Interpolation.CATMULLROM;
            case "step" -> BbKeyframe.Interpolation.STEP;
            case "bezier" -> BbKeyframe.Interpolation.BEZIER;
            default -> BbKeyframe.Interpolation.LINEAR;
        };
        float def = channel == BbKeyframe.Channel.SCALE ? 1.0F : 0.0F;
        BbKeyframe.ExprVec3 pre = BbKeyframe.ExprVec3.ofConstant(def, def, def);
        BbKeyframe.ExprVec3 post = null;
        if (kfObj.has("data_points") && kfObj.get("data_points").isJsonArray()) {
            JsonArray pts = kfObj.getAsJsonArray("data_points");
            if (!pts.isEmpty() && pts.get(0).isJsonObject()) {
                pre = parseDataPoint(pts.get(0).getAsJsonObject(), def);
            }

            if (pts.size() >= 2 && pts.get(1).isJsonObject()) {
                post = parseDataPoint(pts.get(1).getAsJsonObject(), def);
            }
        }

        Vector3f blTime = getVec3(kfObj, "bezier_left_time", new Vector3f(-0.1F));
        Vector3f blVal = getVec3(kfObj, "bezier_left_value", new Vector3f());
        Vector3f brTime = getVec3(kfObj, "bezier_right_time", new Vector3f(0.1F));
        Vector3f brVal = getVec3(kfObj, "bezier_right_value", new Vector3f());
        return new BbKeyframe(channel, time, interp, pre, post, blTime, blVal, brTime, brVal);
    }

    private static BbKeyframe.ExprVec3 parseDataPoint(JsonObject dp, float defaultVal) {
        String xStr = getRawScalar(dp.get("x"));
        String yStr = getRawScalar(dp.get("y"));
        String zStr = getRawScalar(dp.get("z"));
        Float xNum = tryParseFloat(xStr, defaultVal);
        Float yNum = tryParseFloat(yStr, defaultVal);
        Float zNum = tryParseFloat(zStr, defaultVal);
        return xNum != null && yNum != null && zNum != null
            ? BbKeyframe.ExprVec3.ofConstant(xNum, yNum, zNum)
            : new BbKeyframe.ExprVec3(
                xStr != null ? xStr : String.valueOf(defaultVal),
                yStr != null ? yStr : String.valueOf(defaultVal),
                zStr != null ? zStr : String.valueOf(defaultVal),
                xNum != null ? xNum : defaultVal,
                yNum != null ? yNum : defaultVal,
                zNum != null ? zNum : defaultVal,
                false
            );
    }

    private static String getRawScalar(JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return null;
        } else {
            return el.isJsonPrimitive() ? el.getAsString().trim() : null;
        }
    }

    private static Float tryParseFloat(String s, float defaultVal) {
        if (s != null && !s.isEmpty()) {
            try {
                return Float.parseFloat(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        } else {
            return defaultVal;
        }
    }

    private static void computeRestBounds(List<BbBone> bones, Vector3f parentOriginPx, Matrix4f parentMatrixPx, Vector3f minBlocks, Vector3f maxBlocks) {
        for (BbBone bone : bones) {
            Vector3f boneOrigin = bone.getOrigin();
            Vector3f relOrigin = new Vector3f(boneOrigin).sub(parentOriginPx);
            Vector3f rot = bone.getRotationDeg();
            Matrix4f boneMat = new Matrix4f(parentMatrixPx)
                .translate(relOrigin)
                .rotateZ((float)Math.toRadians(rot.z))
                .rotateY((float)Math.toRadians(rot.y))
                .rotateX((float)Math.toRadians(rot.x));

            for (BbCube cube : bone.getCubes()) {
                Vector3f cubeOrigin = cube.getOrigin();
                Vector3f relCubeOrigin = new Vector3f(cubeOrigin).sub(boneOrigin);
                Vector3f cubeRot = cube.getRotationDeg();
                Vector3f ef = cube.getEffectiveFrom();
                Vector3f et = cube.getEffectiveTo();
                Matrix4f cubeMat = new Matrix4f(boneMat)
                    .translate(relCubeOrigin)
                    .rotateZ((float)Math.toRadians(cubeRot.z))
                    .rotateY((float)Math.toRadians(cubeRot.y))
                    .rotateX((float)Math.toRadians(cubeRot.x));
                Vector3f corner = new Vector3f();

                for (int ix = 0; ix < 2; ix++) {
                    float cx = (ix == 0 ? ef.x : et.x) - cubeOrigin.x;

                    for (int iy = 0; iy < 2; iy++) {
                        float cy = (iy == 0 ? ef.y : et.y) - cubeOrigin.y;

                        for (int iz = 0; iz < 2; iz++) {
                            float cz = (iz == 0 ? ef.z : et.z) - cubeOrigin.z;
                            corner.set(cx, cy, cz);
                            cubeMat.transformPosition(corner);
                            float bx = -corner.x / 16.0F;
                            float by = corner.y / 16.0F;
                            float bz = -corner.z / 16.0F;
                            minBlocks.min(new Vector3f(bx, by, bz));
                            maxBlocks.max(new Vector3f(bx, by, bz));
                        }
                    }
                }
            }

            computeRestBounds(bone.getChildren(), boneOrigin, boneMat, minBlocks, maxBlocks);
        }
    }

    private static boolean getGroupBoolean(JsonObject node, JsonObject def, String key, boolean fallback) {
        if (node.has(key)) {
            return getBoolean(node, key, fallback);
        } else {
            return def != null && def.has(key) ? getBoolean(def, key, fallback) : fallback;
        }
    }

    private static String getGroupString(JsonObject node, JsonObject def, String key, String fallback) {
        if (node.has(key)) {
            return getString(node, key, fallback);
        } else {
            return def != null && def.has(key) ? getString(def, key, fallback) : fallback;
        }
    }

    private static Vector3f getGroupVec3(JsonObject node, JsonObject def, String key, Vector3f fallback) {
        if (node.has(key) && node.get(key).isJsonArray()) {
            return getVec3(node, key, fallback);
        } else {
            return def != null && def.has(key) && def.get(key).isJsonArray() ? getVec3(def, key, fallback) : fallback;
        }
    }

    private static String getString(JsonObject obj, String key, String fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : fallback;
    }

    private static int getInt(JsonObject obj, String key, int fallback) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) {
            try {
                return obj.get(key).getAsInt();
            } catch (Exception ignored) {
                return fallback;
            }
        } else {
            return fallback;
        }
    }

    private static float getFloat(JsonObject obj, String key, float fallback) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) {
            try {
                return obj.get(key).getAsFloat();
            } catch (Exception ignored) {
                return fallback;
            }
        } else {
            return fallback;
        }
    }

    private static boolean getBoolean(JsonObject obj, String key, boolean fallback) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) {
            try {
                return obj.get(key).getAsBoolean();
            } catch (Exception ignored) {
                return fallback;
            }
        } else {
            return fallback;
        }
    }

    private static Vector3f getVec3(JsonObject obj, String key, Vector3f fallback) {
        if (obj.has(key) && obj.get(key).isJsonArray()) {
            JsonArray arr = obj.getAsJsonArray(key);
            return arr.size() < 3 ? fallback : new Vector3f(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat());
        } else {
            return fallback;
        }
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf(46);
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
