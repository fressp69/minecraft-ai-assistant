package dev.smpassistant;

import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Parses scope and resolves registry types before any seed-based search. */
final class TrackingRequest {
    enum Kind { ENTITY, BLOCK, BIOME, STRUCTURE, AMBIGUOUS, UNKNOWN }
    record Target(Kind kind,String name,boolean loadedOnly){}
    private static final Pattern ACTION=Pattern.compile("^(?:highlight|track|locate|find)\\s+(?:me\\s+)?(.+)$");
    private static final String RANGE="(?:in|within|inside)\\s+(?:(?:my|the|our)\\s+)?(?:render|view)\\s+distance(?:\\s+only)?|(?:in|within)\\s+(?:(?:my|the|our)\\s+)?loaded\\s+(?:chunks|area)|near me|around me";
    static String clean(String text){
        return text.strip().replaceFirst("(?i)^(?:(?:hey\\s+)?(?:protocol|ultron))\\b[,: ]*","").replaceFirst("[.!?]+$","")
            .replaceFirst("(?i)^(?:please\\s+)?(?:(?:can|could|would) you\\s+)?(?:please\\s+)?","").toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
    }
    static String alias(String text){return IntentAliases.command(clean(text));}
    static boolean loadedOnly(String text){return clean(text).matches(".*\\b(?:render distance|view distance|loaded chunks|loaded area|loaded blocks|rendered blocks|near me|around me)\\b.*");}
    static boolean featureIntent(String text){
        String q=clean(text);
        if(casualTalk(q))return false;
        return alias(q)!=null||q.matches("^(?:highlight|track|locate|find|show|list|hide|mute|enable|disable|turn|stop|open|add|mark|confirm|hazards)\\b.*");
    }
    static boolean casualTalk(String text){return clean(text).matches(".*\\b(?:jokes?|funny|banter|story|quick drop)\\b.*");}
    static Target parse(String text,Predicate<String> entity,Predicate<String> block,Predicate<String> biome,Predicate<String> structure){
        String q=IntentAliases.withoutFillers(clean(text));var action=ACTION.matcher(q);
        if(!action.matches())return null;
        boolean loaded=loadedOnly(q)||q.startsWith("locate loaded block ");
        String name=action.group(1).replaceAll(RANGE,"").strip();
        name=name.replaceFirst("^(?:(?:the|a|an|nearest|closest|nearby|surrounding|some|any|all)\\s+)+","");
        String explicit="";
        var type=Pattern.compile("^(?:the )?(natural blocks?|loaded blocks?|blocks?|entities|entity|biomes?|structures?|vanilla biome|vanilla structure)\\s+(.+)$").matcher(name);
        if(type.matches()){explicit=type.group(1);name=type.group(2);loaded=loaded||explicit.startsWith("loaded");}
        name=name.replaceFirst("^(?:(?:the|a|an|nearest|closest|nearby|surrounding|some|any|all)\\s+)+","")
            .replaceFirst("\\s+(?:please|for me|naturally|only)$","").strip().replace(' ','_');
        if(!name.matches("[a-z0-9_:.\\-]{1,80}"))return new Target(Kind.UNKNOWN,name,loaded);
        String e=resolve(name,entity),b=resolve(name,block);
        if(e!=null&&b!=null){
            if(explicit.contains("block"))return new Target(Kind.BLOCK,b,loaded);
            if(explicit.startsWith("entit"))return new Target(Kind.ENTITY,e,true);
            return new Target(Kind.AMBIGUOUS,name,loaded);
        }
        // A wrong natural-block label must never send an entity to the seed engine.
        if(e!=null)return new Target(Kind.ENTITY,e,true);
        if(b!=null)return new Target(Kind.BLOCK,b,loaded);
        String plain=name.replaceFirst("^minecraft:","");
        if(biome.test(plain))return new Target(Kind.BIOME,plain,loaded);
        if(structure.test(plain))return new Target(Kind.STRUCTURE,plain,loaded);
        if(explicit.contains("biome"))return new Target(Kind.BIOME,plain,loaded);
        if(explicit.contains("structure"))return new Target(Kind.STRUCTURE,plain,loaded);
        return new Target(Kind.UNKNOWN,name,loaded);
    }
    private static String resolve(String value,Predicate<String> known){
        String name=value.contains(":")?value:"minecraft:"+value;
        if(known.test(name))return name;
        String alias=Map.of("wolves","wolf","people","player").get(value);
        if(alias!=null&&known.test("minecraft:"+alias))return "minecraft:"+alias;
        for(String suffix:new String[]{"s","es"})if(name.endsWith(suffix)){
            String singular=name.substring(0,name.length()-suffix.length());
            if(known.test(singular))return singular;
        }
        return null;
    }
}
