package dev.smpassistant;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.world.chunk.ChunkStatus;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.*;

public final class AssistantClient implements ClientModInitializer {
    static final MinecraftClient MC = MinecraftClient.getInstance();
    static final Settings CFG = Settings.load();
    static final ScanEngine SCAN = new ScanEngine();
    static final VoiceBridge VOICE = new VoiceBridge();
    static boolean players, hostile, hazards, allEntities;
    static String entityFilter="", blockFilter="";
    static String previousSearch="";
    static String locatorResult="No search yet.";
    static void locatorReply(String result){locatorResult=result;say(result);}
    static String message="Ready";
    static String hazardMessage="";
    static long messageUntil;
    static String scope="";
    static Object world;
    static List<Entity> entityTargets=List.of();
    static List<UUID> choices=List.of();
    static List<String> choiceNames=List.of();
    static boolean choiceAlly;
    static long choiceExpiry;
    static int ticks;
    static long lastAlert;
    static String lastAlertKey="";
    static final Map<String,Long> announced=new HashMap<>();
    static KeyBinding open, stop;
    @Override public void onInitializeClient(){
        BrewingGuide.register();
        var category=KeyBinding.Category.create(Identifier.of("smpassistant","controls"));
        open=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.smpassistant.open",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_J,category));
        stop=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.smpassistant.stop",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_O,category));
        ClientTickEvents.END_CLIENT_TICK.register(AssistantClient::tick);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((w,c)->{if(w==MC.world)SCAN.chunkChanged(c.getPos());});
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD.register((w,c)->{if(w==MC.world)SCAN.chunkChanged(c.getPos());});
        HudElementRegistry.addLast(Identifier.of("smpassistant","hud"),(context,counter)->render(context));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->{
            dispatcher.register(literal("track").then(argument("username",StringArgumentType.word())
                .then(literal("ally").executes(c->{relationship(StringArgumentType.getString(c,"username"),true);return 1;}))
                .then(literal("unknown").executes(c->{relationship(StringArgumentType.getString(c,"username"),false);return 1;}))));
            dispatcher.register(literal("assistant").executes(c->{MC.setScreen(new AssistantScreen());return 1;})
                .then(argument("request",StringArgumentType.greedyString()).executes(c->{Conversation.submit(StringArgumentType.getString(c,"request"),true);return 1;})));
            dispatcher.register(literal("ultron").executes(c->{say("Ultron mode: "+(CFG.casual()?"casual":"aware")+". Use /ultron casual or /ultron aware.");return 1;})
                .then(literal("casual").executes(c->{setInteractionMode("casual");return 1;}))
                .then(literal("aware").executes(c->{setInteractionMode("aware");return 1;})));
        });
    }
    static boolean connected(){return MC.world!=null&&MC.player!=null;}
    static boolean allowed(){return connected()&&!scope.isBlank()&&(MC.isInSingleplayer()||CFG.allowedServers.contains(scope));}
    static String serverScope(){
        if(MC.getCurrentServerEntry()!=null)return "server:"+MC.getCurrentServerEntry().address.toLowerCase(Locale.ROOT);
        if(MC.getServer()!=null)return "local:"+MC.getServer().getSavePath(net.minecraft.util.WorldSavePath.ROOT).toAbsolutePath().normalize();
        return "";
    }
    public static void blockChanged(net.minecraft.world.chunk.WorldChunk chunk,BlockPos pos){
        if(MC.isOnThread()&&connected()&&chunk.getWorld()==MC.world&&allowed())SCAN.changed(pos);
    }
    static void tick(MinecraftClient client){
        while(open.wasPressed())if(connected())MC.setScreen(new AssistantScreen());
        while(stop.wasPressed()){clear();hazards=false;}
        if(world!=MC.world){
            PlayerNotifier.reset();
            ActionBar.clear();Conversation.reset();
            world=MC.world;scope=serverScope();clear();choices=List.of();choiceNames=List.of();hazards=false;
            lastAlertKey="";lastAlert=0;announced.clear();previousSearch="";locatorResult="No search yet.";VOICE.reset();
        }
        if(!connected())return;
        ActionBar.tick();
        if(!choices.isEmpty()&&System.currentTimeMillis()>choiceExpiry){choices=List.of();choiceNames=List.of();}
        String actualScope=serverScope();if(!actualScope.equals(scope)){scope=actualScope;Conversation.reset();clear();hazards=false;choices=List.of();previousSearch="";locatorResult="No search yet.";VOICE.reset();}
        VOICE.tick();
        if(ticks%10==0)PlayerNotifier.tick();
        if(!allowed()){PlayerNotifier.reset();entityTargets=List.of();SCAN.clear();return;}
        ticks++;
        if(ticks%5==0){if(players||hostile||allEntities||!entityFilter.isEmpty())refreshEntities();else entityTargets=List.of();}
        SCAN.tick(MC,blockFilter,hazards);
        if(hazards&&ticks%10==0)checkHazards();
    }
    static void clear(){previousSearch="";players=false;hostile=false;allEntities=false;entityFilter="";blockFilter="";entityTargets=List.of();SCAN.clear();hazardMessage="";}
    static void say(String text){message=text;Conversation.confirmation(text);ActionBar.show(text);VOICE.reply(text);}
    static boolean requireAllowed(){if(allowed())return true;say("Enable assistance for this permitted SMP in settings first.");return false;}
    static void refreshEntities(){
        ArrayList<Entity> found=new ArrayList<>();
        for(Entity e:MC.world.getEntities()){
            if(e==MC.player||!e.isAlive()||!EntityVisibility.allows(EntityVisibility.Use.HIGHLIGHT,e instanceof PlayerEntity,e.isInvisible(),e.isInvisibleTo(MC.player))||!inRange(e.getBlockPos()))continue;
            String type=Registries.ENTITY_TYPE.getId(e.getType()).toString();
            if((allEntities&&!(e instanceof PlayerEntity))||(players&&e instanceof PlayerEntity)||(hostile&&e instanceof HostileEntity)||(!entityFilter.isEmpty()&&(type.equals(entityFilter)||e.getName().getString().equalsIgnoreCase(entityFilter.replaceFirst("^minecraft:","")))))found.add(e);
        }
        found.sort(Comparator.comparingDouble(e->e.squaredDistanceTo(MC.player)));
        entityTargets=List.copyOf(found.subList(0,Math.min(256,found.size())));
    }
    static boolean inRange(BlockPos p){
        if(!connected())return false;
        int r=MC.options.getClampedViewDistance();
        var a=MC.player.getChunkPos();var b=new ChunkPos(p);
        return Math.abs(a.x-b.x)<=r&&Math.abs(a.z-b.z)<=r&&MC.world.getChunkManager().getChunk(b.x,b.z,ChunkStatus.FULL,false)!=null;
    }
    static Map<String,UUID> names(){
        Map<String,UUID> m=new LinkedHashMap<>();
        if(MC.getNetworkHandler()!=null)for(var p:MC.getNetworkHandler().getListedPlayerListEntries())m.put(p.getProfile().name(),p.getProfile().id());
        return m;
    }
    static void relationship(String name,boolean ally){
        choices=List.of();choiceNames=List.of();
        if(!connected()){say("Join a world first.");return;}
        var roster=names();var options=Logic.candidates(name,roster.keySet());
        if(options.isEmpty()){say("No matching online player.");return;}
        if(options.size()==1&&options.getFirst().equalsIgnoreCase(name)){setAlly(roster.get(options.getFirst()),options.getFirst(),ally);return;}
        choiceNames=options;choices=options.stream().map(roster::get).toList();choiceAlly=ally;choiceExpiry=System.currentTimeMillis()+60000;
        say("Which player? "+String.join(", ",options)+". Say the number or exact name.");
    }
    static void confirm(String answer){
        if(choices.isEmpty()||System.currentTimeMillis()>choiceExpiry){choices=List.of();say("No pending confirmation.");return;}
        if(answer.equalsIgnoreCase("cancel")||answer.equalsIgnoreCase("neither")){choices=List.of();say("Cancelled.");return;}
        int i=-1;try{i=Integer.parseInt(answer)-1;}catch(NumberFormatException ignored){}
        if(i<0)for(int k=0;k<choiceNames.size();k++)if(choiceNames.get(k).equalsIgnoreCase(answer))i=k;
        if(i<0||i>=choices.size()){say("Choose a listed player or cancel.");return;}
        UUID uuid=choices.get(i);String name=choiceNames.get(i);choices=List.of();
        if(!uuid.equals(names().get(name))){say("Player list changed. Please try again.");return;}
        setAlly(uuid,name,choiceAlly);
    }
    static void setAlly(UUID id,String name,boolean ally){
        if(scope.isBlank()){say("World identity not available.");return;}
        var list=CFG.allies.computeIfAbsent(scope,k->new HashSet<>());
        if(ally)list.add(id.toString());else list.remove(id.toString());
        CFG.save();say(name+" is now "+(ally?"an ally.":"unknown."));
    }
    static boolean ally(Entity e){return CFG.allies.getOrDefault(scope,Set.of()).contains(e.getUuidAsString());}
    static void setInteractionMode(String mode){
        if(!Set.of("casual","aware").contains(mode))return;
        CFG.interactionMode=mode;CFG.save();
        VOICE.reset();VOICE.stopSpeech();Conversation.cancelOffer();choices=List.of();choiceNames=List.of();previousSearch="";
        say(mode.equals("casual")?"Casual mode. Conversation only; assistant requests cannot change features.":"Aware mode. Feature commands only; casual talk is ignored.");
    }
    static void submitInput(String raw,boolean speak){
        var mode=java.util.regex.Pattern.compile("(?i)^/?ultron (casual|aware)$").matcher(raw.strip());
        if(mode.matches()){setInteractionMode(mode.group(1).toLowerCase(Locale.ROOT));return;}
        if(CFG.casual()){
            if(!VOICE.converse(raw,speak))Conversation.confirmation("Connect the companion and a conversation model for casual mode.");
            return;
        }
        String q=TrackingRequest.clean(raw);
        boolean followup=!previousSearch.isEmpty()&&(q.startsWith("what about ")||q.startsWith("same for "));
        if(TrackingRequest.casualTalk(raw)||(!TrackingRequest.featureIntent(raw)&&!followup&&choices.isEmpty()&&!Conversation.hasOffer())){VOICE.acknowledge();return;}
        request(raw,true,speak);
    }
    static void request(String raw){request(raw,true,true);}
    static void request(String raw,boolean allowInterpret){request(raw,allowInterpret,true);}
    static void request(String raw,boolean allowInterpret,boolean speak){
        String source=raw.trim().replaceFirst("(?i)^(?:(?:hey\\s+)?(?:protocol|ultron))\\b[,: ]*","").replaceFirst("[.!?]+$","");String alias=TrackingRequest.alias(source);String s=alias==null?source:alias;String q=s.toLowerCase(Locale.ROOT);
        if(q.startsWith("what about ")&&!previousSearch.isEmpty()&&s.substring(11).matches("[a-zA-Z0-9_ -]{1,45}")&&!s.substring(11).matches("(?i).*(?:how|why|what|would|could|should|think|work|craft|recipe|farm).*")){request((previousSearch.startsWith("locate ")&&BiomeLocator.recognizes(s.substring(11).replaceFirst("(?i)^a ",""))?"locate biome ":previousSearch)+s.substring(11).replaceFirst("(?i)^a ",""),false);return;}
        if(q.startsWith("same for ")&&!previousSearch.isEmpty()){request(previousSearch+s.substring(9),false);return;}
        if(q.equals("stop speaking")||q.equals("mute response")){VOICE.stopSpeech();return;}
        if(q.equals("open settings")||q.equals("open assistant")||q.equals("show my allies")){MC.setScreen(new AssistantScreen(q.equals("show my allies")?"PLAYERS":"OVERVIEW"));say("Assistant opened.");return;}
        if(q.equals("open prompt")||q.equals("open chat")){MC.setScreen(new AssistantScreen("PROMPT"));return;}
        if(choices.isEmpty()&&Conversation.accept(s))return;
        if(q.startsWith("confirm ")){confirm(s.substring(8).trim());return;}
        if(!choices.isEmpty()&&System.currentTimeMillis()<=choiceExpiry){
            String normalized=s.replaceFirst("(?i)^the ","").replaceFirst("(?i) one$","");
            if(normalized.equalsIgnoreCase("first"))normalized="1";if(normalized.equalsIgnoreCase("second"))normalized="2";if(normalized.equalsIgnoreCase("third"))normalized="3";
            if(normalized.matches("[0-9]+")||normalized.equalsIgnoreCase("cancel")||normalized.equalsIgnoreCase("neither")||choiceNames.stream().anyMatch(n->n.equalsIgnoreCase(s))){confirm(normalized);return;}
        }
        var matcher=java.util.regex.Pattern.compile("(?i)^(?:add|mark|track)\\s+(\\S+)\\s+(?:to (?:our|my|the) allies(?: list)?|as (?:an )?ally|ally|unknown|as unknown)$").matcher(s);
        if(matcher.matches()){relationship(matcher.group(1),!q.endsWith("unknown"));return;}
        if(q.equals("stop tracking")||q.equals("disable highlighting")){clear();hazards=false;say("Tracking stopped.");return;}
        if(q.equals("hazards off")){hazards=false;hazardMessage="";SCAN.clear();say("Hazards disabled.");return;}
        boolean gameAction=q.equals("hazards on")||q.startsWith("highlight ")||q.startsWith("locate ")||q.startsWith("hide ");
        if(gameAction&&!requireAllowed())return;
        if(q.equals("hazards on")){hazards=true;say("Hazard detection enabled.");return;}
        if(q.equals("highlight all entities")){allEntities=true;players=true;refreshEntities();say("Tracking loaded entities and players within render distance. No seed required.");return;}
        if(q.equals("highlight players")){players=true;say("Tracking players.");return;}
        if(q.equals("highlight hostile mobs")){hostile=true;say("Tracking hostile mobs.");return;}
        if(trackRequest(s))return;
        if(q.startsWith("highlight entity ")){previousSearch="highlight entity ";entityFilter=normalize(q.substring(17));refreshEntities();say("Tracking "+entityFilter);return;}
        if(q.startsWith("highlight block ")){previousSearch="highlight block ";var id=Identifier.tryParse(normalize(q.substring(16)));if(id==null||!Registries.BLOCK.containsId(id)){say("Unknown block.");return;}blockFilter=id.toString();SCAN.clear();say("Tracking "+blockFilter);return;}
        if(q.startsWith("locate structure ")){previousSearch="locate structure ";SeedLocator.search(q.substring(17),MC);return;}
        if(q.startsWith("locate biome ")){previousSearch="locate biome ";BiomeLocator.search(q.substring(13),MC);return;}
        if(q.startsWith("locate natural block ")){previousSearch="locate natural block ";VanillaLocator.search("block",q.substring(21));return;}
        if(q.startsWith("locate vanilla structure ")){previousSearch="locate vanilla structure ";VanillaLocator.search("structure",q.substring(25));return;}
        if(q.startsWith("locate vanilla biome ")){previousSearch="locate vanilla biome ";VanillaLocator.search("biome",q.substring(21));return;}
        if(q.equals("show players")){say("Online players: "+String.join(", ",names().keySet()));return;}
        if(q.equals("list allies")){say("Online allies: "+names().entrySet().stream().filter(e->CFG.allies.getOrDefault(scope,Set.of()).contains(e.getValue().toString())).map(Map.Entry::getKey).sorted().reduce((x,y)->x+", "+y).orElse("None"));return;}
        if(q.equals("hide players")){players=false;refreshEntities();say("Player tracking off.");return;}
        if(q.equals("hide hostile mobs")){hostile=false;refreshEntities();say("Hostile tracking off.");return;}
        if(q.equals("stop block tracking")){blockFilter="";SCAN.clear();say("Block tracking stopped.");return;}
        if(q.equals("stop entity tracking")){players=false;hostile=false;allEntities=false;entityFilter="";entityTargets=List.of();say("Entity tracking stopped.");return;}
        if(!TrackingRequest.featureIntent(s)){VOICE.acknowledge();return;}
        if(allowInterpret&&VOICE.interpret(s,speak))return;
        Conversation.confirmation("Unrecognized feature command. Use /ultron casual for conversation.");
    }
    private static boolean knownEntity(String name){
        var id=Identifier.tryParse(name);
        if(id!=null&&Registries.ENTITY_TYPE.containsId(id))return true;
        if(MC.world!=null)for(var e:MC.world.getEntities())if(e.getName().getString().equalsIgnoreCase(name.replaceFirst("^minecraft:","")))return true;
        return false;
    }
    private static boolean trackRequest(String input){
        var target=TrackingRequest.parse(input,AssistantClient::knownEntity,
            name->{var id=Identifier.tryParse(name);return id!=null&&Registries.BLOCK.containsId(id);},
            name->BiomeLocator.recognizes(name.replace('_',' ')),SeedLocator::recognizes);
        if(target==null)return false;
        if(target.kind()==TrackingRequest.Kind.UNKNOWN){say("Unknown tracking target. Use an exact entity, block, biome or structure name.");return true;}
        if(target.kind()==TrackingRequest.Kind.AMBIGUOUS){say("That name is both an entity and a block. Specify 'track entity' or 'track block'.");return true;}
        if(!requireAllowed())return true;
        String name=target.name();
        switch(target.kind()){
            case ENTITY -> {previousSearch="highlight entity ";entityFilter=name;refreshEntities();say("Tracking loaded "+name.replaceFirst("^minecraft:","").replace('_',' ')+" entities. No seed required.");}
            case BLOCK -> {
                previousSearch=target.loadedOnly()?"locate loaded block ":"locate block ";blockFilter=name;SCAN.clear();
                if(target.loadedOnly())say("Tracking "+name+" in loaded chunks only.");
                else if(CFG.seeds.getOrDefault(scope,"").isBlank())say("Tracking "+name+" in loaded chunks. Natural generation search additionally needs a world seed.");
                else {say("Tracking "+name+" in loaded chunks and attempting natural generation search.");VanillaLocator.search("block",name);}
            }
            case BIOME -> {if(target.loadedOnly())say("Render-distance-only locating supports entities and blocks. No seed search was started.");else{previousSearch="locate biome ";BiomeLocator.search(name.replace('_',' '),MC);}}
            case STRUCTURE -> {if(target.loadedOnly())say("Render-distance-only locating supports entities and blocks. No seed search was started.");else{previousSearch="locate structure ";SeedLocator.search(name.replace('_',' '),MC);}}
            default -> {}
        }
        return true;
    }
    static String normalize(String s){String a=s.trim().replace(' ','_');return a.contains(":")?a:"minecraft:"+a;}
    static void checkHazards(){
        var detections=SCAN.hazards(MC);if(detections.isEmpty()){hazardMessage="";return;}
        var h=detections.getFirst();hazardMessage=h.label()+", "+Math.round(Math.sqrt(h.pos().getSquaredDistance(MC.player.getBlockPos())))+" blocks "+Logic.direction(h.pos().getX()-MC.player.getX(),h.pos().getZ()-MC.player.getZ(),MC.player.getYaw());
        long now=System.currentTimeMillis();String key=h.label()+":"+new ChunkPos(h.pos());
        announced.entrySet().removeIf(e->now-e.getValue()>120000);
        if(now-lastAlert>5000&&now-announced.getOrDefault(key,0L)>30000){
            lastAlert=now;announced.put(key,now);
            message=hazardMessage;ActionBar.show(hazardMessage);
            if(CFG.hazardSpeech)VOICE.reply(hazardMessage);
        }
    }
    static void render(DrawContext c){
        if(!connected())return;
        if(allowed()){
            for(Entity e:entityTargets)if(e.isAlive()&&EntityVisibility.allows(EntityVisibility.Use.HIGHLIGHT,e instanceof PlayerEntity,e.isInvisible(),e.isInvisibleTo(MC.player))&&inRange(e.getBlockPos())){
                int col=e instanceof PlayerEntity?(ally(e)?CFG.allyColor:CFG.unknownColor):e instanceof HostileEntity?CFG.hostileColor:CFG.entityColor;
                MarkerRenderer.box(c,e.getBoundingBox(),col);
            }
            for(BlockPos p:SCAN.matches())if(inRange(p)&&Registries.BLOCK.getId(MC.world.getBlockState(p).getBlock()).toString().equals(blockFilter))MarkerRenderer.box(c,new Box(p),CFG.blockColor);
            if(hazards){int count=0;for(var h:SCAN.lastHazards())for(var p:h.evidence())if(count++<128&&inRange(p))MarkerRenderer.box(c,new Box(p),CFG.hazardColor);}
        }
        int w=c.getScaledWindowWidth(),h=c.getScaledWindowHeight();
        PlayerNotifier.render(c,w,h);
        if(CFG.hudVisible)HudLayout.status(c,w,h,false);
        if(!hazardMessage.isEmpty()&&hazards&&allowed()){
            int hx=HudLayout.hazardX(w,h),hy=HudLayout.hazardY(w,h);
            c.drawTextWithShadow(MC.textRenderer,MC.textRenderer.trimToWidth(hazardMessage,w-hx-4),hx,hy,0xffffaa33);
        }
    }
}
