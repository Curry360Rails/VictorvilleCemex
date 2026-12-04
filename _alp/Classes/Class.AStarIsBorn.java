import com.anylogic.engine.Agent;
import com.anylogic.engine.markup.RailwayNetwork;
import com.anylogic.engine.markup.RailwayTrack;
import com.anylogic.engine.markup.RailwaySwitch;
import com.anylogic.engine.routing.astar.AStar;
import com.anylogic.engine.routing.astar.GraphRoute;

import java.util.List;
/**
 * AStarIsBorn
 */	
public class AStarIsBorn implements Serializable {

	
    /**
     * Default constructor
     */
    public AStarIsBorn() {
    }

	@Override
	public String toString() {
		return super.toString();
	}
	

	public GraphRoute computeAndTraceTrackRoute(
        RailwayNetwork railwayNetwork,
        Train train,
        RailwayTrack targetTrack,
        double targetOffset
	) {
        // Public routing contract: offsets are metres, never pixels.
        if (targetTrack == null || !Double.isFinite(targetOffset) || targetOffset < 0
                || targetOffset > targetTrack.length(METER) + 1e-7)
            throw new IllegalArgumentException("Invalid routing destination (metres): " + targetTrack + ":" + targetOffset);
        targetOffset = Math.min(targetOffset, targetTrack.length(METER));
		RailwayTrack sourceTrack = train.getTrack(true);
		double sourceOffset = train.getOffset(true, METER);
	    RailwayAStarProvider provider =
	            new RailwayAStarProvider(railwayNetwork, train, targetTrack, targetOffset);

	    traceln("[ASTAR INPUT] train="+train.id+" source="+sourceTrack.getName()+" source_m="+sourceOffset+" target="+targetTrack.getName()+" target_raw="+targetOffset+" target_length_m="+targetTrack.length(METER)+" target_length_model="+targetTrack.length());
	    AStar astar = new AStar();

	    GraphRoute route;
        // Reject a candidate route only when a reversal has no usable clearance extension.
        while (true) {
            route = astar.compute(provider, sourceTrack, targetTrack, null, null);
            if (route == null || route.getVertices() == null) break;
            List<Object> v=route.getVertices();
            RailwayTrack rejected=null;
            for (int i=0;i+2<v.size();i++) {
                RailwayTrack a=(RailwayTrack)v.get(i), b=(RailwayTrack)v.get(i+1), c=(RailwayTrack)v.get(i+2);
                RailwaySwitch sw=common(a,c);
                if (sw!=null && common(a,b)==sw && common(b,c)==sw && RailwayAStarProvider.angleAtSwitchIsAcute(sw,a,c)
                    && RailwayAStarProvider.clearance(train,b,sw)==null) { rejected=b; break; }
            }
            if (rejected==null) break;
            traceln("[CLEARANCE REPLAN] excluding "+rejected.getName());
            if (!provider.excluded.add(rejected)) { route=null; break; }
            astar=new AStar();
        }

	    if (route == null || route.getVertices() == null || route.getVertices().isEmpty()) {
	        traceln("No railway route found from "
	                + trackName(sourceTrack)
	                + " to "
	                + trackName(targetTrack));
	        return route;
	    }

	    traceln("Railway route from "
	            + trackName(sourceTrack)
	            + " to "
	            + trackName(targetTrack)
	            + ":");

	    List<Object> vertices = route.getVertices();

	    for (int i = 0; i < vertices.size(); i++) {
	        RailwayTrack track = (RailwayTrack) vertices.get(i);
	        traceln(i + ": " + trackName(track));
	    }

	    return route;
	}

    private RailwaySwitch common(RailwayTrack a, RailwayTrack b) {
        for (RailwaySwitch sw : new RailwaySwitch[]{a.getStartSwitch(),a.getEndSwitch()})
            if (sw!=null) for (RailwayTrack t:sw.getTracks()) if(t==b) return sw;
        return null;
    }

	private String trackName(RailwayTrack track) {
	    if (track == null) {
	        return "<null track>";
	    }

	    String name = track.getName();

	    if (name == null || name.isEmpty()) {
	        return "<unnamed track " + track + ">";
	    }

	    return name;
	}
	/**
	 * This number is here for model snapshot storing purpose<br>
	 * It needs to be changed when this class gets changed
	 */ 
	private static final long serialVersionUID = 1L;

}