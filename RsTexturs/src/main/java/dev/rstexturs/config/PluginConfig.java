package dev.rstexturs.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class PluginConfig {
    private final JavaPlugin plugin;
    private String mineSkinApiKey;
    private String mineSkinUserAgent;
    private String mineSkinVisibility;
    private int requestTimeoutSeconds;
    private int maxJobPolls;
    private long pollIntervalMs;
    private int sampleIntervalTicks;
    private boolean precomputeAnimations;
    private double defaultViewDistance;
    private boolean solidColorBlockDisplay;
    private double solidColorTolerance;
    private boolean autoBakeOnStart;
    private boolean cleanUnusedCacheOnReload;
    private boolean sendHeadSignature;
    private int hologramUpdateIntervalTicks;
    private long clickCooldownMs;

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.reload();
    }

    public void reload() {
        this.plugin.saveDefaultConfig();
        this.plugin.reloadConfig();
        FileConfiguration cfg = this.plugin.getConfig();
        this.mineSkinApiKey = trimToEmpty(cfg.getString("mineskin.api-key", ""));
        this.mineSkinUserAgent = nonBlankOrDefault(cfg.getString("mineskin.user-agent", "RsTexturs/1.0"), "RsTexturs/1.0");
        this.mineSkinVisibility = nonBlankOrDefault(cfg.getString("mineskin.visibility", "unlisted"), "unlisted");
        this.requestTimeoutSeconds = Math.max(5, cfg.getInt("mineskin.request-timeout-seconds", 45));
        this.maxJobPolls = Math.max(5, cfg.getInt("mineskin.max-job-polls", 60));
        this.pollIntervalMs = Math.max(500L, cfg.getLong("mineskin.poll-interval-ms", 1500L));
        this.sampleIntervalTicks = Math.max(1, Math.min(20, cfg.getInt("animation.sample-interval-ticks", 2)));
        this.precomputeAnimations = cfg.getBoolean("animation.precompute-animations", true);
        this.defaultViewDistance = Math.max(8.0, cfg.getDouble("animation.default-view-distance", 48.0));
        this.solidColorBlockDisplay = cfg.getBoolean("baking.solid-color-block-display", false);
        this.solidColorTolerance = Math.max(0.0, cfg.getDouble("baking.solid-color-tolerance", 10.0));
        this.autoBakeOnStart = cfg.getBoolean("baking.auto-bake-on-start", true);
        this.cleanUnusedCacheOnReload = cfg.getBoolean("cache.clean-unused-on-reload", false);
        this.sendHeadSignature = cfg.getBoolean("heads.send-signature", true);
        this.hologramUpdateIntervalTicks = Math.max(5, cfg.getInt("hologram.update-interval-ticks", 20));
        this.clickCooldownMs = Math.max(0L, cfg.getLong("interaction.click-cooldown-ms", 150L));
        String atlas = cfg.getString("gui.sprite-atlas", "auto");
        Style.setSpriteAtlas(atlas == null || atlas.equalsIgnoreCase("auto") ? ServerVersion.itemSpriteAtlas() : atlas);
    }

    public void setMineSkinApiKey(String apiKey) {
        String sanitized = trimToEmpty(apiKey);
        this.mineSkinApiKey = sanitized;
        this.plugin.getConfig().set("mineskin.api-key", sanitized);
        this.plugin.saveConfig();
    }

    public boolean hasMineSkinApiKey() {
        return !this.mineSkinApiKey.isEmpty();
    }

    public String getMineSkinApiKey() {
        return this.mineSkinApiKey;
    }

    public String getMineSkinUserAgent() {
        return this.mineSkinUserAgent;
    }

    public String getMineSkinVisibility() {
        return this.mineSkinVisibility;
    }

    public int getRequestTimeoutSeconds() {
        return this.requestTimeoutSeconds;
    }

    public int getMaxJobPolls() {
        return this.maxJobPolls;
    }

    public long getPollIntervalMs() {
        return this.pollIntervalMs;
    }

    public int getSampleIntervalTicks() {
        return this.sampleIntervalTicks;
    }

    public boolean isPrecomputeAnimations() {
        return this.precomputeAnimations;
    }

    public double getDefaultViewDistance() {
        return this.defaultViewDistance;
    }

    public boolean isSolidColorBlockDisplay() {
        return this.solidColorBlockDisplay;
    }

    public double getSolidColorTolerance() {
        return this.solidColorTolerance;
    }

    public boolean isAutoBakeOnStart() {
        return this.autoBakeOnStart;
    }

    public boolean isCleanUnusedCacheOnReload() {
        return this.cleanUnusedCacheOnReload;
    }

    public boolean isSendHeadSignature() {
        return this.sendHeadSignature;
    }

    public int getHologramUpdateIntervalTicks() {
        return this.hologramUpdateIntervalTicks;
    }

    public long getClickCooldownMs() {
        return this.clickCooldownMs;
    }

    private static String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    private static String nonBlankOrDefault(String s, String def) {
        return s != null && !s.isBlank() ? s.trim() : def;
    }
}
