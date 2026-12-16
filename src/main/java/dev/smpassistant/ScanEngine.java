package dev.smpassistant;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.world.chunk.*;
import net.minecraft.block.*;
import java.util.*;
final class ScanEngine {
    record Hazard(String label,BlockPos pos){}
    record Job(int x,int z,int section){}
    private final ArrayDeque<Job> queue=new ArrayDeque<>();
    private final Map<Job,List<BlockPos>> hits=new HashMap<>();
    private final Map<Job,List<BlockPos>> banners=new HashMap<>();
    private List<BlockPos> nearest=List.of();
    private List<Hazard> last=List.of();
    private int cx=Integer.MIN_VALUE,cz,radius,tick;
    private String filter="";
    private boolean hazardMode;
    void clear(){queue.clear();hits.clear();banners.clear();nearest=List.of();last=List.of();cx=Integer.MIN_VALUE;}
    List<BlockPos> matches(){return nearest;}
    List<Hazard> lastHazards(){return last;}
    void tick(MinecraftClient mc,String block,boolean hazards){
        if(block.isEmpty()&&!hazards){clear();return;}
        var center=mc.player.getChunkPos();int r=mc.options.getClampedViewDistance();
        if(cx!=center.x||cz!=center.z||radius!=r||!filter.equals(block)||hazardMode!=hazards){
            clear();cx=center.x;cz=center.z;radius=r;filter=block;hazardMode=hazards;
        }
        if(queue.isEmpty()){
            for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
                var chunk=mc.world.getChunkManager().getChunk(cx+dx,cz+dz,ChunkStatus.FULL,false);
                if(chunk!=null)for(int i=0;i<chunk.getSectionArray().length;i++)queue.add(new Job(cx+dx,cz+dz,i));
            }
        }
        var id=Identifier.tryParse(block);
        Block target=id==null?null:Registries.BLOCK.get(id);
        long deadline=System.nanoTime()+1_500_000L;
        int processed=0;
        while(!queue.isEmpty()&&processed++<24&&System.nanoTime()<deadline){
            Job j=queue.removeFirst();var chunk=mc.world.getChunkManager().getChunk(j.x,j.z,ChunkStatus.FULL,false);
            if(chunk==null){hits.remove(j);banners.remove(j);continue;}
            var section=chunk.getSection(j.section);
            boolean hasBlock=target!=null&&!block.isEmpty()&&section.hasAny(s->s.isOf(target));
            boolean hasBanner=hazards&&section.hasAny(s->s.getBlock() instanceof AbstractBannerBlock);
            var found=new ArrayList<BlockPos>();var exposed=new ArrayList<BlockPos>();
            if(hasBlock||hasBanner){
                int y0=mc.world.sectionIndexToCoord(j.section)*16;
                for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                    var state=section.getBlockState(x,y,z);
                    if((hasBlock&&state.isOf(target))||(hasBanner&&state.getBlock() instanceof AbstractBannerBlock)){
                        var p=new BlockPos(j.x*16+x,y0+y,j.z*16+z);
                        if(hasBlock&&state.isOf(target)&&found.size()<128)found.add(p);
                        if(hasBanner&&state.getBlock() instanceof AbstractBannerBlock&&exposed.size()<64&&isExposed(mc,p))exposed.add(p);
                    }
                }
            }
            if(found.isEmpty())hits.remove(j);else hits.put(j,found);
            if(exposed.isEmpty())banners.remove(j);else banners.put(j,exposed);
        }
        if(++tick%5==0){
            var p=mc.player.getBlockPos();
            nearest=hits.values().stream().flatMap(Collection::stream).filter(AssistantClient::inRange).sorted(Comparator.comparingDouble(a->a.getSquaredDistance(p))).limit(128).toList();
        }
    }
    boolean isExposed(MinecraftClient mc,BlockPos p){
        for(var d:Direction.values()){var n=p.offset(d);if(AssistantClient.inRange(n)&&mc.world.getBlockState(n).isAir())return true;}
        return false;
    }
    List<Hazard> hazards(MinecraftClient mc){
        List<Hazard> out=new ArrayList<>();
        Map<ChunkPos,List<BlockPos>> arrows=new HashMap<>();
        Map<ChunkPos,List<BlockPos>> clusters=new HashMap<>();
        for(var e:mc.world.getEntities()){
            if(!e.isAlive()||e.isInvisibleTo(mc.player)||!AssistantClient.inRange(e.getBlockPos()))continue;
            String type=Registries.ENTITY_TYPE.getId(e.getType()).getPath();var p=e.getBlockPos();
            if(type.equals("tnt_minecart")||type.equals("tnt"))out.add(new Hazard("Explosive entity detected",p));
            if(type.equals("arrow")||type.equals("spectral_arrow"))arrows.computeIfAbsent(new ChunkPos(p),k->new ArrayList<>()).add(p);
            if(type.equals("armor_stand")||type.equals("chest_minecart"))clusters.computeIfAbsent(new ChunkPos(p),k->new ArrayList<>()).add(p);
        }
        for(var a:arrows.values())if(a.size()>=12)out.add(new Hazard("Possible arrow accumulation",a.getFirst()));
        for(var a:clusters.values())if(a.size()>=12)out.add(new Hazard("Suspicious entity concentration",a.getFirst()));
        for(var a:banners.values())if(a.size()>=4)out.add(new Hazard("Suspicious exposed banner arrangement",a.getFirst()));
        out.removeIf(h->!AssistantClient.inRange(h.pos));
        out.sort(Comparator.comparingDouble(h->h.pos.getSquaredDistance(mc.player.getBlockPos())));
        last=List.copyOf(out.subList(0,Math.min(32,out.size())));return last;
    }
}
