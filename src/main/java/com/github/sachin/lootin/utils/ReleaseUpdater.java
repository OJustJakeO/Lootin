package com.github.sachin.lootin.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.jar.JarFile;

public final class ReleaseUpdater {
    private static final String RELEASE_API =
            "https://api.github.com/repos/OJustJakeO/Lootin/releases/latest";
    private static final long MAX_JAR_BYTES = 25L * 1024L * 1024L;
    private static final int MAX_CHECKSUM_BYTES = 64 * 1024;
    private static final Pattern STABLE_VERSION = Pattern.compile("^v?(\\d+)\\.(\\d+)\\.(\\d+)$");
    private static final Set<String> DOWNLOAD_HOSTS = Set.of(
            "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com");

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
                        .header("X-GitHub-Api-Version", "2022-11-28")
                        .GET().build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 404) {
                    // GitHub returns 404 from /releases/latest when the repository has
                    // no published stable release yet (for example, only prereleases exist).
                    plugin.getLogger().info("No stable Lootin release is published yet; automatic updates will retry on next startup.");
                    return;
                }
                if (response.statusCode() != 200) {
                    throw new IllegalStateException("GitHub release check returned HTTP " + response.statusCode());
                }

                JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
                if (release.get("draft").getAsBoolean() || release.get("prerelease").getAsBoolean()) {
                    plugin.getLogger().info("No stable published Lootin release is available.");
                    return;
                }

                String tag = release.get("tag_name").getAsString();
                Matcher latestMatcher = STABLE_VERSION.matcher(tag);
                String current = plugin.getDescription().getVersion();
                Matcher currentMatcher = STABLE_VERSION.matcher(current);
                if (!latestMatcher.matches() || !currentMatcher.matches()) {
                    throw new IllegalStateException("Release tag or installed version is not a supported stable version.");
                }
                if (compareVersions(latestMatcher, currentMatcher) <= 0) {
                    plugin.getLogger().info("Lootin is up to date (v" + current + ").");
                    return;
                }

                JsonArray assets = release.getAsJsonArray("assets");
                String jarName = null;
                String jarUrl = null;
                String checksumUrl = null;
                for (int i = 0; i < assets.size(); i++) {
                    JsonObject asset = assets.get(i).getAsJsonObject();
                    String name = asset.get("name").getAsString();
                    if (name.matches("Lootin-[0-9]+\\.[0-9]+\\.[0-9]+\\.jar")) {
                        if (jarName != null) {
                            throw new IllegalStateException("Release contains multiple Lootin JAR assets.");
                        }
                        long declaredSize = asset.get("size").getAsLong();
                        if (declaredSize < 1024 || declaredSize > MAX_JAR_BYTES) {
                            throw new IllegalStateException("Release JAR has an invalid declared size.");
                        }
                        jarName = name;
                        jarUrl = asset.get("browser_download_url").getAsString();
                    } else if ("SHA256SUMS.txt".equals(name)) {
                        if (checksumUrl != null) {
                            throw new IllegalStateException("Release contains multiple checksum manifests.");
                        }
                        checksumUrl = asset.get("browser_download_url").getAsString();
                    }
                }
                String expectedJarName = "Lootin-" + tag.replaceFirst("^[vV]", "") + ".jar";
                if (jarName == null || checksumUrl == null || !expectedJarName.equals(jarName)) {
                    throw new IllegalStateException("Release must contain the version-matched Lootin JAR and SHA256SUMS.txt.");
                }

                String expectedHash = readExpectedHash(client, checksumUrl, jarName);
                Path pluginFile = Path.of(plugin.getClass().getProtectionDomain()
                        .getCodeSource().getLocation().toURI()).toAbsolutePath().normalize();
                if (!Files.isRegularFile(pluginFile) || !pluginFile.getFileName().toString().endsWith(".jar")) {
                    throw new IllegalStateException("Could not safely identify the installed plugin JAR.");
                }

                Path updateDir = pluginFile.getParent().resolve("update");
                Files.createDirectories(updateDir);
                if (Files.isSymbolicLink(updateDir)) {
                    throw new IllegalStateException("Refusing to use a symbolic-link update directory.");
                }
                Path stagedFile = updateDir.resolve(pluginFile.getFileName().toString());
                if (Files.isSymbolicLink(stagedFile)) {
                    throw new IllegalStateException("Refusing to replace a symbolic-link update target.");
                }
                Path tempFile = Files.createTempFile(updateDir, "lootin-update-", ".tmp");
                try {
                    downloadToFile(client, jarUrl, tempFile, MAX_JAR_BYTES);
                    String actualHash = sha256(tempFile);
                    if (!MessageDigest.isEqual(
                            expectedHash.getBytes(StandardCharsets.US_ASCII),
                            actualHash.getBytes(StandardCharsets.US_ASCII))) {
                        throw new IllegalStateException("Downloaded JAR failed SHA-256 verification.");
                    }
                    try (JarFile jar = new JarFile(tempFile.toFile())) {
                        if (jar.getEntry("plugin.yml") == null) {
                            throw new IllegalStateException("Downloaded file is not a Lootin plugin JAR.");
                        }
                    }
                    try {
                        Files.move(tempFile, stagedFile, StandardCopyOption.REPLACE_EXISTING,
                                StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException ignored) {
                        Files.move(tempFile, stagedFile, StandardCopyOption.REPLACE_EXISTING);
                    }
                } finally {
                    Files.deleteIfExists(tempFile);
                }

                // Persist a one-shot notice so an administrator is informed after the
                // downloaded update has been staged, even if the server restarts first.
                Files.writeString(plugin.getDataFolder().toPath().resolve("pending-update-notice.txt"),
                        tag, StandardCharsets.UTF_8);
                plugin.getLogger().info("Verified and staged Lootin " + tag + " in plugins/update/."
                        + " An administrator will be notified on their next join. Paper will install it on the next full server restart.");
            } catch (Exception exception) {
                plugin.getLogger().warning("Automatic update check failed safely: " + exception.getMessage());
            }
        });
    }

    private static String readExpectedHash(HttpClient client, String checksumUrl, String jarName) throws Exception {
        byte[] bytes = downloadBytes(client, checksumUrl, MAX_CHECKSUM_BYTES);
        String manifest = new String(bytes, StandardCharsets.UTF_8);
        for (String line : manifest.split("\\R")) {
            String[] fields = line.trim().split("\\s+", 2);
            if (fields.length == 2 && fields[0].matches("[a-fA-F0-9]{64}")) {
                String filename = fields[1].replaceFirst("^\\*", "");
                if (jarName.equals(filename)) {
                    return fields[0].toLowerCase(java.util.Locale.ROOT);
                }
            }
        }
        throw new IllegalStateException("SHA256SUMS.txt does not contain a valid checksum for " + jarName + ".");
    }

    private static byte[] downloadBytes(HttpClient client, String url, int maxBytes) throws Exception {
        HttpResponse<InputStream> response = sendDownload(client, url);
        try (InputStream input = response.body(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IllegalStateException("Downloaded release metadata exceeds the size limit.");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private static void downloadToFile(HttpClient client, String url, Path destination, long maxBytes)
            throws Exception {
        HttpResponse<InputStream> response = sendDownload(client, url);
        try (InputStream input = response.body();
             var output = Files.newOutputStream(destination, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IllegalStateException("Downloaded JAR exceeds the size limit.");
                }
                output.write(buffer, 0, read);
            }
            if (total < 1024) {
                throw new IllegalStateException("Downloaded JAR is unexpectedly small.");
            }
        }
    }

    private static HttpResponse<InputStream> sendDownload(HttpClient client, String url) throws Exception {
        URI uri = URI.create(url);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || !"github.com".equalsIgnoreCase(uri.getHost())) {
            throw new IllegalStateException("Refusing a release asset URL outside official GitHub HTTPS.");
        }
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMinutes(2))
                .header("User-Agent", "Lootin-Minecraft-Plugin")
                .GET().build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        String finalHost = response.uri().getHost();
        if (!"https".equalsIgnoreCase(response.uri().getScheme())
                || finalHost == null || !DOWNLOAD_HOSTS.contains(finalHost.toLowerCase(java.util.Locale.ROOT))) {
            response.body().close();
            throw new IllegalStateException("GitHub redirected the release download to an untrusted host.");
        }
        if (response.statusCode() != 200) {
            response.body().close();
            throw new IllegalStateException("GitHub asset download returned HTTP " + response.statusCode());
        }
        return response;
    }

    private static String sha256(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static int compareVersions(Matcher left, Matcher right) {
        for (int i = 1; i <= 3; i++) {
            int comparison = new java.math.BigInteger(left.group(i))
                    .compareTo(new java.math.BigInteger(right.group(i)));
            if (comparison != 0) return comparison;
        }
        return 0;
    }
}
