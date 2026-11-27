package com.akesfarlands;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class AkesFarlandsPlugin extends JavaPlugin {

    private static final long SIX_HOURS_TICKS = 6L * 60L * 60L * 20L;
    private static final long FIFTEEN_MINUTES_TICKS = 15L * 60L * 20L;
    private static final double TELEPORT_RADIUS = 2.5;
    private static final long TELEPORT_COOLDOWN_MS = 5000L;

    // Portala girince isinlanilacak hedef koordinatlar (FarLands)
    private static final double TARGET_X = 12550821.0;
    private static final double TARGET_Y = 100.0;
    private static final double TARGET_Z = 12550821.0;

    private BukkitTask autoScheduleTask;
    private BukkitTask activeEffectTask;
    private BukkitTask closePortalTask;

    private Location activePortalLocation;
    private boolean portalOpen = false;
    private final Map<UUID, Long> lastTeleportTimes = new HashMap<>();

    @Override
    public void onEnable() {
        startAutoSchedule();
    }

    @Override
    public void onDisable() {
        closePortal();
        if (autoScheduleTask != null) {
            autoScheduleTask.cancel();
            autoScheduleTask = null;
        }
    }

    private void startAutoSchedule() {
        if (autoScheduleTask != null) {
            autoScheduleTask.cancel();
        }

        autoScheduleTask = new BukkitRunnable() {
            @Override
            public void run() {
                World world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
                if (world == null) return;

                double x = 0.5;
                double z = 0.5;
                double y = world.getHighestBlockYAt((int) x, (int) z) + 1.0;

                openPortal(new Location(world, x, y, z));
            }
        }.runTaskTimer(this, SIX_HOURS_TICKS, SIX_HOURS_TICKS);
    }

    public void openPortal(Location location) {
        if (location == null || location.getWorld() == null) return;

        closePortal();

        this.activePortalLocation = location.clone();
        this.portalOpen = true;

        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();

        Bukkit.broadcastMessage("Farlands portalı açıldı! (" + x + ", " + y + ", " + z + ")");

        location.getWorld().playSound(location, Sound.BLOCK_END_PORTAL_SPAWN, 1.0f, 1.0f);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 0.8f, 1.0f);
        }

        Particle.DustOptions whiteDust = new Particle.DustOptions(Color.WHITE, 1.8f);

        activeEffectTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!portalOpen || activePortalLocation == null || activePortalLocation.getWorld() == null) {
                    cancel();
                    return;
                }

                World world = activePortalLocation.getWorld();
                Location center = activePortalLocation.clone().add(0.5, 0.5, 0.5);

                world.spawnParticle(Particle.REDSTONE, center, 35, 1.2, 1.2, 1.2, 0.02, whiteDust);
                world.spawnParticle(Particle.END_ROD, center, 15, 1.0, 1.2, 1.0, 0.03);
                world.spawnParticle(Particle.FLASH, center, 1, 0, 0, 0, 0);

                checkAndTeleportNearbyPlayers(center);
            }
        }.runTaskTimer(this, 0L, 5L);

        closePortalTask = new BukkitRunnable() {
            @Override
            public void run() {
                closePortal();
            }
        }.runTaskLater(this, FIFTEEN_MINUTES_TICKS);
    }

    private void checkAndTeleportNearbyPlayers(Location portalCenter) {
        World portalWorld = portalCenter.getWorld();
        if (portalWorld == null) return;

        long now = System.currentTimeMillis();
        Location destination = new Location(portalWorld, TARGET_X, TARGET_Y, TARGET_Z);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.getWorld().equals(portalWorld)) continue;

            if (player.getLocation().distanceSquared(portalCenter) <= TELEPORT_RADIUS * TELEPORT_RADIUS) {
                Long lastTeleport = lastTeleportTimes.get(player.getUniqueId());
                if (lastTeleport != null && (now - lastTeleport) < TELEPORT_COOLDOWN_MS) {
                    continue;
                }

                lastTeleportTimes.put(player.getUniqueId(), now);
                player.teleport(destination);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
            }
        }
    }

    public void closePortal() {
        portalOpen = false;
        activePortalLocation = null;
        lastTeleportTimes.clear();

        if (activeEffectTask != null) {
            activeEffectTask.cancel();
            activeEffectTask = null;
        }

        if (closePortalTask != null) {
            closePortalTask.cancel();
            closePortalTask = null;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("farlandsportal")) {
            return false;
        }

        if (!sender.hasPermission("akesfarlands.admin")) {
            sender.sendMessage("Bu komutu kullanma yetkin yok.");
            return true;
        }

        if (args.length != 3) {
            sender.sendMessage("Kullanım: /farlandsportal <x> <y> <z>");
            return true;
        }

        try {
            double x = Double.parseDouble(args[0]);
            double y = Double.parseDouble(args[1]);
            double z = Double.parseDouble(args[2]);

            World world = null;
            if (sender instanceof Player player) {
                world = player.getWorld();
            } else if (!Bukkit.getWorlds().isEmpty()) {
                world = Bukkit.getWorlds().get(0);
            }

            if (world == null) {
                sender.sendMessage("Aktif dünya bulunamadı.");
                return true;
            }

            openPortal(new Location(world, x, y, z));
            sender.sendMessage("Portal spawnlandı: (" + (int) x + ", " + (int) y + ", " + (int) z + ")");
        } catch (NumberFormatException ex) {
            sender.sendMessage("Koordinatlar geçerli sayı olmalıdır. Kullanım: /farlandsportal <x> <y> <z>");
        }

        return true;
    }
}
