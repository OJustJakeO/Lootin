package com.github.sachin.lootin.listeners;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class AdminBrandingListener implements Listener {
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.isOp() && !player.hasPermission("lootin.admin")) {
            return;
        }

        player.sendMessage(ChatColor.GOLD + "Lootin " + ChatColor.GREEN + "has loaded!");
        player.sendMessage(ChatColor.GRAY + "Made by " + ChatColor.YELLOW + "FishCrazy004"
                + ChatColor.GRAY + ".");
        player.sendMessage(ChatColor.GRAY + "Any issues? Contact " + ChatColor.AQUA + "just_jake"
                + ChatColor.GRAY + " on Discord.");
    }
}
