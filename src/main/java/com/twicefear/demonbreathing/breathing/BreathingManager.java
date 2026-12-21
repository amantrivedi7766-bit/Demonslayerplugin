package com.twicefear.demonbreathing.breathing;
import com.twicefear.demonbreathing.DemonBreathing;import org.bukkit.entity.Player;
public final class BreathingManager {private final DemonBreathing plugin;public BreathingManager(DemonBreathing p){plugin=p;}public void select(Player p,BreathingStyle s){plugin.players().get(p).style(s);plugin.players().save(p);}}