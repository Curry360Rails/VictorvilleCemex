import com.anylogic.engine.Agent;
import com.anylogic.engine.Position;
import com.anylogic.engine.markup.RailwayNetwork;
import com.anylogic.engine.markup.RailwaySwitch;
import com.anylogic.engine.markup.RailwayTrack;
import com.anylogic.engine.routing.astar.IAStarProvider;

import java.util.ArrayList;
import java.util.List;

public class RailwayAStarProvider implements IAStarProvider {

    private final RailwayNetwork network;
    public final java.util.Set<RailwayTrack> excluded = new java.util.HashSet<>();
    private final Train train;
    
    private final RailwayTrack sourceTrack;
    private final double sourceOffset;
    
    private final RailwayTrack targetTrack;
    private final double targetOffset;

    // Small distance used to estimate local track direction near a switch.
    // Use your model distance units.
    private static final double directionProbeOffset = 1.0;

    /*
    public RailwayAStarProvider(
    		RailwayNetwork network,
    		Train train,
    		RailwayTrack targetTrack,
    		double targetOffset
	) {
        this(network, train, targetTrack, targetOffset);
    }
    */

    public RailwayAStarProvider(
            RailwayNetwork network,
            Train train,
            //double directionProbeOffset,
            RailwayTrack targetTrack,
            double targetOffset
    ) {
        this.network = network;
        this.train = train;
        //this.directionProbeOffset = directionProbeOffset;
        
        // A* costs and geometry use model units; public routing inputs use metres.
        this.sourceTrack = train.getTrack(true);
        this.sourceOffset = train.getOffset(true, METER) * sourceTrack.length() / sourceTrack.length(METER);
        
        this.targetTrack = targetTrack;
        this.targetOffset = targetOffset * targetTrack.length() / targetTrack.length(METER);
    }

    @Override
    public List<Object> getOutgoingEdges(Object vertex, Object fromEdge) {
        RailwayTrack currentTrack = (RailwayTrack) vertex;

        List<Object> result = new ArrayList<>();

        RailwaySwitch startSwitch = currentTrack.getStartSwitch();
        RailwaySwitch endSwitch = currentTrack.getEndSwitch();

        if (startSwitch != null && (currentTrack != sourceTrack || sourceExitClear(currentTrack, startSwitch))) {
            result.add(startSwitch);
        }

        if (endSwitch != null && endSwitch != startSwitch && (currentTrack != sourceTrack || sourceExitClear(currentTrack, endSwitch))) {
            result.add(endSwitch);
        }

        return result;
    }
    
    private boolean isTrackOccupiedByOtherTrain(RailwayTrack track) {
    	List<Agent> trainsToAvoid = track.getTrains();
        if (track == null || trainsToAvoid == null) {
            return false;
        }

        for (Agent otherTrain : trainsToAvoid) {
            if (otherTrain == null) {
                continue;
            }

            if (otherTrain == train) {
                continue;
            }

            if (((Train)otherTrain).getTrack(true) == track
            		|| ((Train)otherTrain).getTrack(false) == track) {
                return true;
            }
        }

        return false;
    }

    // Check the occupied interval of each other consist wholly on this track.
    // Contact at the destination boundary is permitted for startup assembly.
    static boolean crossesOccupied(double a, double b, double lo, double hi) {
        return Math.min(Math.max(a,b),hi)-Math.max(Math.min(a,b),lo)>0.00001;
    }
    private boolean intervalClear(RailwayTrack track, double a, double b) {
        for (Agent item:track.getTrains()) {
            if (item==train || !(item instanceof Train)) continue;
            Train other=(Train)item;
            if(other.getTrack(true)!=track || other.getTrack(false)!=track) continue;
            double x=other.getOffset(true,METER), y=other.getOffset(false,METER);
            if(crossesOccupied(a,b,Math.min(x,y),Math.max(x,y))) {
                traceln("[ROUTE OCCUPIED INTERVAL] track="+track.getName()+" path="+a+".."+b+" occupied="+x+".."+y);
                return false;
            }
        }
        return true;
    }
    private boolean sourceExitClear(RailwayTrack track, RailwaySwitch sw) {
        if(train.getTrack(false)!=track) return true;
        double a=train.getOffset(true,METER), b=train.getOffset(false,METER);
        boolean start=sw.trackStarts(track);
        return intervalClear(track,start?Math.min(a,b):Math.max(a,b),start?0:track.length(METER));
    }

