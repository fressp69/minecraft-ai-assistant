package dev.smpassistant;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

/** Shared with the companion, so text and voice use the same bounded phrases. */
final class IntentAliases {
    private record Alias(String pattern,String command){}
    private record Rule(Pattern pattern,String command){}
    private static final List<Rule> RULES=load();
    private static List<Rule> load(){
        try(var stream=IntentAliases.class.getResourceAsStream("/smpassistant/companion/intent-aliases.json")){
            if(stream==null)throw new IllegalStateException("Missing intent-aliases.json");
            var aliases=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Alias[].class);
            return java.util.Arrays.stream(aliases).map(a->new Rule(Pattern.compile(a.pattern()),a.command())).toList();
        }catch(Exception ex){
            System.err.println("Ultron intent aliases unavailable: "+ex.getMessage());
            return List.of();
        }
    }
    static String command(String cleanText){
        for(var rule:RULES)if(rule.pattern().matcher(cleanText).matches())return rule.command();
        return null;
    }
}
