import java.util.*;
public class DirectionTests {
 static class RailwaySwitch { RailwayTrack start; boolean trackStarts(RailwayTrack t){return t.start==this;} }
 static class RailwayTrack { RailwaySwitch start,end; RailwayTrack(RailwaySwitch a,RailwaySwitch b){start=a;end=b;} }
 static class Train { boolean orientation; boolean getOrientation(boolean front){return orientation;} }
 List<RailwayTrack> route; int routeTrackIndex; boolean lastLegForward,debugMovement;
 void traceln(String s){}
 RailwayTrack getRouteTrack(int i){return i<0||i>=route.size()?null:route.get(i);}
 RailwayTrack getCurrentRouteTrack(){return getRouteTrack(routeTrackIndex);}
 RailwayTrack getNextRouteTrack(){return getRouteTrack(routeTrackIndex+1);}
 RailwaySwitch getCommonSwitch(RailwayTrack a,RailwayTrack b){if(a==null||b==null)return null; if(a.start!=null&&(a.start==b.start||a.start==b.end))return a.start; if(a.end!=null&&(a.end==b.start||a.end==b.end))return a.end; return null;}
boolean isTrainMovingForwardToNextTrack(Train train)
{/*ALCODESTART::1796331468676*/

RailwayTrack currentTrack = getCurrentRouteTrack();
RailwayTrack nextTrack = getNextRouteTrack();

if (currentTrack == null || nextTrack == null) {
    return true;
}

RailwaySwitch commonSwitch = getCommonSwitch(currentTrack, nextTrack);

if (commonSwitch == null) {
    return true;
}

// After a completed leg, retain its direction unless the planned route
// returns through the same switch (a clearance/reversal maneuver).
if (routeTrackIndex > 0) {
    RailwayTrack previousTrack = getRouteTrack(routeTrackIndex - 1);
    RailwaySwitch entry = getCommonSwitch(previousTrack, currentTrack);
    boolean reverse = entry != null && entry == commonSwitch;
    boolean forward = reverse ? !lastLegForward : lastLegForward;
    if (debugMovement) traceln("[LEG DIRECTION] index="+routeTrackIndex+" previousForward="+lastLegForward+" reversal="+reverse+" forward="+forward);
    return forward;
}
// Preserve the original initial direction selection.
return !commonSwitch.trackStarts(currentTrack) == train.getOrientation(true);
/*ALCODEEND*/}
 static void check(boolean b,String n){if(!b)throw new AssertionError(n);System.out.println("PASS "+n);}
 public static void main(String[] args){DirectionTests x=new DirectionTests(); Train t=new Train(); RailwaySwitch a=new RailwaySwitch(),b=new RailwaySwitch(),c=new RailwaySwitch(),d=new RailwaySwitch(); RailwayTrack p=new RailwayTrack(a,b),q=new RailwayTrack(b,c),r=new RailwayTrack(c,d),rev=new RailwayTrack(b,d); x.route=Arrays.asList(p,q,r); t.orientation=true; check(x.isTrainMovingForwardToNextTrack(t),"initial forward");t.orientation=false;check(!x.isTrainMovingForwardToNextTrack(t),"initial backward");x.routeTrackIndex=1;x.lastLegForward=false;t.orientation=true;check(!x.isTrainMovingForwardToNextTrack(t),"ordinary backward across short track (0043/0134/0113)");check(!x.isTrainMovingForwardToNextTrack(t),"0055/0054/0132 regression: retain backward despite front orientation");x.lastLegForward=true;t.orientation=false;check(x.isTrainMovingForwardToNextTrack(t),"ordinary forward across short track");x.route=Arrays.asList(p,q,rev);check(!x.isTrainMovingForwardToNextTrack(t),"forward clearance then reverse (0062/0063/0061)");x.lastLegForward=false;check(x.isTrainMovingForwardToNextTrack(t),"backward clearance then reverse (0033/0034/0035)");check(x.isTrainMovingForwardToNextTrack(t),"repeated condition evaluation is pure");}
}