    @Override
    public List<Object> getOppositeVertices(Object vertex, Object edge) {
        RailwayTrack currentTrack = (RailwayTrack) vertex;
        RailwaySwitch sw = (RailwaySwitch) edge;

        List<Object> result = new ArrayList<>();

        for (RailwayTrack candidateTrack : sw.getTracks()) {
            if (excluded.contains(candidateTrack) || candidateTrack == currentTrack) {
                continue;
            }

            if (candidateTrack == targetTrack && !intervalClear(candidateTrack, sw.trackStarts(candidateTrack)?0:candidateTrack.length(METER), targetOffset*candidateTrack.length(METER)/candidateTrack.length())) continue;

            if (candidateTrack.isBlocked()) {
                continue;
            }

            if (train != null && !candidateTrack.isAvailableFor(train)) {
                continue;
            }
            
         // Avoid occupied tracks entirely, unless this is the destination track.
            if (candidateTrack != targetTrack
                    && isTrackOccupiedByOtherTrain(candidateTrack)) {
                continue;
            }

            // Reject sharp diverging turns:
            // if the angle between the two tracks at the switch is acute,
            // do not allow currentTrack -> candidateTrack.
            if (angleAtSwitchIsAcute(sw, currentTrack, candidateTrack)) {
                continue;
            }

            result.add(candidateTrack);
        }

        return result;
    }

    @Override
    public double getEdgeScore(Object edge, Object fromVertex, Object toVertex) {
        return 0.0;
    }

    @Override
    public double getVertexScore(Object vertex, Object fromEdge, Object toEdge) {
        RailwayTrack track = (RailwayTrack) vertex;

        // Source and target are the same track.
        if (track == sourceTrack && track == targetTrack) {
            return Math.abs(targetOffset - sourceOffset);
        }

        // Source track:
        // charge only distance from the train's current offset to the exit switch.
        if (track == sourceTrack) {
            RailwaySwitch exitSwitch = (RailwaySwitch) toEdge;

            if (exitSwitch == null) {
                return 0.0;
            }

            double exitOffset = exitSwitch.trackStarts(track)
                    ? 0.0
                    : track.length();

            return Math.abs(exitOffset - sourceOffset);
        }

        // Destination track:
        // charge only distance from the entry switch to the requested destination offset.
        if (track == targetTrack) {
            RailwaySwitch entrySwitch = (RailwaySwitch) fromEdge;

            if (entrySwitch == null) {
                return 0.0;
            }

            double entryOffset = entrySwitch.trackStarts(track)
                    ? 0.0
                    : track.length();

            return Math.abs(targetOffset - entryOffset);
        }

        // Intermediate tracks:
        // full traversal cost.
        return track.length();
    }

