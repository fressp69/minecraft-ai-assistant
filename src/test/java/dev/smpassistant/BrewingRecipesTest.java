package dev.smpassistant;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.SharedConstants;
import net.minecraft.Bootstrap;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Items;
import java.util.*;

class BrewingRecipesTest {
    @BeforeAll static void bootstrap(){SharedConstants.createGameVersion();Bootstrap.initialize();}
    @Test void everyAdvertisedVariantAndBottleFormBrewsInMinecraft(){
        assertEquals(19,BrewingRecipes.ENTRIES.size());
        for(var entry:BrewingRecipes.ENTRIES)for(var variant:BrewingRecipes.Variant.values())for(var form:BrewingRecipes.Form.values()){
            if(!entry.supports(variant))continue;
            var recipe=BrewingRecipes.recipe(entry,variant,form);
            assertTrue(recipe.valid(),entry.name()+" "+variant+" "+form);
            assertTrue(recipe.result().isOf(switch(form){case DRINK->Items.POTION;case SPLASH->Items.SPLASH_POTION;case LINGERING->Items.LINGERING_POTION;}));
        }
    }
    @Test void unsupportedUpgradesAreNeverInvented(){
        for(String id:List.of("weaving","invisibility","fire_resistance")){
            var entry=BrewingRecipes.ENTRIES.stream().filter(e->e.id().equals(id)).findFirst().orElseThrow();
            assertFalse(BrewingRecipes.recipe(entry,BrewingRecipes.Variant.STRONG,BrewingRecipes.Form.DRINK).valid());
        }
        var weaving=BrewingRecipes.ENTRIES.stream().filter(e->e.id().equals("weaving")).findFirst().orElseThrow();
        assertFalse(weaving.extended());
    }
    @Test void strengthDurationAndPowerComeFromTheActualGame(){
        var entry=BrewingRecipes.ENTRIES.stream().filter(e->e.id().equals("strength")).findFirst().orElseThrow();
        var strong=BrewingRecipes.recipe(entry,BrewingRecipes.Variant.STRONG,BrewingRecipes.Form.DRINK).result().get(DataComponentTypes.POTION_CONTENTS).getEffects().iterator().next();
        var extended=BrewingRecipes.recipe(entry,BrewingRecipes.Variant.LONG,BrewingRecipes.Form.DRINK).result().get(DataComponentTypes.POTION_CONTENTS).getEffects().iterator().next();
        assertEquals(1,strong.getAmplifier());assertEquals(1800,strong.getDuration());
        assertEquals(0,extended.getAmplifier());assertEquals(9600,extended.getDuration());
        var lingering=BrewingRecipes.recipe(entry,BrewingRecipes.Variant.STRONG,BrewingRecipes.Form.LINGERING).result();
        assertEquals(450,BrewingRecipes.effects(lingering).getFirst().getDuration());
    }
    @Test void brewingPanelNeverCoversSlotsAtSupportedGuiSizes(){
        for(int width:new int[]{320,426,640,854,1280})for(int height:new int[]{240,360,480}){
            var box=BrewingLayout.fit(width,height);
            assertTrue(box.standX()>=0);assertTrue(box.x()>=box.standX()+176+8);
            assertTrue(box.x()+box.width()<=width);assertTrue(box.y()+box.height()<=height);
            assertFalse(box.contains(box.standX()+80,box.y()+40));
        }
    }
}
