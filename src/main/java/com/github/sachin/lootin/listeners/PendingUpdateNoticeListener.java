package com.github.sachin.lootin.listeners;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PendingUpdateNoticeListener implements Listener {
    private final JavaPlugin plugin;
    private final Path noticeFile;

    public PendingUpdateNoticeListener(JavaPlugin plugin) {
        this.plugin = plugin;
        this.noticeFile = plugin.getDataFolder().toPath().resolve("pending-update-notice.txt");
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.isOp() && !player.hasPermission("lootin.admin")) {
            return;
        }
        if (!Files.isRegularFile(noticeFile)) {
            return;
        }

        try {
            String version = Files.readString(noticeFile, StandardCharsets.UTF_8).trim();
            Files.delete(noticeFile);

            String update = version.isEmpty() ? "a new version" : "Lootin v" + version;
            player.sendMessage(ChatColor.GOLD + "[Lootin] " + ChatColor.GREEN
                    + update + ChatColor.GREEN
                    + " has been downloaded and staged. It will be installed on the next full server restart.");
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not deliver the pending update notice: " + exception.getMessage());
        }
    }
}