    @Override
    public double getHeuristicScore(Object sourceVertex, Object targetVertex) {
        RailwayTrack sourceTrack = (RailwayTrack) sourceVertex;
        RailwayTrack destinationTrack = (RailwayTrack) targetVertex;

        Position ps = new Position();
        Position pt = new Position();

        sourceTrack.getPositionAtOffset(sourceTrack.length() / 2.0, ps);

        if (destinationTrack == targetTrack) {
            if (targetOffset < 0 || targetOffset > destinationTrack.length()) {
                traceln("[HEURISTIC OUT OF RANGE] train="+train.id+" source="+sourceTrack.getName()+" target="+destinationTrack.getName()+" raw_offset="+targetOffset+" length_model="+destinationTrack.length()+" length_m="+destinationTrack.length(METER)+" if_raw_is_metres_model="+(targetOffset*destinationTrack.length()/destinationTrack.length(METER)));
            }
            destinationTrack.getPositionAtOffset(targetOffset, pt);
        } else {
            destinationTrack.getPositionAtOffset(destinationTrack.length() / 2.0, pt);
        }

        double dx = ps.getX() - pt.getX();
        double dy = ps.getY() - pt.getY();
        double dz = ps.getZ() - pt.getZ();

        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
    
    /*
     *  makes the search behave more like Dijkstra’s algorithm and 
     * 	avoids a bad heuristic producing surprising route choices
    @Override
    public double getHeuristicScore(Object sourceVertex, Object targetVertex) {
        return 0.0;
    }
    */

    public static boolean angleAtSwitchIsAcute(
            RailwaySwitch sw,
            RailwayTrack trackA,
            RailwayTrack trackB
    ) {
        Vector3D a = outwardDirectionAtSwitch(sw, trackA);
        Vector3D b = outwardDirectionAtSwitch(sw, trackB);

        if (a == null || b == null) {
            return false;
        }

        double dot = a.dot(b);

        // If both vectors are normalized:
        // dot > 0 means angle < 90 degrees, i.e. acute.
        return dot > 0.0;
    }

    private static Vector3D outwardDirectionAtSwitch(
            RailwaySwitch sw,
            RailwayTrack track
    ) {
        double len = track.length();

        if (len <= 0) {
            return null;
        }

        double d = Math.min(directionProbeOffset, len / 2.0);

        Position p0 = new Position();
        Position p1 = new Position();

        if (sw.trackStarts(track)) {
            // Track begins at this switch.
            // Outward direction is from offset 0 toward offset d.
            track.getPositionAtOffset(0.0, p0);
            track.getPositionAtOffset(d, p1);
        } else {
            // Track ends at this switch.
            // Outward direction is from the switch/end backward along the track.
            // p0 = position at switch/end
            // p1 = nearby point away from the switch
            track.getPositionAtOffset(len, p0);
            track.getPositionAtOffset(len - d, p1);
        }

        double vx = p1.getX() - p0.getX();
        double vy = p1.getY() - p0.getY();
        double vz = p1.getZ() - p0.getZ();

        Vector3D v = new Vector3D(vx, vy, vz);

        if (v.length() == 0.0) {
            return null;
        }

        return v.normalized();
    }

    // Clearance is measured from the reversal switch, in metres.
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

    // Service traversal: unlike reversal clearance, do not choose an ambiguous branch.
    // All distances are metres. A null result means the operation is not feasible.
    public static Clearance servicePoint(Train train, RailwayTrack track, double offset,
                                         int sign, double distance) {
        if (track == null || !Double.isFinite(offset) || !Double.isFinite(distance)
            || distance < 0 || (sign != 1 && sign != -1)) return null;
        java.util.Set<RailwayTrack> seen = new java.util.HashSet<>();
        while (track != null && seen.add(track)) {
            double len = track.length(METER);
            if (offset < 0 || offset > len || track.isBlocked() || !track.isAvailableFor(train)) return null;
            for (Agent other : track.getTrains()) if (other != train) return null;
            double room = sign > 0 ? len-offset : offset;
            if (distance <= room + 1e-8)
                return new Clearance(track, Math.max(0, Math.min(len, offset+sign*distance)));
            distance -= room;
            RailwaySwitch exit = sign > 0 ? track.getEndSwitch() : track.getStartSwitch();
            if (exit == null) return null;
            RailwayTrack next = null;
            for (RailwayTrack candidate : exit.getTracks()) {
                if (candidate == track || seen.contains(candidate) || angleAtSwitchIsAcute(exit,track,candidate)) continue;
                if (next != null) return null; // no arbitrary turnout selection
                next = candidate;
            }
            if (next == null) return null;
            sign = exit.trackStarts(next) ? 1 : -1;
            track = next; offset = sign > 0 ? 0 : track.length(METER);
        }
        return null;
    }

    private static class Vector3D {
        final double x;
        final double y;
        final double z;

        Vector3D(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        double length() {
            return Math.sqrt(x * x + y * y + z * z);
        }

        Vector3D normalized() {
            double len = length();
            return new Vector3D(x / len, y / len, z / len);
        }

        double dot(Vector3D other) {
            return x * other.x + y * other.y + z * other.z;
        }
    }
}