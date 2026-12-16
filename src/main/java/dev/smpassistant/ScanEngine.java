package dev.smpassistant;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.*;
import net.minecraft.block.*;
import java.util.*;
final class ScanEngine {
    record Hazard(String label,BlockPos pos){}
    record Job(int x,int z,int section){}
    private final ArrayDeque<Job> queue=new ArrayDeque<>();
    private final ArrayDeque<ChunkPos> hazardQueue=new ArrayDeque<>();
    private final Map<Job,List<BlockPos>> hits=new HashMap<>();
    private final Map<ChunkPos,List<BlockPos>> markers=new HashMap<>();
    private List<BlockPos> nearest=List.of();
    private List<Hazard> last=List.of();
    private int cx=Integer.MIN_VALUE,cz,radius,tick;
    private String filter="";
    private boolean hazardMode;
    void clear(){queue.clear();hazardQueue.clear();hits.clear();markers.clear();nearest=List.of();last=List.of();cx=Integer.MIN_VALUE;}
    List<BlockPos> matches(){return nearest;}
    List<Hazard> lastHazards(){return last;}
    private List<ChunkPos> loaded(MinecraftClient mc){
        ArrayList<ChunkPos> out=new ArrayList<>();
        for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            int x=cx+dx,z=cz+dz;
            if(mc.world.getChunkManager().getChunk(x,z,ChunkStatus.FULL,false)!=null)out.add(new ChunkPos(x,z));
        }
        out.sort(Comparator.comparingLong(p->(long)(p.x-cx)*(p.x-cx)+(long)(p.z-cz)*(p.z-cz)));
        return out;
    }
    void tick(MinecraftClient mc,String block,boolean hazards){
        if(block.isEmpty()&&!hazards){clear();return;}
        var center=mc.player.getChunkPos();int r=mc.options.getClampedViewDistance();
        if(cx!=center.x||cz!=center.z||radius!=r||!filter.equals(block)||hazardMode!=hazards){
            clear();cx=center.x;cz=center.z;radius=r;filter=block;hazardMode=hazards;
        }
        var origin=mc.player.getBlockPos();
        if(!block.isEmpty()&&queue.isEmpty()){
            for(var p:loaded(mc)){
                var chunk=mc.world.getChunkManager().getChunk(p.x,p.z,ChunkStatus.FULL,false);
                if(chunk==null)continue;
                ArrayList<Integer> order=new ArrayList<>();
                for(int i=0;i<chunk.getSectionArray().length;i++)order.add(i);
                order.sort(Comparator.comparingInt(i->Math.abs(mc.world.sectionIndexToCoord(i)*16+8-origin.getY())));
                for(int i:order)queue.add(new Job(p.x,p.z,i));
            }
            hits.keySet().removeIf(j->mc.world.getChunkManager().getChunk(j.x,j.z,ChunkStatus.FULL,false)==null);
        }
        if(hazards&&hazardQueue.isEmpty()){
            hazardQueue.addAll(loaded(mc));
            markers.keySet().removeIf(p->mc.world.getChunkManager().getChunk(p.x,p.z,ChunkStatus.FULL,false)==null);
        }
        var id=block.isEmpty()?null:Identifier.tryParse(block);
        Block target=id==null?null:Registries.BLOCK.get(id);
        long deadline=System.nanoTime()+1_500_000L;
        // Block entities are indexed by the chunk already; no palette walk for banners/signs.
        for(int n=0;hazards&&!hazardQueue.isEmpty()&&n<8&&System.nanoTime()<deadline;n++){
            var p=hazardQueue.removeFirst();var chunk=mc.world.getChunkManager().getChunk(p.x,p.z,ChunkStatus.FULL,false);
            if(chunk==null){markers.remove(p);continue;}
            var positions=new ArrayList<BlockPos>();
            for(var be:chunk.getBlockEntities().values()){
                if(be.isRemoved())continue;
                Block b=be.getCachedState().getBlock();
                if((b instanceof AbstractBannerBlock||b instanceof AbstractSignBlock)&&positions.size()<128&&isExposed(mc,be.getPos()))positions.add(be.getPos().toImmutable());
            }
            if(positions.isEmpty())markers.remove(p);else markers.put(p,positions);
        }
        int processed=0;
        while(target!=null&&!queue.isEmpty()&&processed++<24&&System.nanoTime()<deadline){
            Job j=queue.removeFirst();var chunk=mc.world.getChunkManager().getChunk(j.x,j.z,ChunkStatus.FULL,false);
            if(chunk==null){hits.remove(j);continue;}
            var section=chunk.getSection(j.section);
            if(!section.hasAny(s->s.isOf(target))){hits.remove(j);continue;}
            // Maintain the nearest 32 matches per section, avoiding large caches for stone etc.
            Comparator<BlockPos> distance=Comparator.comparingDouble(p->p.getSquaredDistance(origin));
            var found=new PriorityQueue<BlockPos>(distance.reversed());
            int y0=mc.world.sectionIndexToCoord(j.section)*16;
            for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                if(!section.getBlockState(x,y,z).isOf(target))continue;
                var p=new BlockPos(j.x*16+x,y0+y,j.z*16+z);
                if(found.size()<32)found.add(p);else if(distance.compare(p,found.peek())<0){found.poll();found.add(p);}
            }
            if(found.isEmpty())hits.remove(j);else hits.put(j,List.copyOf(found));
        }
        if(++tick%5==0){
            var distance=Comparator.<BlockPos>comparingDouble(a->a.getSquaredDistance(origin));
            var best=new PriorityQueue<BlockPos>(distance.reversed());
            for(var positions:hits.values())for(var p:positions){
                if(best.size()<128)best.add(p);else if(distance.compare(p,best.peek())<0){best.poll();best.add(p);}
            }
            nearest=best.stream().filter(AssistantClient::inRange).filter(p->target!=null&&mc.world.getBlockState(p).isOf(target)).sorted(distance).toList();
        }
    }
    boolean isExposed(MinecraftClient mc,BlockPos p){
        // At least one adjacent air block connected to an open sky column or near the surface.
        if(!AssistantClient.inRange(p))return false;
        int surface=mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ());
        if(p.getY()<surface-4)return false;
        for(var d:Direction.values()){var n=p.offset(d);if(AssistantClient.inRange(n)&&mc.world.getBlockState(n).isAir())return true;}
        return false;
    }
    boolean dropNear(MinecraftClient mc,BlockPos p){
        int center=mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,p.getX(),p.getZ());
        for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){
            var q=p.add(dx,0,dz);
            if(AssistantClient.inRange(q)&&center-mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,q.getX(),q.getZ())>=6)return true;
        }
        return false;
    }
    List<Hazard> hazards(MinecraftClient mc){
        List<Hazard> out=new ArrayList<>();
        Map<ChunkPos,List<BlockPos>> arrows=new HashMap<>();
        Map<ChunkPos,List<BlockPos>> clusters=new HashMap<>();
        for(var e:mc.world.getEntities()){
            if(!e.isAlive()||e.isInvisibleTo(mc.player)||!AssistantClient.inRange(e.getBlockPos()))continue;
            String type=Registries.ENTITY_TYPE.getId(e.getType()).getPath();var p=e.getBlockPos();
            if(type.equals("tnt_minecart")||type.equals("tnt"))out.add(new Hazard(type.equals("tnt_minecart")?"TNT minecart detected":"Primed TNT detected",p));
            if(type.equals("arrow")||type.equals("spectral_arrow"))arrows.computeIfAbsent(new ChunkPos(p),k->new ArrayList<>()).add(p);
            if(type.equals("armor_stand")||type.equals("chest_minecart"))clusters.computeIfAbsent(new ChunkPos(p),k->new ArrayList<>()).add(p);
        }
        var origin=mc.player.getBlockPos();
        Comparator<BlockPos> dist=Comparator.comparingDouble(p->p.getSquaredDistance(origin));
        for(var a:arrows.values())if(a.size()>=12)out.add(new Hazard("Possible arrow railgun (arrow cluster)",a.stream().min(dist).orElseThrow()));
        for(var a:clusters.values())if(a.size()>=12)out.add(new Hazard("Suspicious entity concentration",a.stream().min(dist).orElseThrow()));
        // Use only still-loaded, exposed banner/sign evidence. A drop increases confidence;
        // decoration or storage alone is never a confirmed trap.
        for(var a:markers.values()){
            var valid=a.stream().filter(p->AssistantClient.inRange(p)&&(mc.world.getBlockState(p).getBlock() instanceof AbstractBannerBlock||mc.world.getBlockState(p).getBlock() instanceof AbstractSignBlock)).filter(p->isExposed(mc,p)).sorted(dist).toList();
            if(valid.size()<4)continue;
            var p=valid.getFirst();
            boolean drop=dropNear(mc,p);
            out.add(new Hazard(drop?"Possible pitfall trap (surface indicators)":"Suspicious exposed banner/sign arrangement",p));
        }
        out.removeIf(h->!AssistantClient.inRange(h.pos));
        out.sort(Comparator.comparingDouble(h->h.pos.getSquaredDistance(origin)));
        last=List.copyOf(out.subList(0,Math.min(32,out.size())));return last;
    }
}
