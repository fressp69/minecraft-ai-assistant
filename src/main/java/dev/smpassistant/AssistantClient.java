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
    static boolean players, hostile, hazards;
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
                .then(argument("request",StringArgumentType.greedyString()).executes(c->{request(StringArgumentType.getString(c,"request"));return 1;})));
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
            world=MC.world;scope=serverScope();clear();choices=List.of();choiceNames=List.of();hazards=false;
            lastAlertKey="";lastAlert=0;announced.clear();previousSearch="";locatorResult="No search yet.";VOICE.reset();
        }
        if(!connected())return;
        if(!choices.isEmpty()&&System.currentTimeMillis()>choiceExpiry){choices=List.of();choiceNames=List.of();}
        String actualScope=serverScope();if(!actualScope.equals(scope)){scope=actualScope;clear();hazards=false;choices=List.of();previousSearch="";locatorResult="No search yet.";VOICE.reset();}
        VOICE.tick();
        if(!allowed()){entityTargets=List.of();SCAN.clear();return;}
        ticks++;
        if(ticks%5==0){if(players||hostile||!entityFilter.isEmpty())refreshEntities();else entityTargets=List.of();}
        SCAN.tick(MC,blockFilter,hazards);
        if(hazards&&ticks%10==0)checkHazards();
    }
    static void clear(){previousSearch="";players=false;hostile=false;entityFilter="";blockFilter="";entityTargets=List.of();SCAN.clear();hazardMessage="";}
    static void say(String text){message=text;messageUntil=System.currentTimeMillis()+12000;VOICE.reply(text);}
    static boolean requireAllowed(){if(allowed())return true;say("Enable assistance for this permitted SMP in settings first.");return false;}
    static void refreshEntities(){
        ArrayList<Entity> found=new ArrayList<>();
        for(Entity e:MC.world.getEntities()){
            if(e==MC.player||!e.isAlive()||e.isInvisibleTo(MC.player)||!inRange(e.getBlockPos()))continue;
            String type=Registries.ENTITY_TYPE.getId(e.getType()).toString();
            if((players&&e instanceof PlayerEntity)||(hostile&&e instanceof HostileEntity)||(!entityFilter.isEmpty()&&(type.equals(entityFilter)||e.getName().getString().equalsIgnoreCase(entityFilter.replaceFirst("^minecraft:","")))))found.add(e);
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
    static void request(String raw){request(raw,true);}
    static void request(String raw,boolean allowInterpret){
        String s=raw.trim().replaceFirst("[.!?]+$","");String q=s.toLowerCase(Locale.ROOT);
        if(q.startsWith("what about ")&&!previousSearch.isEmpty()){request(previousSearch+s.substring(11),false);return;}
        if(q.startsWith("same for ")&&!previousSearch.isEmpty()){request(previousSearch+s.substring(9),false);return;}
        if(q.equals("stop speaking")||q.equals("mute response")){VOICE.stopSpeech();return;}
        if(q.equals("open settings")||q.equals("open assistant")||q.equals("show my allies")){MC.setScreen(new AssistantScreen(q.equals("show my allies")?"PLAYERS":"OVERVIEW"));say("Assistant opened.");return;}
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
        if(!requireAllowed())return;
        if(q.equals("hazards on")){hazards=true;say("Hazard detection enabled.");return;}
        if(q.equals("highlight players")){players=true;say("Tracking players.");return;}
        if(q.equals("highlight hostile mobs")){hostile=true;say("Tracking hostile mobs.");return;}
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
        if(q.equals("stop entity tracking")){players=false;hostile=false;entityFilter="";entityTargets=List.of();say("Entity tracking stopped.");return;}
        if(allowInterpret&&VOICE.interpret(raw))return;
        say("Try highlight entity, highlight block, locate structure, locate biome, hazards on, or add a player to our allies.");
    }
    static String normalize(String s){String a=s.trim().replace(' ','_');return a.contains(":")?a:"minecraft:"+a;}
    static void checkHazards(){
        var detections=SCAN.hazards(MC);if(detections.isEmpty()){hazardMessage="";return;}
        var h=detections.getFirst();hazardMessage=h.label()+", "+Math.round(Math.sqrt(h.pos().getSquaredDistance(MC.player.getBlockPos())))+" blocks "+Logic.direction(h.pos().getX()-MC.player.getX(),h.pos().getZ()-MC.player.getZ(),MC.player.getYaw());
        long now=System.currentTimeMillis();String key=h.label()+":"+new ChunkPos(h.pos());
        announced.entrySet().removeIf(e->now-e.getValue()>120000);
        if(now-lastAlert>5000&&now-announced.getOrDefault(key,0L)>30000){
            lastAlert=now;announced.put(key,now);
            message=hazardMessage;messageUntil=now+8000;
            if(CFG.hazardSpeech)VOICE.reply(hazardMessage);
        }
    }
    static void render(DrawContext c){
        if(!connected())return;
        if(allowed()){
            for(Entity e:entityTargets)if(e.isAlive()&&!e.isInvisibleTo(MC.player)&&inRange(e.getBlockPos())){
                int col=e instanceof PlayerEntity?(ally(e)?CFG.allyColor:CFG.unknownColor):e instanceof HostileEntity?CFG.hostileColor:CFG.entityColor;
                MarkerRenderer.box(c,e.getBoundingBox(),col);
            }
            for(BlockPos p:SCAN.matches())if(inRange(p)&&Registries.BLOCK.getId(MC.world.getBlockState(p).getBlock()).toString().equals(blockFilter))MarkerRenderer.box(c,new Box(p),CFG.blockColor);
            if(hazards){int count=0;for(var h:SCAN.lastHazards())for(var p:h.evidence())if(count++<128&&inRange(p))MarkerRenderer.box(c,new Box(p),CFG.hazardColor);}
        }
        int x=Math.max(4,Math.min(c.getScaledWindowWidth()-120,(int)(CFG.hudX*c.getScaledWindowWidth())));
        int y=Math.max(4,Math.min(c.getScaledWindowHeight()-30,(int)(CFG.hudY*c.getScaledWindowHeight())));
        if(CFG.hudVisible){
            c.fill(x-3,y-3,x+116,y+25,0xc0182028);
            String state=VOICE.status();Orb.draw(c,x+5,y+4,state);
            c.drawTextWithShadow(MC.textRenderer,"SMP ASSISTANT",x+13,y,0xff75dfff);
            c.drawTextWithShadow(MC.textRenderer,"Entities "+entityTargets.size()+" | Blocks "+SCAN.matches().size(),x,y+11,0xffdddddd);
        }
        if(System.currentTimeMillis()<messageUntil){int sx=HudEditor.x(CFG.subtitleX,c.getScaledWindowWidth(),160),sy=HudEditor.y(CFG.subtitleY,c.getScaledWindowHeight(),12);c.drawTextWithShadow(MC.textRenderer,MC.textRenderer.trimToWidth(message,c.getScaledWindowWidth()-sx-4),sx,sy,0xffeeeeee);}
        if(!hazardMessage.isEmpty()&&hazards&&allowed()){int hx=HudEditor.x(CFG.hazardX,c.getScaledWindowWidth(),160),hy=HudEditor.y(CFG.hazardY,c.getScaledWindowHeight(),12);c.drawTextWithShadow(MC.textRenderer,MC.textRenderer.trimToWidth(hazardMessage,c.getScaledWindowWidth()-hx-4),hx,hy,0xffffaa33);}
    }
}
