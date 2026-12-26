package dev.rstexturs.model;

import dev.rstexturs.bake.BakedModel;
import dev.rstexturs.bake.CubeSkinBaker;
import dev.rstexturs.bake.MineSkinClient;
import dev.rstexturs.bake.SkinCache;
import dev.rstexturs.config.PluginConfig;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class ModelRegistry {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final SkinCache skinCache;
    private final MineSkinClient mineSkinClient;
    private final File modelsDir;
    private final Logger logger;
    private final Map<String, BakedModel> models = new ConcurrentHashMap<>();
    private final Map<String, String> fileStamps = new ConcurrentHashMap<>();
    private final AtomicInteger generation = new AtomicInteger();
    private volatile Consumer<String> modelUpdatedListener;
    private final ExecutorService bakeExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RsTexturs-Baker");
        t.setDaemon(true);
        return t;
    });

    public ModelRegistry(JavaPlugin plugin, PluginConfig config, SkinCache skinCache, MineSkinClient mineSkinClient) {
        this.plugin = plugin;
        this.config = config;
        this.skinCache = skinCache;
        this.mineSkinClient = mineSkinClient;
        this.logger = plugin.getLogger();
        this.modelsDir = new File(plugin.getDataFolder(), "models");
        if (!this.modelsDir.exists()) {
            this.modelsDir.mkdirs();
        }
    }

    public void setModelUpdatedListener(Consumer<String> listener) {
        this.modelUpdatedListener = listener;
    }

    private void notifyModelUpdated(String modelName) {
        Consumer<String> listener = this.modelUpdatedListener;
        if (listener != null) {
            try {
                listener.accept(modelName);
            } catch (Exception ex) {
                this.logger.warning("[Models] Update listener failed for " + modelName + ": " + ex.getMessage());
            }
        }
    }

    private void runOnMainThread(Runnable task) {
        if (this.plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(this.plugin, task);
        }
    }

    private static String stampOf(File file) {
        return file.lastModified() + ":" + file.length();
    }

    public File getModelsDir() {
        return this.modelsDir;
    }

    public List<String> listModelFiles() {
        File[] files = this.modelsDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".bbmodel"));
        if (files == null) {
            return List.of();
        }

        List<String> names = new ArrayList<>(files.length);

        for (File f : files) {
            names.add(stripExtension(f.getName()));
        }

        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public BakedModel getLoadedModel(String modelName) {
        if (modelName == null) {
            return null;
        }

        String key = normalizeKey(modelName);
        return this.models.get(key);
    }

    public Set<String> getLoadedModelNames() {
        return this.models.keySet();
    }

    public void loadAllFromDisk() {
        this.generation.incrementAndGet();
        this.models.clear();
        this.fileStamps.clear();
        File[] files = this.modelsDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".bbmodel"));
        if (files == null) {
            this.logger.warning("[Models] Could not read models directory; keeping texture cache intact.");
        } else {
            boolean allModelsLoaded = true;

            for (File file : files) {
                try {
                    this.loadModelSync(stripExtension(file.getName()));
                } catch (Exception ex) {
                    allModelsLoaded = false;
                    this.logger.warning("[Models] Failed to load " + file.getName() + ": " + ex.getMessage());
                }
            }

            this.logger.info("[Models] Loaded " + this.models.size() + " .bbmodel definitions.");
            if (this.config.isCleanUnusedCacheOnReload()) {
                if (allModelsLoaded) {
                    this.cleanUnusedCache();
                } else {
                    this.logger.warning("[Cache] Kept old texture entries because at least one model failed to load.");
                }
            }
        }
    }

    public int cleanUnusedCache() {
        if (this.models.size() != this.listModelFiles().size()) {
            return -1;
        }

        Set<String> activeHashes = new HashSet<>();

        for (BakedModel model : this.models.values()) {
            for (BakedModel.BakedPart part : model.getPartsSnapshot().values()) {
                if (part.textureSha256() != null) {
                    activeHashes.add(part.textureSha256());
                }
            }
        }

        return this.skinCache.retainOnly(activeHashes);
    }

    public BakedModel loadOrGetModel(String modelName) throws Exception {
        String key = normalizeKey(modelName);
        BakedModel existing = this.models.get(key);
        return existing != null ? existing : this.loadModelSync(modelName);
    }

    public BakedModel loadModelSync(String modelName) throws Exception {
        File file = this.resolveModelFile(modelName);
        if (file != null && file.isFile()) {
            BbModel parsed = BbModelParser.parse(file);
            Map<String, CubeSkinBaker.BakedCubeTexture> bakedTextures = this.bakeCubeTextures(parsed);
            BakedModel baked = BakedModel.createInitial(
                parsed,
                bakedTextures,
                this.skinCache,
                this.config.isSolidColorBlockDisplay(),
                this.config.getSolidColorTolerance(),
                this.config.getSampleIntervalTicks(),
                this.config.isPrecomputeAnimations()
            );
            this.models.put(normalizeKey(modelName), baked);
            this.fileStamps.put(normalizeKey(modelName), stampOf(file));
            return baked;
        } else {
            throw new IllegalArgumentException("Model file not found: " + modelName + ".bbmodel");
        }
    }

    public CompletableFuture<ModelRegistry.BakeProgress> bakeAndUploadAsync(
        String modelName, boolean forceReupload, Consumer<ModelRegistry.BakeProgress> onProgress, Runnable onTexturesUpdated
    ) {
        CompletableFuture<ModelRegistry.BakeProgress> future = new CompletableFuture<>();
        String key = normalizeKey(modelName);
        int startGeneration = this.generation.get();
        this.bakeExecutor
            .submit(
                () -> {
                    try {
                        File file = this.resolveModelFile(modelName);
                        if (file == null || !file.isFile()) {
                            throw new IllegalArgumentException("Model file not found: " + modelName + ".bbmodel");
                        }

                        String stamp = stampOf(file);
                        BakedModel existing = this.models.get(key);
                        if (!forceReupload && existing != null && existing.isFullyBaked() && stamp.equals(this.fileStamps.get(key))) {
                            int total = this.countHeadTextures(existing);
                            ModelRegistry.BakeProgress done = new ModelRegistry.BakeProgress(total, total, 0, total, 0);
                            if (onProgress != null) {
                                onProgress.accept(done);
                            }

                            future.complete(done);
                            return;
                        }

                        BbModel parsed = BbModelParser.parse(file);
                        Map<String, CubeSkinBaker.BakedCubeTexture> bakedTextures = this.bakeCubeTextures(parsed);
                        BakedModel baked = BakedModel.createInitial(
                            parsed,
                            bakedTextures,
                            this.skinCache,
                            this.config.isSolidColorBlockDisplay(),
                            this.config.getSolidColorTolerance(),
                            this.config.getSampleIntervalTicks(),
                            this.config.isPrecomputeAnimations()
                        );
                        if (this.generation.get() == startGeneration) {
                            this.models.put(key, baked);
                            this.fileStamps.put(key, stamp);
                        }

                        Map<String, CubeSkinBaker.BakedCubeTexture> uniqueToUpload = new LinkedHashMap<>();
                        Set<String> allHashes = new HashSet<>();

                        for (BakedModel.BakedPart part : baked.getPartsSnapshot().values()) {
                            if (!part.blockDisplay()) {
                                String sha = part.textureSha256();
                                CubeSkinBaker.BakedCubeTexture tex = bakedTextures.get(part.cubeUuid());
                                if (tex != null && !tex.empty()) {
                                    this.skinCache.writePngIfAbsent(sha, tex.pngBytes());
                                    allHashes.add(sha);
                                    if (forceReupload || this.skinCache.get(sha) == null) {
                                        uniqueToUpload.putIfAbsent(sha, tex);
                                    }
                                }
                            }
                        }

                        int totalUnique = allHashes.size();
                        int cachedCount = totalUnique - uniqueToUpload.size();
                        if (uniqueToUpload.isEmpty()) {
                            baked.setFullyBaked(true);
                            ModelRegistry.BakeProgress done = new ModelRegistry.BakeProgress(totalUnique, totalUnique, 0, cachedCount, 0);
                            if (onProgress != null) {
                                onProgress.accept(done);
                            }

                            this.runOnMainThread(() -> {
                                this.notifyModelUpdated(modelName);
                                if (onTexturesUpdated != null) {
                                    onTexturesUpdated.run();
                                }
                            });
                            future.complete(done);
                            return;
                        }

                        if (!this.config.hasMineSkinApiKey()) {
                            this.runOnMainThread(() -> this.notifyModelUpdated(modelName));
                            throw new IllegalStateException("Missing MineSkin API key. Run /rstexturs setkey <key>.");
                        }

                        int uploaded = 0;
                        int failed = 0;
                        int index = 0;

                        for (Entry<String, CubeSkinBaker.BakedCubeTexture> entry : uniqueToUpload.entrySet()) {
                            index++;
                            String sha = entry.getKey();
                            CubeSkinBaker.BakedCubeTexture tex = entry.getValue();

                            try {
                                SkinCache.CachedTexture result = this.mineSkinClient.uploadPng(modelName + "#" + sha.substring(0, 8), tex.pngBytes());
                                this.skinCache.put(sha, result);
                                this.skinCache.save();
                                uploaded++;
                                this.runOnMainThread(() -> this.applyUploadedTexture(key, modelName, sha, result, onTexturesUpdated));
                            } catch (InterruptedException ie) {
                                Thread.currentThread().interrupt();
                                throw ie;
                            } catch (Exception ex) {
                                failed++;
                                this.logger.warning("[Bake] Failed uploading cube hash " + sha.substring(0, 8) + ": " + ex.getMessage());
                            }

                            if (onProgress != null) {
                                onProgress.accept(new ModelRegistry.BakeProgress(cachedCount + index, totalUnique, uploaded, cachedCount, failed));
                            }
                        }

                        boolean complete = failed == 0;
                        baked.setFullyBaked(complete);
                        this.runOnMainThread(() -> {
                            BakedModel current = this.models.get(key);
                            if (current != null) {
                                current.setFullyBaked(complete && this.allTexturesResolved(current));
                            }

                            this.notifyModelUpdated(modelName);
                        });
                        future.complete(new ModelRegistry.BakeProgress(totalUnique, totalUnique, uploaded, cachedCount, failed));
                    } catch (Exception ex) {
                        future.completeExceptionally(ex);
                    }
                }
            );
        return future;
    }

    private void applyUploadedTexture(String key, String modelName, String sha, SkinCache.CachedTexture texture, Runnable onTexturesUpdated) {
        BakedModel target = this.models.get(key);
        if (target != null) {
            target.updateItemsByHash(sha, BakedModel.createHeadItem(texture));
            this.notifyModelUpdated(modelName);
        }

        if (onTexturesUpdated != null) {
            onTexturesUpdated.run();
        }
    }

    private int countHeadTextures(BakedModel model) {
        Set<String> hashes = new HashSet<>();

        for (BakedModel.BakedPart part : model.getPartsSnapshot().values()) {
            if (!part.blockDisplay() && part.textureSha256() != null) {
                hashes.add(part.textureSha256());
            }
        }

        return hashes.size();
    }

    private boolean allTexturesResolved(BakedModel model) {
        for (BakedModel.BakedPart part : model.getPartsSnapshot().values()) {
            if (!part.blockDisplay() && part.textureSha256() != null && this.skinCache.get(part.textureSha256()) == null) {
                return false;
            }
        }

        return true;
    }

    public CompletableFuture<ModelRegistry.BakeAllProgress> bakeAllAndUploadAsync(Consumer<String> onModelStart) {
        List<String> modelNames = this.listModelFiles();
        CompletableFuture<ModelRegistry.BakeAllProgress> chain = CompletableFuture.completedFuture(
            new ModelRegistry.BakeAllProgress(0, modelNames.size(), 0, 0, 0, 0)
        );

        for (String modelName : modelNames) {
            chain = chain.thenCompose(
                previous -> {
                    if (onModelStart != null) {
                        onModelStart.accept(modelName);
                    }

                    return this.bakeAndUploadAsync(modelName, false, null, null)
                        .handle(
                            (progress, error) -> {
                                if (error != null) {
                                    this.logger.warning("[Bake] Failed model " + modelName + ": " + error.getMessage());
                                    return new ModelRegistry.BakeAllProgress(
                                        previous.doneModels() + 1,
                                        previous.totalModels(),
                                        previous.uploaded(),
                                        previous.cached(),
                                        previous.failedModels() + 1,
                                        previous.failedTextures()
                                    );
                                } else {
                                    int failedModels = previous.failedModels() + (progress.failed() > 0 ? 1 : 0);
                                    return new ModelRegistry.BakeAllProgress(
                                        previous.doneModels() + 1,
                                        previous.totalModels(),
                                        previous.uploaded() + progress.uploaded(),
                                        previous.cached() + progress.cached(),
                                        failedModels,
                                        previous.failedTextures() + progress.failed()
                                    );
                                }
                            }
                        );
                }
            );
        }

        return chain;
    }

    private Map<String, CubeSkinBaker.BakedCubeTexture> bakeCubeTextures(BbModel parsed) {
        Map<String, CubeSkinBaker.BakedCubeTexture> out = new LinkedHashMap<>();

        for (BbCube cube : parsed.getAllCubes()) {
            out.put(cube.getUuid(), CubeSkinBaker.bake(parsed, cube));
        }

        return out;
    }

    public File resolveModelFile(String modelName) {
        String clean = stripExtension(modelName);
        File exact = new File(this.modelsDir, clean + ".bbmodel");
        if (exact.isFile()) {
            return exact;
        }

        File[] all = this.modelsDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".bbmodel"));
        if (all != null) {
            for (File f : all) {
                if (stripExtension(f.getName()).equalsIgnoreCase(clean)) {
                    return f;
                }
            }
        }

        return null;
    }

    public void shutdown() {
        this.bakeExecutor.shutdownNow();
    }

    private static String normalizeKey(String name) {
        return stripExtension(name).toLowerCase();
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf(46);
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public record BakeAllProgress(int doneModels, int totalModels, int uploaded, int cached, int failedModels, int failedTextures) {
    }

    public record BakeProgress(int done, int total, int uploaded, int cached, int failed) {
    }
}
