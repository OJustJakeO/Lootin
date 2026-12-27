package com.github.sachin.lootin.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReleaseUpdater {
    private static final String RELEASE_API =
            "https://api.github.com/repos/OJustJakeO/Lootin/releases/latest";
    private static final long MAX_JAR_BYTES = 25L * 1024L * 1024L;

    private ReleaseUpdater() {}

    public static void check(JavaPlugin plugin) {
        if (!plugin.getConfig().getBoolean("auto-update", true)) {
            plugin.getLogger().info("Automatic updates are disabled in config.yml.");
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                HttpClient client = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(10))
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .build();

                HttpRequest request = HttpRequest.newBuilder(URI.create(RELEASE_API))
                        .timeout(Duration.ofSeconds(20))
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "Lootin-Minecraft-Plugin")
                        .GET().build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    throw new IllegalStateException("GitHub release check returned HTTP " + response.statusCode());
                }

                JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
                if (release.has("draft") && release.get("draft").getAsBoolean()
                        || release.has("prerelease") && release.get("prerelease").getAsBoolean()) {
                    plugin.getLogger().info("No stable published Lootin release is available.");
                    return;
                }

                String tag = release.get("tag_name").getAsString();
                String latest = tag.startsWith("v") ? tag.substring(1) : tag;
                String current = plugin.getDescription().getVersion();
                if (compareVersions(latest, current) <= 0) {
                    plugin.getLogger().info("Lootin is up to date (v" + current + ").");
                    return;
                }

                JsonArray assets = release.getAsJsonArray("assets");
                String downloadUrl = null;
                for (int i = 0; i < assets.size(); i++) {
                    JsonObject asset = assets.get(i).getAsJsonObject();
                    String name = asset.get("name").getAsString();
                    if (name.startsWith("Lootin-") && name.endsWith(".jar")) {
                        downloadUrl = asset.get("browser_download_url").getAsString();
                        break;
                    }
                }
                if (downloadUrl == null) {
                    throw new IllegalStateException("The latest release has no Lootin JAR asset.");
                }

                Path pluginFile = Path.of(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
                Path updateDir = pluginFile.getParent().resolve("update");
                Files.createDirectories(updateDir);
                Path stagedFile = updateDir.resolve(pluginFile.getFileName().toString());
                Path tempFile = Files.createTempFile(updateDir, "lootin-update-", ".tmp");

                try {
                    HttpRequest download = HttpRequest.newBuilder(URI.create(downloadUrl))
                            .timeout(Duration.ofMinutes(2))
                            .header("User-Agent", "Lootin-Minecraft-Plugin")
                            .GET().build();
                    HttpResponse<InputStream> jarResponse = client.send(download, HttpResponse.BodyHandlers.ofInputStream());
                    if (jarResponse.statusCode() != 200) {
                        jarResponse.body().close();
                        throw new IllegalStateException("JAR download returned HTTP " + jarResponse.statusCode());
                    }
                    try (InputStream input = jarResponse.body()) {
                        long copied = Files.copy(input, tempFile, StandardCopyOption.REPLACE_EXISTING);
                        if (copied < 1024 || copied > MAX_JAR_BYTES) {
                            throw new IllegalStateException("Downloaded JAR has an invalid size: " + copied + " bytes.");
                        }
                    }
                    try {
                        Files.move(tempFile, stagedFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException ignored) {
                        Files.move(tempFile, stagedFile, StandardCopyOption.REPLACE_EXISTING);
                    }
                } finally {
                    Files.deleteIfExists(tempFile);
                }

                plugin.getLogger().info("Downloaded Lootin v" + latest + " to plugins/update/"
                        + stagedFile.getFileName() + ". Paper will install it on the next full server restart.");
            } catch (Exception exception) {
                plugin.getLogger().warning("Automatic update check failed: " + exception.getMessage());
            }
        });
    }

    private static int compareVersions(String left, String right) {
        int[] a = numericParts(left);
        int[] b = numericParts(right);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int av = i < a.length ? a[i] : 0;
            int bv = i < b.length ? b[i] : 0;
            if (av != bv) return Integer.compare(av, bv);
        }
        return 0;
    }

    private static int[] numericParts(String version) {
        Matcher matcher = Pattern.compile("\\d+").matcher(version);
        java.util.ArrayList<Integer> parts = new java.util.ArrayList<>();
        while (matcher.find()) parts.add(Integer.parseInt(matcher.group()));
        return parts.stream().mapToInt(Integer::intValue).toArray();
    }
}
