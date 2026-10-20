package com.onepunchcrafts.runtime.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;

/** The exact terrain algorithm used by Minecraft and the voxel-world simulation. */
public final class BorosTerrainSweep {
    public record Cell(int x,int y,int z) {}
    public record Box(double minX,double minY,double minZ,double maxX,double maxY,double maxZ) {
        public Box move(double x,double y,double z){return new Box(minX+x,minY+y,minZ+z,maxX+x,maxY+y,maxZ+z);}
        public Box inflate(double r){return new Box(minX-r,minY-r,minZ-r,maxX+r,maxY+r,maxZ+r);}
    }
    public enum Kind { AIR, SOLID, PROTECTED, UNLOADED }
    public enum Stop { NONE, PROTECTED, UNLOADED, BUDGET, INVALID }
    public interface World {
        Kind kind(Cell cell);
        boolean breakBlock(Cell cell);
        boolean collides(Box body);
    }
    public record Result(int coreBroken,int wakeBroken,int coreAttempts,int wakeAttempts,
                         double preparedDistance,Stop stop) {}
    private record Candidate(Cell cell,double distance) {}
    private BorosTerrainSweep() {}
    public static int coreBudget(int form){return form==2?1024:form==1?512:192;}
    public static int wakeBudget(int form){return form==2?512:form==1?256:96;}
    public static double wakeRadius(int form,double speed) {
        return 0.9+Math.max(0,Math.min(2,form))*0.65+Math.min(1,speed/(form==2?28.0:form==1?16.0:8.0))*2.4;
    }

    public static Result clear(World world,Box body,double vx,double vy,double vz,int form,
                               int coreLimit,int wakeLimit,long seed) {
        double speed=Math.sqrt(vx*vx+vy*vy+vz*vz);
        if(!Double.isFinite(speed) || speed<0.00001 || speed>64)
            return new Result(0,0,0,0,0,Stop.INVALID);
        double dx=vx/speed,dy=vy/speed,dz=vz/speed;
        double ahead=Math.min(96,Math.max(3,speed*2));
        int steps=(int)Math.ceil(ahead/0.4),used=0,broken=0;
        double prepared=0;Stop stop=Stop.NONE;
        var visited=new HashSet<Cell>();
        for(int step=0;step<=steps;step++) {
            double distance=ahead*step/steps;
            Box next=body.move(dx*distance,dy*distance,dz*distance);
            Box clearance=next.inflate(0.2);
            var row=new ArrayList<Cell>();
            boolean denied=false,exhausted=false;
            for(int x=floor(clearance.minX);x<=floor(clearance.maxX);x++)
                for(int y=floor(clearance.minY);y<=floor(clearance.maxY);y++)
                    for(int z=floor(clearance.minZ);z<=floor(clearance.maxZ);z++) {
                        Cell cell=new Cell(x,y,z);
                        if(world.kind(cell)==Kind.UNLOADED)
                            return new Result(broken,0,used,0,prepared,Stop.UNLOADED);
                        if(visited.add(cell))row.add(cell);
                    }
            double cx=(next.minX+next.maxX)/2,cy=(next.minY+next.maxY)/2,cz=(next.minZ+next.maxZ)/2;
            row.sort(Comparator.comparingDouble(c->square(c.x+0.5-cx)+square(c.y+0.5-cy)+square(c.z+0.5-cz)));
            for(Cell cell:row) {
                Kind kind=world.kind(cell);
                if(kind==Kind.AIR)continue;
                if(kind==Kind.PROTECTED){denied=true;continue;}
                if(used>=coreLimit){exhausted=true;continue;}
                used++;
                if(world.breakBlock(cell))broken++;else denied=true;
            }
            // Only the physical body decides whether the corridor can advance, not its padding.
            if(world.collides(next)) {
                stop=denied?Stop.PROTECTED:exhausted?Stop.BUDGET:Stop.PROTECTED;
                break;
            }
            prepared=distance;
        }

        // Pressure excavates a real swept volume around this tick's reachable flight path.
        // It does not consume the budget reserved for clearing obstacles ahead of the body.
        int wakeUsed=0,wakeBroken=0;
        if(speed>=1.5 && wakeLimit>0 && prepared>0
                && (stop==Stop.NONE || prepared>wakeRadius(form,speed)+0.5)) {
            double radius=wakeRadius(form,speed);
            // Leave an entire pressure radius before a remaining wall; the wake cannot reach through it.
            double length=Math.min(speed,stop==Stop.NONE?prepared:prepared-radius-0.5);
            double ax=(body.minX+body.maxX)/2,ay=(body.minY+body.maxY)/2,az=(body.minZ+body.maxZ)/2;
            double bx=ax+dx*length,by=ay+dy*length,bz=az+dz*length;
            var candidates=new ArrayList<Candidate>();
            for(int x=floor(Math.min(ax,bx)-radius);x<=floor(Math.max(ax,bx)+radius);x++)
                for(int y=floor(Math.min(ay,by)-radius);y<=floor(Math.max(ay,by)+radius);y++)
                    for(int z=floor(Math.min(az,bz)-radius);z<=floor(Math.max(az,bz)+radius);z++) {
                        Cell cell=new Cell(x,y,z);
                        if(visited.contains(cell))continue;
                        double projection=Math.max(0,Math.min(length,(x+0.5-ax)*dx+(y+0.5-ay)*dy+(z+0.5-az)*dz));
                        double distance=square(x+0.5-ax-dx*projection)+square(y+0.5-ay-dy*projection)
                                +square(z+0.5-az-dz*projection);
                        double rim=0.94+0.06*Math.sin(x*1.9+y*0.7+z*1.3+(seed&255)*0.13);
                        if(distance<=radius*radius*rim)candidates.add(new Candidate(cell,distance));
                    }
            candidates.sort(Comparator.comparingDouble(Candidate::distance));
            for(Candidate candidate:candidates) {
                if(wakeUsed>=wakeLimit)break;
                if(world.kind(candidate.cell)!=Kind.SOLID)continue;
                wakeUsed++;
                if(world.breakBlock(candidate.cell))wakeBroken++;
            }
        }
        return new Result(broken,wakeBroken,used,wakeUsed,prepared,stop);
    }
    private static int floor(double value){return (int)Math.floor(value);}
    private static double square(double value){return value*value;}
}
