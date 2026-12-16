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
    record Hazard(String label,BlockPos pos,int confidence,List<BlockPos> evidence){
        Hazard(String label,BlockPos pos){this(label,pos,3,List.of(pos));}
    }
    record Job(int x,int z,int section){}
    private final ArrayDeque<Job> queue=new ArrayDeque<>();
    private final ArrayDeque<ChunkPos> hazardQueue=new ArrayDeque<>();
    private final Map<Job,BitSet> hits=new HashMap<>();
    private final Set<Job> queued=new HashSet<>();
    private final Set<ChunkPos> known=new HashSet<>();
    private final Set<ChunkPos> dirtyMarkers=new LinkedHashSet<>();
    private final Set<ChunkPos> changedChunks=new HashSet<>();
    private boolean nearestComplete;
    private long scanNanos,selectionNanos;
    boolean complete(){return queue.isEmpty()&&nearestComplete;}
    String status(){return queue.size()+" queued sections | "+(scanNanos/1000)+" us scan";}
    private int discovery;
    private final Map<ChunkPos,List<BlockPos>> markers=new HashMap<>();
    private List<BlockPos> nearest=List.of();
    private List<Hazard> last=List.of();
    private int cx=Integer.MIN_VALUE,cz,radius,tick;
    private String filter="";
    private boolean hazardMode;
    void clear(){queue.clear();queued.clear();known.clear();dirtyMarkers.clear();changedChunks.clear();nearestComplete=false;hazardQueue.clear();hits.clear();markers.clear();nearest=List.of();last=List.of();cx=Integer.MIN_VALUE;}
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
    private void enqueue(Job j){if(queued.add(j))queue.addLast(j);}
    void changed(BlockPos p){
        if(cx==Integer.MIN_VALUE||!AssistantClient.inRange(p))return;
        var chunk=new ChunkPos(p);
        if(!filter.isEmpty()){
            int section=AssistantClient.MC.world.getSectionIndex(p.getY());
            var job=new Job(chunk.x,chunk.z,section);
            // Old bits cannot be trusted until the dirty section has been rescanned.
            hits.remove(job);if(queued.add(job))queue.addFirst(job);
        }
        if(hazardMode)dirtyMarkers.add(chunk);
    }
    void chunkChanged(ChunkPos p){
        if(cx==Integer.MIN_VALUE)return;
        changedChunks.add(p);discovery=0;
    }
    private void discover(MinecraftClient mc,BlockPos origin){
        var available=new LinkedHashSet<>(loaded(mc));
        known.removeAll(changedChunks);known.retainAll(available);
        hits.keySet().removeIf(j->{var p=new ChunkPos(j.x,j.z);return !available.contains(p)||changedChunks.contains(p);});
        queue.removeIf(j->!available.contains(new ChunkPos(j.x,j.z)));queued.clear();queued.addAll(queue);
        markers.keySet().removeAll(changedChunks);changedChunks.clear();
        markers.keySet().removeIf(p->!available.contains(p));
        for(var p:available)if(known.add(p)){
            var chunk=mc.world.getChunkManager().getChunk(p.x,p.z,ChunkStatus.FULL,false);
            if(chunk==null)continue;
            if(hazardMode)dirtyMarkers.add(p);
            if(filter.isEmpty())continue;
            ArrayList<Integer> order=new ArrayList<>();
            for(int i=0;i<chunk.getSectionArray().length;i++)order.add(i);
            order.sort(Comparator.comparingInt(i->Math.abs(mc.world.sectionIndexToCoord(i)*16+8-origin.getY())));
            for(int i:order)enqueue(new Job(p.x,p.z,i));
        }
    }
    void tick(MinecraftClient mc,String block,boolean hazards){
        if(block.isEmpty()&&!hazards){clear();return;}
        var center=mc.player.getChunkPos();int r=mc.options.getClampedViewDistance();
        if(cx==Integer.MIN_VALUE||!filter.equals(block)||hazardMode!=hazards){
            clear();filter=block;hazardMode=hazards;discovery=0;
        }
        if(cx!=center.x||cz!=center.z||radius!=r){cx=center.x;cz=center.z;radius=r;discovery=0;}
        var origin=mc.player.getBlockPos();
        if(discovery--<=0){discover(mc,origin);discovery=20;}
        // Low-frequency repair for block entity changes not accompanied by a block-state update.
        if(hazards&&tick%200==0)dirtyMarkers.addAll(known);
        if(hazards&&hazardQueue.isEmpty()&&!dirtyMarkers.isEmpty()){
            hazardQueue.addAll(dirtyMarkers);dirtyMarkers.clear();
        }
        var id=block.isEmpty()?null:Identifier.tryParse(block);
        Block target=id==null?null:Registries.BLOCK.get(id);
        long started=System.nanoTime(),deadline=started+1_500_000L;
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
            Job j=queue.removeFirst();queued.remove(j);if(Math.abs(j.x-cx)>radius||Math.abs(j.z-cz)>radius)continue;var chunk=mc.world.getChunkManager().getChunk(j.x,j.z,ChunkStatus.FULL,false);
            if(chunk==null){hits.remove(j);continue;}
            var section=chunk.getSection(j.section);
            if(!section.hasAny(s->s.isOf(target))){hits.remove(j);continue;}
            // 512 bytes per dense section, not thousands of BlockPos objects.
            BitSet found=new BitSet(4096);
            for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++)
                if(section.getBlockState(x,y,z).isOf(target))found.set((y<<8)|(z<<4)|x);
            if(found.isEmpty())hits.remove(j);else hits.put(j,found);
        }
        scanNanos=System.nanoTime()-started;
        if(++tick%5==0)rebuildNearest(mc,origin);
    }
    static long lowerBound(int px,int py,int pz,int x,int y,int z){
        long dx=Math.max(0,Math.max(x-px,px-(x+15)));
        long dy=Math.max(0,Math.max(y-py,py-(y+15)));
        long dz=Math.max(0,Math.max(z-pz,pz-(z+15)));
        return dx*dx+dy*dy+dz*dz;
    }
    private void rebuildNearest(MinecraftClient mc,BlockPos origin){
        var distance=Comparator.<BlockPos>comparingDouble(a->a.getSquaredDistance(origin));
        var best=new PriorityQueue<BlockPos>(distance.reversed());
        var jobs=new ArrayList<>(hits.keySet());
        java.util.function.ToLongFunction<Job> bound=j->lowerBound(origin.getX(),origin.getY(),origin.getZ(),j.x*16,mc.world.sectionIndexToCoord(j.section)*16,j.z*16);
        jobs.sort(Comparator.comparingLong(bound));
        long started=System.nanoTime(),deadline=started+3_000_000L;nearestComplete=true;
        for(var j:jobs){
            if(best.size()==128&&bound.applyAsLong(j)>best.peek().getSquaredDistance(origin))break;
            if(System.nanoTime()>deadline){nearestComplete=false;break;}
            if(!AssistantClient.inRange(new BlockPos(j.x*16,origin.getY(),j.z*16)))continue;
            var bits=hits.get(j);int y0=mc.world.sectionIndexToCoord(j.section)*16;
            for(int i=bits.nextSetBit(0);i>=0;i=bits.nextSetBit(i+1)){
                var p=new BlockPos(j.x*16+(i&15),y0+(i>>8),j.z*16+((i>>4)&15));
                if(best.size()<128)best.add(p);else if(distance.compare(p,best.peek())<0){best.poll();best.add(p);}
            }
        }
        nearest=best.stream().sorted(distance).toList();selectionNanos=System.nanoTime()-started;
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
    private static final int CLUSTER_LIMIT=2048;
    record Cell(int x,int y,int z){}
    static List<List<BlockPos>> cluster(List<BlockPos> points,int radius,int min){
        Map<Cell,List<BlockPos>> cells=new HashMap<>();
        for(var p:points.subList(0,Math.min(CLUSTER_LIMIT,points.size()))){
            var cell=new Cell(Math.floorDiv(p.getX(),radius),Math.floorDiv(p.getY(),radius),Math.floorDiv(p.getZ(),radius));
            cells.computeIfAbsent(cell,k->new ArrayList<>()).add(p);
        }
        var groups=new ArrayList<List<BlockPos>>();
        Set<Cell> used=new HashSet<>();
        // Join neighboring cells only if positions are close; avoid counting an entire chunk as a trap.
        var keys=new ArrayList<>(cells.keySet());
        keys.sort(Comparator.comparingInt(Cell::x).thenComparingInt(Cell::y).thenComparingInt(Cell::z));
        for(var cell:keys){
            if(used.contains(cell))continue;
            var seed=cells.get(cell);var anchor=seed.getFirst();
            var candidates=new ArrayList<BlockPos>();var accepted=new ArrayList<Cell>();
            for(int dx=-1;dx<=1;dx++)for(int dy=-1;dy<=1;dy++)for(int dz=-1;dz<=1;dz++){
                var other=new Cell(cell.x+dx,cell.y+dy,cell.z+dz);
                if(used.contains(other))continue;
                var list=cells.get(other);if(list==null)continue;
                int before=candidates.size();
                for(var p:list)if(p.getSquaredDistance(anchor)<=radius*radius)candidates.add(p);
                if(candidates.size()>before)accepted.add(other);
            }
            if(candidates.size()>=min){groups.add(List.copyOf(candidates));used.addAll(accepted);}
        }
        return groups;
    }
    List<Hazard> hazards(MinecraftClient mc){
        List<Hazard> out=new ArrayList<>();
        List<BlockPos> arrows=new ArrayList<>(),stands=new ArrayList<>(),carts=new ArrayList<>(),signs=new ArrayList<>(),banners=new ArrayList<>();
        var cfg=AssistantClient.CFG;
        for(var e:mc.world.getEntities()){
            if(!e.isAlive()||e.isInvisibleTo(mc.player)||!AssistantClient.inRange(e.getBlockPos()))continue;
            String type=Registries.ENTITY_TYPE.getId(e.getType()).getPath();var p=e.getBlockPos();
            if(cfg.hazardExplosives&&(type.equals("tnt_minecart")||type.equals("tnt")))out.add(new Hazard(type.equals("tnt_minecart")?"TNT minecart detected":"Primed TNT detected",p));
            if(cfg.hazardArrows&&(type.equals("arrow")||type.equals("spectral_arrow"))&&arrows.size()<CLUSTER_LIMIT)arrows.add(p);
            if(cfg.hazardSurface&&type.equals("armor_stand")&&stands.size()<CLUSTER_LIMIT)stands.add(p);
            if(cfg.hazardSurface&&type.equals("chest_minecart")&&carts.size()<CLUSTER_LIMIT)carts.add(p);
        }
        var origin=mc.player.getBlockPos();
        Comparator<BlockPos> dist=Comparator.comparingDouble(p->p.getSquaredDistance(origin));
        for(var a:cluster(arrows,5,12))out.add(new Hazard("Possible arrow hazard",a.stream().min(dist).orElseThrow(),2,List.copyOf(a.subList(0,Math.min(16,a.size())))));
        if(cfg.hazardSurface){
            // Restrict cached surface evidence to current chunks and verify block type again.
            for(var entry:markers.entrySet()){
                if(!AssistantClient.inRange(new BlockPos(entry.getKey().x*16,origin.getY(),entry.getKey().z*16)))continue;
                for(var p:entry.getValue()){
                    if(signs.size()+banners.size()>=CLUSTER_LIMIT)break;
                    var b=mc.world.getBlockState(p).getBlock();
                    if(b instanceof AbstractBannerBlock)banners.add(p);
                    else if(b instanceof AbstractSignBlock)signs.add(p);
                }
            }
            var surface=new ArrayList<BlockPos>();surface.addAll(banners);surface.addAll(signs);
            surface.sort(dist);
            for(var a:cluster(surface,6,4)){
                var p=a.stream().min(dist).orElseThrow();
                if(!isExposed(mc,p))continue;
                boolean drop=dropNear(mc,p);
                // A decorative arrangement alone is not evidence of a functional trap.
                if(drop)out.add(new Hazard("Possible pitfall near exposed markers",p,2,a.stream().filter(q->isExposed(mc,q)).limit(12).toList()));
                else if(cfg.hazardLowConfidence)out.add(new Hazard("Unusual exposed banner/sign arrangement",p,1,a.stream().filter(q->isExposed(mc,q)).limit(12).toList()));
            }
            var objects=new ArrayList<BlockPos>();objects.addAll(stands);objects.addAll(carts);
            if(cfg.hazardLowConfidence)for(var a:cluster(objects,5,12))out.add(new Hazard("Unusual entity concentration",a.stream().min(dist).orElseThrow(),1,a.stream().limit(12).toList()));
        }
        out.removeIf(h->!AssistantClient.inRange(h.pos));
        out.sort(Comparator.<Hazard>comparingDouble(h->h.pos.getSquaredDistance(origin)).thenComparing(Comparator.comparingInt(Hazard::confidence).reversed()));
        last=List.copyOf(out.subList(0,Math.min(32,out.size())));return last;
    }
}
