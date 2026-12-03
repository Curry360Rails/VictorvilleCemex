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
		RailwayTrack sourceTrack = train.getTrack(true);
		double sourceOffset = train.getOffset(true, METER);
	    RailwayAStarProvider provider =
	            new RailwayAStarProvider(railwayNetwork, train, targetTrack, targetOffset);

	    AStar astar = new AStar();

	    GraphRoute route = astar.compute(
	            provider,
	            sourceTrack,   // source vertex: RailwayTrack
	            targetTrack,   // target vertex: RailwayTrack
	            null,          // optional vertex filter; tracks
	            null           // optional edge filter; switches
	    );
	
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