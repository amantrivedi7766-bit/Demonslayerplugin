package com.twicefear.demonbreathing.ability;
import org.bukkit.Particle;import org.bukkit.Sound;import java.util.List;
public record AbilityDefinition(String id,String style,String displayName,int maxTier,List<Tier> tiers){
 public record Tier(int tier,double damage,double range,double width,int hits,int cooldownTicks,int energyCost,Particle particle,Sound activationSound,Sound attackSound,Sound impactSound,int particleCount,double particleSpread,String attackType){}
 public Tier tier(int level){return tiers.stream().filter(t->t.tier()==level).findFirst().orElseThrow(()->new IllegalArgumentException("Missing tier "+level+" for "+id));}
}