import java.util.*;
public class ClearanceTests {
static final int METER=0;
static class Agent {}
static class Train extends Agent { double getLength(int u){return 56.4;} }
static class RailwaySwitch { List<RailwayTrack> tracks=new ArrayList<>(); List<RailwayTrack> getTracks(){return tracks;} boolean trackStarts(RailwayTrack t){return t.start==this;} }
static class RailwayTrack { double len; RailwaySwitch start,end; boolean blocked; List<Agent> occupants=new ArrayList<>(); RailwayTrack(double l,RailwaySwitch a,RailwaySwitch b){len=l;start=a;end=b;if(a!=null)a.tracks.add(this);if(b!=null)b.tracks.add(this);} boolean isBlocked(){return blocked;} boolean isAvailableFor(Train t){return true;} List<Agent> getTrains(){return occupants;} double length(int u){return len;} RailwaySwitch getStartSwitch(){return start;} RailwaySwitch getEndSwitch(){return end;} }
static boolean angleAtSwitchIsAcute(RailwaySwitch s,RailwayTrack a,RailwayTrack b){return false;}
    public static final class Clearance {
        public final RailwayTrack track;
        public final double offset;
        Clearance(RailwayTrack track, double offset) { this.track=track; this.offset=offset; }
    }
    public static Clearance clearance(Train train, RailwayTrack first, RailwaySwitch entry) {
        if (first == null || entry == null) return null;
        return extend(train, first, entry, train.getLength(METER)+0.01,
            new java.util.HashSet<RailwayTrack>());
    }
    private static Clearance extend(Train train, RailwayTrack track, RailwaySwitch entry,
            double remaining, java.util.Set<RailwayTrack> visited) {
        if (!visited.add(track) || track.isBlocked() || !track.isAvailableFor(train)) return null;
        for (Agent other : track.getTrains()) if (other != train) return null;
        double len=track.length(METER);
        if (len <= 0) return null;
        boolean increasing=entry.trackStarts(track);
        if (remaining <= len) return new Clearance(track, increasing ? remaining : len-remaining);
        RailwaySwitch exit=increasing ? track.getEndSwitch() : track.getStartSwitch();
        if (exit == null || exit == entry) return null;
        for (RailwayTrack next : exit.getTracks()) {
            if (next == track || visited.contains(next) || angleAtSwitchIsAcute(exit,track,next)) continue;
            Clearance result=extend(train,next,exit,remaining-len,new java.util.HashSet<RailwayTrack>(visited));
            if (result != null) return result;
        }
        return null;
    }


static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("PASS "+name);}
public static void main(String[] args){Train t=new Train(); RailwaySwitch a=new RailwaySwitch(),b=new RailwaySwitch(),c=new RailwaySwitch(); RailwayTrack first=new RailwayTrack(41.787142,a,b), next=new RailwayTrack(100,b,c); Clearance x=clearance(t,first,a);check(x.track==next && Math.abs(x.offset-14.622858)<1e-6,"multi-track clearance");next.occupants.add(new Agent());check(clearance(t,first,a)==null,"occupied extension");next.occupants.clear();next.blocked=true;check(clearance(t,first,a)==null,"blocked extension");next.blocked=false;check(clearance(t,next,c).track==next && Math.abs(clearance(t,next,c).offset-43.59)<1e-6,"reverse offset");RailwayTrack shortTrack=new RailwayTrack(10,new RailwaySwitch(),null);check(clearance(t,shortTrack,shortTrack.start)==null,"dead end");check(clearance(t,next,b).track==next,"single-track clearance");}
}
