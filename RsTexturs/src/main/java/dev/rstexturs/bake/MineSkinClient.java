package dev.rstexturs.bake;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rstexturs.config.PluginConfig;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.logging.Logger;

public final class MineSkinClient {
    private static final String BASE_URL = "https://api.mineskin.org";
    private final PluginConfig config;
    private final Logger logger;
    private final HttpClient http;
    private volatile long nextAllowedRequestAtMs = 0L;

    public MineSkinClient(PluginConfig config, Logger logger) {
        this.config = config;
        this.logger = logger;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15L)).build();
    }

    public synchronized SkinCache.CachedTexture uploadPng(String label, byte[] pngBytes) throws IOException, InterruptedException {
        if (!this.config.hasMineSkinApiKey()) {
            throw new IllegalStateException("No MineSkin API key configured. Run /rstexturs setkey <key>.");
        }

        Exception lastError = null;

        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                this.waitRateLimitWindow();
                String jobId = this.submitQueueUpload(pngBytes);
                return this.pollUntilComplete(label, jobId);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw ie;
            } catch (Exception ex) {
                lastError = ex;
                if (attempt < 3) {
                    long backoffMs = 2500L * attempt;
                    this.logger
                        .warning(
                            "[MineSkin] Upload failed for " + label + " (attempt " + attempt + "/3): " + ex.getMessage() + " - retrying in " + backoffMs + "ms"
                        );
                    Thread.sleep(backoffMs);
                }
            }
        }

        throw new IOException(
            "MineSkin upload failed after 3 attempts for " + label + ": " + (lastError != null ? lastError.getMessage() : "unknown error"), lastError
        );
    }

    private void waitRateLimitWindow() throws InterruptedException {
        long now = System.currentTimeMillis();
        long wait = this.nextAllowedRequestAtMs - now;
        if (wait > 0L) {
            Thread.sleep(wait);
        }
    }

    private String submitQueueUpload(byte[] pngBytes) throws IOException, InterruptedException {
        String boundary = "----RsTextursBoundary" + UUID.randomUUID().toString().replace("-", "");
        byte[] multipartBody = buildMultipart(boundary, pngBytes, this.config.getMineSkinVisibility());
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("https://api.mineskin.org/v2/queue"))
            .timeout(Duration.ofSeconds(this.config.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + this.config.getMineSkinApiKey())
            .header("User-Agent", this.config.getMineSkinUserAgent())
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(BodyPublishers.ofByteArray(multipartBody))
            .build();
        HttpResponse<String> response = this.http.send(request, BodyHandlers.ofString(StandardCharsets.UTF_8));
        JsonObject json = parseJsonOrNull(response.body());
        this.updateRateLimit(json);
        if (response.statusCode() == 429) {
            long retryMs = 3000L;
            this.nextAllowedRequestAtMs = Math.max(this.nextAllowedRequestAtMs, System.currentTimeMillis() + retryMs);
            throw new IOException("MineSkin rate limit (HTTP 429): " + extractError(json, response.body()));
        }

        if (response.statusCode() >= 200 && response.statusCode() < 300 && json != null) {
            JsonObject job = json.has("job") && json.get("job").isJsonObject() ? json.getAsJsonObject("job") : null;
            if (job != null && job.has("id")) {
                return job.get("id").getAsString();
            } else {
                throw new IOException("MineSkin /v2/queue response missing job.id: " + response.body());
            }
        } else {
            throw new IOException("MineSkin HTTP " + response.statusCode() + ": " + extractError(json, response.body()));
        }
    }

    private SkinCache.CachedTexture pollUntilComplete(String label, String jobId) throws IOException, InterruptedException {
        int maxPolls = this.config.getMaxJobPolls();
        long intervalMs = this.config.getPollIntervalMs();

        for (int poll = 0; poll < maxPolls; poll++) {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.mineskin.org/v2/queue/" + jobId))
                .timeout(Duration.ofSeconds(this.config.getRequestTimeoutSeconds()))
                .header("Authorization", "Bearer " + this.config.getMineSkinApiKey())
                .header("User-Agent", this.config.getMineSkinUserAgent())
                .GET()
                .build();
            HttpResponse<String> response = this.http.send(request, BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonObject json = parseJsonOrNull(response.body());
            if (response.statusCode() < 200 || response.statusCode() >= 300 || json == null) {
                throw new IOException("MineSkin poll HTTP " + response.statusCode() + ": " + extractError(json, response.body()));
            }

            JsonObject job = json.has("job") && json.get("job").isJsonObject() ? json.getAsJsonObject("job") : null;
            String status = job != null && job.has("status") ? job.get("status").getAsString() : "";
            if ("completed".equalsIgnoreCase(status)) {
                JsonObject skinObj = json.has("skin") && json.get("skin").isJsonObject() ? json.getAsJsonObject("skin") : null;
                if (skinObj == null && job.has("result") && !job.get("result").isJsonNull()) {
                    skinObj = this.fetchSkinById(job.get("result").getAsString());
                }

                if (skinObj == null) {
                    throw new IOException("MineSkin job " + jobId + " completed without skin payload");
                }

                return extractTexture(skinObj);
            }

            if ("failed".equalsIgnoreCase(status)) {
                throw new IOException("MineSkin job " + jobId + " for " + label + " failed: " + extractError(json, response.body()));
            }

            Thread.sleep(intervalMs);
        }

        throw new IOException("MineSkin job " + jobId + " timed out while baking " + label);
    }

    private JsonObject fetchSkinById(String skinId) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("https://api.mineskin.org/v2/skins/" + skinId))
            .timeout(Duration.ofSeconds(this.config.getRequestTimeoutSeconds()))
            .header("Authorization", "Bearer " + this.config.getMineSkinApiKey())
            .header("User-Agent", this.config.getMineSkinUserAgent())
            .GET()
            .build();
        HttpResponse<String> response = this.http.send(request, BodyHandlers.ofString(StandardCharsets.UTF_8));
        JsonObject json = parseJsonOrNull(response.body());
        return json != null && json.has("skin") && json.get("skin").isJsonObject() ? json.getAsJsonObject("skin") : json;
    }

    private void updateRateLimit(JsonObject json) {
        if (json != null && json.has("rateLimit") && json.get("rateLimit").isJsonObject()) {
            JsonObject rl = json.getAsJsonObject("rateLimit");
            if (rl.has("next") && rl.get("next").isJsonObject()) {
                JsonObject next = rl.getAsJsonObject("next");
                if (next.has("relative") && next.get("relative").isJsonPrimitive()) {
                    long rel = next.get("relative").getAsLong();
                    if (rel > 0L) {
                        this.nextAllowedRequestAtMs = Math.max(this.nextAllowedRequestAtMs, System.currentTimeMillis() + rel);
                    }
                }
            }
        }
    }

    private static SkinCache.CachedTexture extractTexture(JsonObject skinObj) throws IOException {
        JsonObject tex = skinObj.has("texture") && skinObj.get("texture").isJsonObject() ? skinObj.getAsJsonObject("texture") : null;
        if (tex == null) {
            throw new IOException("Skin payload missing texture object");
        }

        String value = "";
        String signature = "";
        if (tex.has("data") && tex.get("data").isJsonObject()) {
            JsonObject data = tex.getAsJsonObject("data");
            value = getStr(data, "value");
            signature = getStr(data, "signature");
        }

        String url = "";
        if (tex.has("url") && tex.get("url").isJsonObject()) {
            url = getStr(tex.getAsJsonObject("url"), "skin");
        }

        if (value.isBlank() && url.isBlank()) {
            throw new IOException("MineSkin returned empty texture value and url");
        } else {
            return new SkinCache.CachedTexture(value, signature, url);
        }
    }

    private static byte[] buildMultipart(String boundary, byte[] pngBytes, String visibility) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(pngBytes.length + 512);
        writeField(out, boundary, "visibility", visibility != null ? visibility : "unlisted");
        writeField(out, boundary, "variant", "classic");
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write("Content-Disposition: form-data; name=\"file\"; filename=\"cube.png\"\r\n".getBytes(StandardCharsets.UTF_8));
        out.write("Content-Type: image/png\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        out.write(pngBytes);
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private static void writeField(ByteArrayOutputStream out, String boundary, String name, String val) throws IOException {
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write((val + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject parseJsonOrNull(String body) {
        if (body != null && !body.isBlank()) {
            try {
                JsonElement el = JsonParser.parseString(body);
                return el.isJsonObject() ? el.getAsJsonObject() : null;
            } catch (Exception ignored) {
                return null;
            }
        } else {
            return null;
        }
    }

    private static String extractError(JsonObject json, String raw) {
        if (json != null && json.has("errors") && json.get("errors").isJsonArray() && !json.getAsJsonArray("errors").isEmpty()) {
            JsonElement first = json.getAsJsonArray("errors").get(0);
            if (first.isJsonObject()) {
                JsonObject eo = first.getAsJsonObject();
                return getStr(eo, "code") + ": " + getStr(eo, "message");
            }
        }

        return raw != null ? raw : "unknown error";
    }

    private static String getStr(JsonObject obj, String key) {
        return obj != null && obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : "";
    }
}
