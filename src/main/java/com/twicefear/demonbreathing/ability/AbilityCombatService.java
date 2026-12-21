package com.twicefear.demonbreathing.ability;

import com.twicefear.demonbreathing.DemonBreathing;
import com.twicefear.demonbreathing.breathing.BreathingProfile;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Server-authoritative ability combat. All attacks deal direct physical damage;
 * this class intentionally never applies potion effects.
 */
public final class AbilityCombatService {
    private final DemonBreathing plugin;

    public AbilityCombatService(DemonBreathing plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public boolean cast(Player player, String id) {
        AbilityDefinition ability = plugin.abilityRegistry().get(id);
        if (ability == null) {
            player.sendMessage(ChatColor.RED + "Unknown ability: " + id);
            return false;
        }

        BreathingProfile profile = plugin.players().get(player);
        if (profile.style() == null || !profile.style().name().equalsIgnoreCase(ability.style())) {
            player.sendMessage(ChatColor.RED + "This ability does not match your breathing style.");
            return false;
        }

        int tierNumber = profile.abilityTier(ability.id());
        if (tierNumber > ability.maxTier()) {
            tierNumber = ability.maxTier();
        }
        AbilityDefinition.Tier tier = ability.tier(tierNumber);
        long now = System.currentTimeMillis();
        String cooldownKey = "ability:" + ability.id().toLowerCase(Locale.ROOT);
        long until = profile.cooldowns().getOrDefault(cooldownKey, 0L);
        if (until > now) {
            player.sendMessage(ChatColor.RED + "Cooldown: " + ((until - now + 999) / 1000) + "s");
            return false;
        }
        if (profile.energy() < tier.energyCost()) {
            player.sendMessage(ChatColor.RED + "Not enough breathing energy. Need " + tier.energyCost() + ".");
            return false;
        }

        // Spend resources only after every validation has passed.
        profile.energy(profile.energy() - tier.energyCost());
        profile.cooldowns().put(cooldownKey, now + tier.cooldownTicks() * 50L);
        execute(player, profile, ability, tier);
        plugin.players().save(player);
        return true;
    }

    private void execute(Player player, BreathingProfile profile,
                         AbilityDefinition ability, AbilityDefinition.Tier tier) {
        Location origin = player.getEyeLocation();
        Vector direction = origin.getDirection().normalize();
        String type = tier.attackType().toUpperCase(Locale.ROOT);
        player.playSound(player.getLocation(), tier.activationSound(), 1.0f, pitch(tier.tier(), 0.82f));
        player.swingMainHand();

        if (type.contains("DASH")) {
            Vector dash = direction.clone().setY(Math.max(-0.12, Math.min(0.18, direction.getY())))
                    .normalize().multiply(Math.min(1.45, 0.72 + tier.tier() * 0.18));
            player.setVelocity(dash);
        }

        Set<UUID> hit = new HashSet<>();
        List<Location> path = buildPath(origin, direction, tier, type);
        int maxTargets = Math.max(1, tier.hits());
        for (int index = 0; index < path.size(); index++) {
            Location point = path.get(index);
            double progress = (double) index / Math.max(1, path.size() - 1);
            double spread = tier.particleSpread() * (1.0 + progress * 0.35);
            player.spawnParticle(tier.particle(), point, Math.max(1, tier.particleCount() / 3),
                    spread, spread, spread, 0.015);
            if (index % 3 != 0) continue;

            Collection<Entity> nearby = player.getWorld().getNearbyEntities(
                    point, tier.width(), Math.max(0.8, tier.width()), tier.width());
            for (Entity entity : nearby) {
                if (!(entity instanceof LivingEntity target) || entity.equals(player)
                        || entity instanceof ArmorStand || target.isDead()
                        || hit.contains(entity.getUniqueId())) continue;
                if (target instanceof Player && !player.getWorld().getPVP()) continue;
                if (!player.hasLineOfSight(target)) continue;

                double multiplier = target instanceof Player
                        ? plugin.getConfig().getDouble("combat.pvp-damage-multiplier", 0.65)
                        : plugin.getConfig().getDouble("combat.pve-damage-multiplier", 1.0);
                double damage = Math.max(0.5, tier.damage() * multiplier
                        + Math.max(0, profile.level() - 1) * 0.35);
                target.damage(damage, player);
                hit.add(target.getUniqueId());
                target.getWorld().playSound(target.getLocation(), tier.impactSound(), 0.9f,
                        pitch(tier.tier(), 0.9f));
                target.getWorld().spawnParticle(tier.particle(),
                        target.getLocation().add(0, Math.max(0.5, target.getHeight() * 0.55), 0),
                        tier.particleCount(), 0.22, 0.28, 0.22, 0.025);
                if (type.contains("HEAVY")) {
                    Vector knockback = target.getLocation().toVector()
                            .subtract(player.getLocation().toVector()).normalize()
                            .multiply(0.28 + tier.tier() * 0.08);
                    knockback.setY(0.12);
                    target.setVelocity(target.getVelocity().add(knockback));
                }
                if (hit.size() >= maxTargets) break;
            }
            if (hit.size() >= maxTargets) break;
        }

        player.playSound(player.getLocation(), tier.attackSound(), 0.9f,
                pitch(tier.tier(), 1.0f));
        if (hit.isEmpty()) {
            player.sendActionBar(ChatColor.GRAY + ability.displayName() + " missed");
        } else {
            player.sendActionBar(ChatColor.AQUA + ability.displayName()
                    + ChatColor.GRAY + " hit " + hit.size() + " target(s)");
        }
    }

    /**
     * Creates visibly different attack paths rather than treating every form as
     * the same straight ray. The path is visual and also defines the hit area.
     */
    private List<Location> buildPath(Location origin, Vector direction,
                                     AbilityDefinition.Tier tier, String type) {
        List<Location> points = new ArrayList<>();
        Vector side = new Vector(-direction.getZ(), 0, direction.getX());
        if (side.lengthSquared() < 0.001) side = new Vector(1, 0, 0);
        side.normalize();
        int steps = Math.max(8, (int) Math.ceil(tier.range() / 0.28));
        for (int i = 1; i <= steps; i++) {
            double distance = tier.range() * i / steps;
            Location point = origin.clone().add(direction.clone().multiply(distance));
            double wave = Math.sin((double) i / steps * Math.PI * 2);
            if (type.contains("CURVE") || type.contains("WHIP")) {
                point.add(side.clone().multiply(wave * Math.min(1.15, tier.width())));
            } else if (type.contains("MULTI") || type.contains("RAPID")) {
                point.add(side.clone().multiply((i % 2 == 0 ? 1 : -1) * tier.width() * 0.38));
            } else if (type.contains("SONIC")) {
                // Expanding cone/ring, still a direct-damage hitbox.
                point.add(side.clone().multiply(wave * distance * 0.16));
            } else if (type.contains("SOLAR")) {
                point.add(side.clone().multiply(Math.sin(distance * 1.7) * tier.width() * 0.55));
                point.add(0, Math.sin(distance * 1.2) * 0.18, 0);
            } else if (type.contains("HEAVY")) {
                point.add(0, -0.08 * Math.sin(distance), 0);
            }
            points.add(point);
        }
        return points;
    }

    private float pitch(int tier, float base) {
        return Math.max(0.55f, Math.min(1.65f, base + (tier - 1) * 0.12f));
    }
}
