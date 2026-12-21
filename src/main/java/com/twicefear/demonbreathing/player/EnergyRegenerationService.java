package com.twicefear.demonbreathing.player;

import com.twicefear.demonbreathing.DemonBreathing;
import com.twicefear.demonbreathing.breathing.BreathingProfile;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Regenerates breathing energy for online players without potion effects. */
public final class EnergyRegenerationService {
    private final DemonBreathing plugin;
    private BukkitTask task;

    public EnergyRegenerationService(DemonBreathing plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long period = Math.max(1L, plugin.getConfig().getLong("energy.regeneration-period-ticks", 20L));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::regenerate, period, period);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void regenerate() {
        int amount = Math.max(0, plugin.getConfig().getInt("energy.regeneration-per-period", 3));
        int maximum = Math.max(1, plugin.getConfig().getInt("energy.maximum", 100));
        if (amount == 0) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            BreathingProfile profile = plugin.players().get(player);
            if (profile.energy() >= maximum) continue;
            profile.energy(Math.min(maximum, profile.energy() + amount));
        }
    }
}
