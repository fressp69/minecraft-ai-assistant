package dev.smpassistant;

import java.util.*;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.*;
import net.minecraft.potion.Potions;
import net.minecraft.recipe.BrewingRecipeRegistry;
import net.minecraft.registry.Registries;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.util.Identifier;
import net.minecraft.entity.effect.StatusEffectInstance;

/** Vanilla routes; every step is checked against the game's brewing registry. */
final class BrewingRecipes {
    enum Variant { BASE, STRONG, LONG }
    enum Form { DRINK, SPLASH, LINGERING }
    record Entry(String name,String id,boolean strong,boolean extended,List<String> ingredients){
        String potionId(Variant variant){return (variant==Variant.STRONG?"strong_":variant==Variant.LONG?"long_":"")+id;}
        boolean supports(Variant variant){return variant==Variant.BASE||(variant==Variant.STRONG?strong:extended);}
    }
    record Step(ItemStack ingredient,ItemStack result){}
    record Recipe(List<Step> steps,ItemStack result,boolean valid){}
    private static Entry entry(String name,String id,boolean strong,boolean extended,String... ingredients){return new Entry(name,id,strong,extended,List.of(ingredients));}
    static final List<Entry> ENTRIES=List.of(
        entry("Invisibility","invisibility",false,true,"nether_wart","golden_carrot","fermented_spider_eye"),
        entry("Turtle Master","turtle_master",true,true,"nether_wart","turtle_helmet"),
        entry("Strength","strength",true,true,"nether_wart","blaze_powder"),
        entry("Speed / Swiftness","swiftness",true,true,"nether_wart","sugar"),
        entry("Fire Resistance","fire_resistance",false,true,"nether_wart","magma_cream"),
        entry("Weaving","weaving",false,false,"nether_wart","cobweb"),
        entry("Instant Health","healing",true,false,"nether_wart","glistering_melon_slice"),
        entry("Regeneration","regeneration",true,true,"nether_wart","ghast_tear"),
        entry("Slow Falling","slow_falling",false,true,"nether_wart","phantom_membrane"),
        entry("Weakness","weakness",false,true,"fermented_spider_eye"),
        entry("Instant Damage","harming",true,false,"nether_wart","glistering_melon_slice","fermented_spider_eye"),
        entry("Slowness","slowness",true,true,"nether_wart","sugar","fermented_spider_eye"),
        entry("Poison","poison",true,true,"nether_wart","spider_eye"),
        entry("Leaping","leaping",true,true,"nether_wart","rabbit_foot"),
        entry("Water Breathing","water_breathing",false,true,"nether_wart","pufferfish"),
        entry("Night Vision","night_vision",false,true,"nether_wart","golden_carrot"),
        entry("Oozing","oozing",false,false,"nether_wart","slime_block"),
        entry("Infestation","infested",false,false,"nether_wart","stone"),
        entry("Wind Charging","wind_charged",false,false,"nether_wart","breeze_rod")
    );
    private static BrewingRecipeRegistry registry;
    static List<StatusEffectInstance> effects(ItemStack stack){
        var effects=new ArrayList<StatusEffectInstance>();
        var contents=stack.get(DataComponentTypes.POTION_CONTENTS);
        if(contents!=null)contents.forEachEffect(effects::add,stack.getOrDefault(DataComponentTypes.POTION_DURATION_SCALE,1.0f));
        return List.copyOf(effects);
    }
    static Recipe recipe(Entry entry,Variant variant,Form form){
        if(!entry.supports(variant))return new Recipe(List.of(),ItemStack.EMPTY,false);
        if(registry==null)registry=BrewingRecipeRegistry.create(FeatureFlags.VANILLA_FEATURES);
        var input=PotionContentsComponent.createStack(Items.POTION,Potions.WATER);
        var steps=new ArrayList<Step>();
        var ingredients=new ArrayList<>(entry.ingredients());
        if(variant==Variant.STRONG)ingredients.add("glowstone_dust");
        if(variant==Variant.LONG)ingredients.add("redstone");
        if(form!=Form.DRINK)ingredients.add("gunpowder");
        if(form==Form.LINGERING)ingredients.add("dragon_breath");
        for(String name:ingredients){
            var id=Identifier.ofVanilla(name);
            if(!Registries.ITEM.containsId(id))return new Recipe(List.of(),ItemStack.EMPTY,false);
            var ingredient=new ItemStack(Registries.ITEM.get(id));
            if(!registry.hasRecipe(input,ingredient))return new Recipe(List.of(),ItemStack.EMPTY,false);
            input=registry.craft(ingredient,input);
            steps.add(new Step(ingredient,input.copy()));
        }
        var potion=Registries.POTION.getEntry(Identifier.ofVanilla(entry.potionId(variant)));
        var contents=input.get(DataComponentTypes.POTION_CONTENTS);
        boolean valid=potion.isPresent()&&contents!=null&&contents.matches(potion.get());
        return new Recipe(List.copyOf(steps),input,valid);
    }
}
