// Representative single-worker test runs. No changes to routing or service agents.
// Select clinker, coal, cement, or aggregate before running.
public String demoCommodity = "clinker";
public boolean demoForceStorageFull = false;
public int demoCars = 3; // plus one locomotive; short cuts for initial integration
public int demoLoads, demoUnloads, demoStorageVisits, demoOverflowWaits, demoDepartures;
public RailwayTrack demoAggregateTrack = null; // set explicitly after adding the aggregate marker
public double demoAggregateOffset = 0;
public static class Job implements java.io.Serializable {
    public String commodity;
    public int action; // 1 load, 2 unload, 4 storage, 5 interchange, 6 wait/retry
    public RailwayTrack track;
    public double offset; // movement destination
    public double serviceOffset;
    public int serviceSign;
    public int step;
    public double contactOffset; public boolean contactForward;
    public Train storagePartner;
    Job(String c) { commodity=c; }
}
// Pure decision policy, also exercised by the startup tests.
static String normalizeCommodity(String c) {
    c=c.trim().toLowerCase(java.util.Locale.ROOT);
    return c.equals("petcoke") || c.equals("coke") ? "coal" : c;
}
static int nextAction(String c,int step) {
    if(c.equals("clinker")) return step==0?1:step==1?2:step==2?4:5;
    return step==0?(c.equals("coal")?2:1):step==1?4:5;
}
static boolean storageFits(double length,double consist,boolean occupied,boolean forcedFull) {
    return !occupied && !forcedFull && length >= consist+20;
}
// Choose a direction with room for the approach and the entire service pass.
static int serviceDirection(double station,double length,double consist,double gap) {
    boolean plus=station>=gap && length-station>=consist;
    boolean minus=length-station>=gap && station>=consist;
    if(plus && minus) return length-station>=station?1:-1;
    return plus?1:minus?-1:0;
}
static void checkDemo(boolean b,String name) {
    if(!b) throw new IllegalStateException("FAIL "+name);
}
public void runJobTests() {
    checkDemo(normalizeCommodity("PetCoke").equals("coal"),"coal alias");
    checkDemo(nextAction("clinker",0)==1 && nextAction("clinker",1)==2 && nextAction("clinker",2)==4 && nextAction("clinker",3)==5,"clinker sequence");
    checkDemo(nextAction("coal",0)==2 && nextAction("coal",1)==4 && nextAction("coal",2)==5,"coal sequence");
    checkDemo(nextAction("cement",0)==1 && nextAction("aggregate",0)==1,"outbound load");
    checkDemo(storageFits(100,80,false,false),"exact fit");
    checkDemo(!storageFits(99,80,false,false),"short track");
    checkDemo(!storageFits(100,80,true,false),"occupied track");
    checkDemo(!storageFits(100,80,false,true),"full scenario");
    checkDemo(serviceDirection(364,501.587,56.4,10)==-1,"reverse approach");
    checkDemo(serviceDirection(100,500,56.4,10)==1,"forward approach");
    checkDemo(serviceDirection(50,100,80,10)==0,"insufficient service footprint");
    checkDemo(storageRoomFits(320.9,296.1,5),"shorter than double length");
    checkDemo(storageRoomFits(150+160,296.1,5),"continuous storage segments");
    checkDemo(!storageRoomFits(290,296.1,5),"insufficient interval");
    traceln("PASS: 14 job policy tests");
}
// Conservative allocation: reserve an entire empty track for this single worker.
void setDemoDestination(Job j,RailwayTrack track,double offset) {
    j.track=track; j.offset=offset;
    if(track!=null) traceln("[DEST SET] step="+j.step+" action="+j.action+" track="+track.getName()+" offset_m="+offset+" length_m="+track.length(METER)+" length_model="+track.length()+" equivalent_model="+(offset*track.length()/track.length(METER)));
    if(track==null || offset<0 || offset>track.length(METER)) throw new IllegalArgumentException("Invalid job destination");
}
// Prefer the original single-track service direction, then test connected geometry.
int connectedServiceDirection(Train t,RailwayTrack tr,double off,double gap){
 int preferred=serviceDirection(off,tr.length(METER),t.getLength(METER),gap);
 for(int sign:new int[]{preferred==0?1:preferred,preferred==0?-1:-preferred}){
  double approach=off-sign*gap;
  if(approach>=0 && approach<=tr.length(METER) && RailwayAStarProvider.servicePoint(t,tr,off,sign,t.getLength(METER))!=null)return sign;
 }
 return 0;
}
// Executed on entry to the one-second preparation delay, never in an upstream exit callback.
void prepareDemoJob(Train t) {
    if(runClinkerJobs){prepareClinkerJob(t);return;}
    if(t.currentJob==null) {
        t.currentJob=new Job(normalizeCommodity(demoCommodity));
        for(int i=0;i<t.size();i++) {
            RailCar car=t.myGetCar(i); car.isEngine=i==0;
            RailCargo.setCargo(car,t.currentJob.commodity,i>0 && t.currentJob.commodity.equals("coal")?118:0,118);
            if(i==0) RailCargo.setLocomotive(car);
        }
    }
    Job j=t.currentJob;
    j.action=nextAction(j.commodity,j.step);
    if(j.action==1) {
        if(j.commodity.equals("clinker")) setDemoDestination(j,loadClinkerPos1.getTrack(),loadClinkerPos1.getOffset(METER));
        else if(j.commodity.equals("cement")) setDemoDestination(j,loadCementPos.getTrack(),loadCementPos.getOffset(METER));
        else setDemoDestination(j,demoAggregateTrack,demoAggregateOffset);
    } else if(j.action==2) {
        if(j.commodity.equals("clinker")) setDemoDestination(j,unloadClinkerPos.getTrack(),unloadClinkerPos.getOffset(METER));
        else setDemoDestination(j,unloadCoalPos.getTrack(),unloadCoalPos.getOffset(METER));
    } else if(j.action==4) {
        StoragePlacement placement=findStorage(t);
        if(placement==null) { j.action=6; j.track=null; demoOverflowWaits++; traceln("STORAGE FULL: waiting and retrying"); return; }
        setDemoDestination(j,placement.track,placement.offset);
    } else setDemoDestination(j,osmRail0180,250);
    if(j.action==1 || j.action==2) {
        j.serviceOffset=j.offset;
        double len=j.track.length(METER), consist=t.getLength(METER), gap=10;
        j.serviceSign=connectedServiceDirection(t,j.track,j.serviceOffset,gap);
        // Prefer the direction already facing the station when feasible.
        for(boolean end : new boolean[]{true,false}) {
            if(t.getTrack(end)!=j.track) continue;
            int sign=t.getOrientation(end)==end?1:-1;
            double approach=j.serviceOffset-sign*gap;
            if(approach>=0 && approach<=len && j.serviceOffset+sign*consist>=0 && j.serviceOffset+sign*consist<=len
                && sign*(approach-t.getOffset(end,METER))>0.05) { j.serviceSign=sign; break; }
        }
        checkDemo(j.serviceSign!=0,"service footprint on "+j.track.getName());
        j.offset=j.serviceOffset-j.serviceSign*gap;
    }
    traceln("[JOB READY] train="+t.id+" step="+j.step+" front="+t.getTrack(true).getName()+" front_m="+t.getOffset(true,METER)+" rear="+t.getTrack(false).getName()+" rear_m="+t.getOffset(false,METER)+" service_m="+j.serviceOffset+" service_sign="+j.serviceSign);
    traceln("JOB "+j.commodity+" action="+j.action+" track="+j.track.getName()+" offset(m)="+j.offset);
}
// Called after a separate delay following the movement block. Resolve the actual leading end.
void configureDemoService(Train t) {
    Job j=t.currentJob;
    if(j.action!=1 && j.action!=2) return;
    // Select the end facing the service point, not merely the end that reached the approach.
    boolean forward=false, found=false;
    for(boolean end : new boolean[]{true,false}) {
        if(t.getTrack(end)!=j.track) continue;
        int sign=t.getOrientation(end)==end?1:-1;
        double distance=sign*(j.serviceOffset-t.getOffset(end,METER));
        double finish=j.serviceOffset+sign*t.getLength(METER);
        if(distance>0.05 && RailwayAStarProvider.servicePoint(t,j.track,j.serviceOffset,sign,t.getLength(METER))!=null) {
            forward=end; found=true; break;
        }
    }
    checkDemo(found,"service point must be ahead of a train end on "+j.track.getName());
    TrainLoadUnload block=j.action==1?loadAtTarget:unloadAtTarget;
    block.set_track(j.track); block.set_offset(j.serviceOffset); block.set_forward(forward);
    traceln("PASS native approach: movement="+j.offset+" service="+j.serviceOffset+" forward="+forward);
    block.set_commodity(j.commodity); block.set_isLoading(j.action==1); block.set_constantSpeed(false);
    block.set_transferRateTph(1400);
}
void completeDemoService(Train t,boolean loading) {
    Job j=t.currentJob;
    for(int i=0;i<t.size();i++) {
        if(t.myGetCar(i).isEngine) continue;
        RailCargo.State s=t.myGetCar(i).cargo;
        checkDemo(Math.abs(s.amount-(loading?s.capacity:0))<0.001,"actual cargo transfer");
    }
    if(loading) demoLoads++; else demoUnloads++;
    if(runClinkerJobs){checkDemo(loading==(taskLoading && !recordingUnloadPending) && t.size()==selectedCars+1,"task service size");jobLog("JOB PHASE COMPLETE","loading="+loading+" "+jobPosition(t));if(recordingRoundTrip && loading){recordingUnloadPending=true;jobPhase=4;jobLog("SCENARIO DECISION","loaded clinker now eligible for river unloading");}else {recordingUnloadPending=false;jobPhase=5;}return;}
    j.step++; traceln("PASS native cargo service: "+j.commodity+" loading="+loading);
}
void completeDemoStage(Train t) {
    if(runClinkerJobs)return;
    if(t.currentJob.action==4) {
        checkDemo(t.getAllOccupiedTracks().contains(t.currentJob.track),"consist fits storage track");
        demoStorageVisits++; t.currentJob.step++; traceln("PASS native storage hold"); }
    // Action 6 intentionally does not advance the job.
}
void startDemo() {
    runJobTests();
    demoCommodity=normalizeCommodity(demoCommodity);
    if(!Arrays.asList("clinker","coal","cement","aggregate").contains(demoCommodity)) throw new IllegalArgumentException("Unknown commodity");
    if(demoCommodity.equals("aggregate") && demoAggregateTrack==null) { traceln("Aggregate test disabled: no aggregate-specific stopline in supplied model"); return; }
    if(demoCars<1 || demoCars>3) throw new IllegalArgumentException("Initial tests use 1-3 cars plus locomotive");
    workerTrains.inject();
}

// Presentation-only layout. Coordinates are in Main model units.
public double trainOverlayZoomThreshold = 300;
public double trainOverlaySizeMultiplier = 0.85;
private int nextOverlayId=1;
private final Set<RailCar> overlayPrevious = Collections.newSetFromMap(new java.util.IdentityHashMap<RailCar, Boolean>());
private RailCar selectedOverlay;
private final java.util.Map<Train,Boolean> overlayDirection = new java.util.WeakHashMap<Train,Boolean>();
boolean overlayLeadingForward(Train t) {
    TrainAutoMove m=moveToCoupleDecoupleLoadUnloadOrStaging;
    Object b=t.currentBlock();
    if(b==m.trainMoveForward) overlayDirection.put(t,true);
    else if(b==m.trainMoveBackward) overlayDirection.put(t,false);
    else if(loadAtTarget.getActiveTrain()==t) overlayDirection.put(t,loadAtTarget.overlayServiceForward());
    else if(unloadAtTarget.getActiveTrain()==t) overlayDirection.put(t,unloadAtTarget.overlayServiceForward());
    return !Boolean.FALSE.equals(overlayDirection.get(t));
}
public void selectTrainOverlay(RailCar car) {
    selectedOverlay = selectedOverlay==car ? null : car;
    refreshTrainOverlays();
}
public void refreshTrainOverlays() {
    refreshTimingModeButton();
    double zoom=getExperimentHost().getZoom();
    Set<RailCar> next=Collections.newSetFromMap(new java.util.IdentityHashMap<RailCar, Boolean>());
    if(Double.isFinite(zoom) && zoom>0 && zoom<trainOverlayZoomThreshold) {
        Set<Train> seen=Collections.newSetFromMap(new java.util.IdentityHashMap<Train, Boolean>());
        ArrayList<Train> list=new ArrayList<Train>();
        for(RailwayTrack track:railwayNetwork.getTracks()) for(Object item:track.getTrains()) {
            if(!(item instanceof Train)) continue;
            Train tr=(Train)item;
            if(tr.size()==0 || !seen.add(tr)) continue;
            if(tr.overlayId==0) tr.overlayId=nextOverlayId++;
            list.add(tr);
        }
        list.sort((x,y)-> { int c=Integer.compare(overlayPriority(y),overlayPriority(x)); return c!=0?c:Integer.compare(x.overlayId,y.overlayId); });
        ArrayList<java.awt.geom.Rectangle2D.Double> used=new ArrayList<>();
        double unit=trainOverlaySizeMultiplier/Math.max(zoom,0.001);
        for(Train tr:list) {
            boolean powered=overlayPriority(tr)>0;
            boolean leadingForward=!powered || overlayLeadingForward(tr);
            RailCar car=tr.myGetCar(leadingForward?0:tr.size()-1);
            boolean expanded=powered || car==selectedOverlay;
            double w=expanded?248:86, h=expanded?58:20;
            RailwayTrack track=tr.getTrack(leadingForward);
            if(track==null) continue;
            double off=tr.getOffset(leadingForward,METER)*track.length()/track.length(METER);
            Position p=track.getPositionAtOffset(Math.max(0,Math.min(track.length(),off)),new Position());
            // Conservative padding also covers the first car's center vs front offset.
            double pad=12*unit+4.0;
            double[] chosen;
            if(powered) {
                chosen=chooseOverlaySlot(p.getX(),p.getY(),w,h,unit,pad,used);
            } else {
                // Parked labels never relocate. Suppress their box if it would cover a higher priority label.
                chosen=new double[]{14,-10};
                java.awt.geom.Rectangle2D.Double rect=new java.awt.geom.Rectangle2D.Double(p.getX()+chosen[0]*unit-pad,p.getY()+chosen[1]*unit-pad,w*unit+2*pad,h*unit+2*pad);
                for(java.awt.geom.Rectangle2D.Double other:used) if(other.intersects(rect)){chosen=null;break;}
                if(chosen!=null) used.add(rect);
            }
            car.refreshTrainOverlay(tr,zoom,trainOverlaySizeMultiplier,expanded?timingLabel(tr):"",expanded,chosen);
            next.add(car);
        }
    }
    for(RailCar car:overlayPrevious) if(!next.contains(car)) car.hideTrainOverlay();
    overlayPrevious.clear(); overlayPrevious.addAll(next);
    if(selectedOverlay!=null && !next.contains(selectedOverlay)) selectedOverlay=null;
}
int overlayPriority(Train tr) {
    for(int i=0;i<tr.size();i++) if(tr.myGetCar(i).isEngine) return tr.myGetCar(0)==selectedOverlay?3:2;
    return 0;
}
// Candidate offsets are in local label units; no slot means marker only.
static double[] chooseOverlaySlot(double x,double y,double w,double h,double unit,double pad,ArrayList<java.awt.geom.Rectangle2D.Double> used) {
    for(int ring=0;ring<4;ring++) {
        double d=14+ring*32;
        double[][] options={{d,-h/2},{-w-d,-h/2},{-w/2,-h-d},{-w/2,d},{d,-h-d},{d,d},{-w-d,-h-d},{-w-d,d}};
        for(double[] q:options) {
            java.awt.geom.Rectangle2D.Double rect=new java.awt.geom.Rectangle2D.Double(x+q[0]*unit-pad,y+q[1]*unit-pad,w*unit+2*pad,h*unit+2*pad);
            boolean free=true;
            for(java.awt.geom.Rectangle2D.Double other:used) if(other.intersects(rect)) {free=false;break;}
            if(free) {used.add(rect);return q;}
        }
    }
    return null;
}

// Read-only estimates; never modify route or service state.
public int timingMode=0;
public double timingCruiseMps=6.0;
private Train timingTrain;
private String timingPhase="";
private double timingStarted;
public void cycleTimingMode() { timingMode=(timingMode+1)%3; refreshTrainOverlays(); }
void refreshTimingModeButton() {
    timingModeText.setText("Timing: "+new String[]{"Remaining","Total","Completion"}[timingMode]);
}
String timingLabel(Train t) {
    TrainAutoMove m=moveToCoupleDecoupleLoadUnloadOrStaging;
    Object b=t.currentBlock();
    String phase=""; double remaining=Double.NaN, elapsed=0;
    if(loadAtTarget.getActiveTrain()==t) { phase="Loading"; remaining=loadAtTarget.estimateRemainingSeconds(); elapsed=loadAtTarget.estimateElapsedSeconds(); }
    else if(unloadAtTarget.getActiveTrain()==t) { phase="Unloading"; remaining=unloadAtTarget.estimateRemainingSeconds(); elapsed=unloadAtTarget.estimateElapsedSeconds(); }
    else if(b==m.trainMoveForward || b==m.trainMoveBackward  || b==m.plainTransfer || b==m.isForward || b==m.atDestination || b==m.isTargetTrackChanged) {
        phase="Travel"; remaining=estimateRouteSeconds(t,m);
        if(timingTrain!=t || !phase.equals(timingPhase)) timingStarted=time(SECOND);
        elapsed=time(SECOND)-timingStarted;
    }
    if(phase.isEmpty()) { if(timingTrain==t) { timingTrain=null; timingPhase=""; } return ""; }
    timingTrain=t; timingPhase=phase;
    if(!Double.isFinite(remaining)) return phase+": estimating...";
    remaining=Math.max(0,remaining);
    if(timingMode==2) return phase+" end: ~"+new java.text.SimpleDateFormat("MMM d HH:mm").format(new java.util.Date(date().getTime()+Math.round(remaining/60)*60000L));
    return phase+(timingMode==0?" left: ~":" total: ~")+Math.round((remaining+(timingMode==1?elapsed:0))/60)+" min";
}
double estimateRouteSeconds(Train t,TrainAutoMove m) {
    if(m.targetTrack==null || timingCruiseMps<=0) return Double.NaN;
    boolean forward=t.currentBlock()!=m.trainMoveBackward;
    RailwayTrack here=t.getTrack(forward);
    double pos=t.getOffset(forward,METER);
    if(m.sameTrackTarget && here==m.targetTrack) return Math.abs(m.targetOffset-pos)/timingCruiseMps;
    if(m.currentRoute==null) return Double.NaN;
    List<Object> vertices=m.currentRoute.getVertices();
    if(vertices==null || vertices.isEmpty()) return Double.NaN;
    int i=Math.max(0,m.routeTrackIndex);
    while(i<vertices.size() && vertices.get(i)!=here) i++;
    if(i>=vertices.size()) return Double.NaN;
    double distance=0;
    for(;i<vertices.size()-1;i++) {
        RailwayTrack a=(RailwayTrack)vertices.get(i), next=(RailwayTrack)vertices.get(i+1);
        RailwaySwitch sw=m.getCommonSwitch(a,next);
        if(sw==null) return Double.NaN;
        double exit=sw.trackStarts(a)?0:a.length(METER);
        distance+=Math.abs(exit-pos);
        pos=sw.trackStarts(next)?0:next.length(METER);
    }
    distance+=Math.abs(m.targetOffset-pos);
    return distance/timingCruiseMps;
}

// Startup-only inventory test. One injection at a time, acknowledged by the holding block.
int startupIndex=0;
boolean startupPending=false;
int startupCarsCreated=0;
String[] startupNames={"aloneCoal19_B","aloneCement100_F","aloneCement14_F","aloneCement13_F","aloneCement9_B","aloneCement19_B","aloneCement12_F_2","aloneCement11_F","aloneCement12_F","aloneCement22_B","aloneCement16_B","aloneCement58_B"};
int[] startupCounts={19,100,14,13,9,19,12,11,12,22,16,58};
boolean[] startupForward={false,true,true,true,false,false,true,true,true,false,false,false};
String[] startupCommodity={"coal","clinker","cement","cement","cement","cement","cement","cement","cement","cement","cement","cement"};
boolean[] startupLoaded={false,false,false,true,false,false,false,false,false,true,false,true};
RailwayTrack[] startupTracks;
double[] startupOffsets;
void initStartupInventory(){
 configureRecordingScenario();
 runJobTests();
 startupTracks=new RailwayTrack[]{aloneCoal19_B.getTrack(),aloneCement100_F.getTrack(),aloneCement14_F.getTrack(),aloneCement13_F.getTrack(),aloneCement9_B.getTrack(),aloneCement19_B.getTrack(),aloneCement12_F_2.getTrack(),aloneCement11_F.getTrack(),aloneCement12_F.getTrack(),aloneCement22_B.getTrack(),aloneCement16_B.getTrack(),aloneCement58_B.getTrack()};
 startupOffsets=new double[]{aloneCoal19_B.getOffset(METER),aloneCement100_F.getOffset(METER),aloneCement14_F.getOffset(METER),aloneCement13_F.getOffset(METER),aloneCement9_B.getOffset(METER),aloneCement19_B.getOffset(METER),aloneCement12_F_2.getOffset(METER),aloneCement11_F.getOffset(METER),aloneCement12_F.getOffset(METER),aloneCement22_B.getOffset(METER),aloneCement16_B.getOffset(METER),aloneCement58_B.getOffset(METER)};
 traceln("[STARTUP] inventory initialized: "+startupNames.length+" consists");
}
// Assemble one intended consist at a time. All source footprints are single-track.
Train startupAnchor;
boolean startupIsAnchor, startupReleaseIssued;
RailwayTrack startupSpawnTrack;
double startupSpawnOffset;
boolean startupSpawnForward;
int startupSpawnCount, startupExpected;
double startupPendingSince;
final double startupCarLength=14.1, startupGap=0.10;
RailwayTrack startupCoupleTrack;
double startupCoupleOffset;
// Explicit continuations for the two positions whose consists exceed their anchor track.
RailwayTrack[] startupPath(int i) {
 if(i==3) return new RailwayTrack[]{startupTracks[i],osmRail0096,osmRail0100};
 if(i==11) return new RailwayTrack[]{startupTracks[i],osmRail0141,osmRail0129,osmRail0126};
 return new RailwayTrack[]{startupTracks[i]};
}
int startupFit(double available) { return Math.max(0,(int)Math.floor((available+1e-7)/startupCarLength)); }
void startupPlan() {
 int i=startupIndex;
 startupIsAnchor=startupAnchor==null;
 int remaining=startupCounts[i]-(startupIsAnchor?0:startupAnchor.size());
 RailwayTrack[] path=startupPath(i);
 RailwayTrack track=startupIsAnchor?path[0]:startupAnchor.getTrack(false);
 double offset=startupIsAnchor?startupOffsets[i]:startupAnchor.getOffset(false,METER);
 boolean forward=startupForward[i];
 int index=0;
 while(index<path.length && path[index]!=track) index++;
 checkDemo(index<path.length,"startup rear outside planned path: "+startupNames[i]);
 if(index>0) {
   RailwaySwitch entry=moveToAnchor.getCommonSwitch(path[index-1],track);
   checkDemo(entry!=null,"startup path connectivity");
   forward=!entry.trackStarts(track);
 }
 if(!startupIsAnchor) { startupCoupleTrack=track; startupCoupleOffset=offset; }
 while(true) {
   double len=track.length(METER);
   double spawn=offset+(startupIsAnchor?0:(forward?-startupGap:startupGap));
   double room=forward?spawn:len-spawn;
   int count=Math.min(remaining,startupFit(room));
   if(count>0 && spawn>=0 && spawn<=len) {
     // Only the anchor may already occupy this track; never spawn into another consist.
     for(Object other:track.getTrains()) checkDemo(other==startupAnchor,"startup occupied track "+track.getName());
     startupSpawnTrack=track; startupSpawnOffset=spawn; startupSpawnForward=forward; startupSpawnCount=count;
     startupExpected=startupCounts[i]-remaining+count;
     return;
   }
   checkDemo(!startupIsAnchor,"anchor cannot fit one car at "+startupNames[i]);
   checkDemo(index+1<path.length,"insufficient startup path for "+startupNames[i]);
   RailwayTrack next=path[++index]; RailwaySwitch sw=moveToAnchor.getCommonSwitch(track,next);
   checkDemo(sw!=null && !RailwayAStarProvider.angleAtSwitchIsAcute(sw,track,next),"invalid startup continuation");
   checkDemo(sw==(forward?track.getStartSwitch():track.getEndSwitch()),"startup continuation on wrong end");
   track=next; forward=!sw.trackStarts(track); offset=forward?track.length(METER):0;
 }
}
void startupInventoryTick(){
 if(startupTracks==null)return;
 if(startupIndex>=startupCounts.length){clinkerTick();return;}
 if(startupPending) {
   if(time(SECOND)-startupPendingSince>3600) throw new IllegalStateException("Startup assembly timeout: "+startupNames[startupIndex]);
   if(startupReleaseIssued) {
     startupReleaseIssued=false;
     startupInject();
   }
   return;
 }
 startupPlan(); startupPending=true; startupPendingSince=time(SECOND);
 if(startupIsAnchor) startupInject();
 else {
   startupReleaseIssued=true;
   unpoweredRailCarWait.stopDelay(startupAnchor);
 }
}
void startupInject(){
 traceln("[STARTUP REQUEST] "+startupNames[startupIndex]+" anchor="+startupIsAnchor+" cars="+startupSpawnCount+" track="+startupSpawnTrack.getName()+" offset_m="+startupSpawnOffset+" forward="+startupSpawnForward);
 allRailCarsStartupSource.inject();
}
void startupPrepareString(Train t){
 checkDemo(startupPending && t.size()==startupSpawnCount,"startup source count");
 for(int k=0;k<t.size();k++) { RailCargo.setCargo(t.myGetCar(k),startupCommodity[startupIndex],startupLoaded[startupIndex]?118:0,118); }
 startupCarsCreated+=t.size();
 traceln("[STARTUP CARGO] "+startupNames[startupIndex]+" cars="+t.size()+" amount="+t.myGetCar(0).cargo.amount);
 if(!startupIsAnchor){
   t.currentJob=new Job(startupCommodity[startupIndex]);
   t.currentJob.track=startupCoupleTrack; t.currentJob.offset=startupCoupleOffset;
   traceln("[STARTUP MOVE] target="+startupCoupleTrack.getName()+" offset_m="+startupCoupleOffset);
 }
}
void startupArrived(Train t){
 if(startupIndex>=startupCounts.length){jobParked(t);return;}
 checkDemo(startupPending && startupIndex<startupCounts.length,"unexpected startup consist");
 int i=startupIndex;
 checkDemo(t.size()==startupExpected,"assembled count "+startupNames[i]+" expected="+startupExpected+" actual="+t.size());
 checkDemo(t.getTrack(true)==startupTracks[i] && Math.abs(t.getOffset(true,METER)-startupOffsets[i])<0.05,"anchor position preserved "+startupNames[i]);
 for(int k=0;k<t.size();k++) {
   RailCargo.State cargo=t.myGetCar(k).cargo;
   checkDemo(Math.abs(cargo.amount-(startupLoaded[i]?118:0))<0.001,"startup cargo state "+startupNames[i]+" car="+k+" actual="+cargo.amount+" expected="+(startupLoaded[i]?118:0));
 }
 startupAnchor=t; startupPending=false;
 traceln("[STARTUP PARKED] "+startupNames[i]+" cars="+t.size()+" / "+startupCounts[i]);
 if(t.size()==startupCounts[i]) {
   startupCompleted.add(t); startupIndex++; startupAnchor=null;
   if(startupIndex==startupCounts.length){checkDemo(startupCarsCreated==Arrays.stream(startupCounts).sum(),"startup total");traceln("PASS startup: "+startupCarsCreated+" cars in "+startupCounts.length+" consists");}
 }
}

// Startup regression and five sequential native clinker jobs.
// Select before running; restart the experiment between recordings.
public String recordingScenario="TWO_WORKERS";
public int recordingWorkers=2;
public boolean alternateClinkerLoaders=true;
int nextClinkerLoader=0;
public double workerSpawnSpacingM=50;
public boolean pauseAtScenarioEnd=true;
final List<Train> recordingIdleWorkers=new ArrayList<>();
int recordingSpawned=0, recordingNextWorker=0;
boolean recordingFinished=false;
void finishRecording(String reason){
 if(recordingFinished)return;
 recordingFinished=true;
 traceln("[SCENARIO COMPLETE] "+recordingScenario+" "+reason);
 if(pauseAtScenarioEnd)pauseSimulation();
}
void recordingWorkerIdle(Train t){
 if(!t.myGetCar(0).isEngine){checkDemo(t.size()==1,"worker source size");t.myGetCar(0).isEngine=true;RailCargo.setLocomotive(t.myGetCar(0));}
 if(!recordingIdleWorkers.contains(t))recordingIdleWorkers.add(t);
 traceln("[WORKER IDLE] "+jobPosition(t));
}
boolean recordingMulti(){return recordingScenario.equalsIgnoreCase("TWO_WORKERS");}
double recordingSpawnOffset(){return 200+recordingSpawned*workerSpawnSpacingM;}
void recordingSpawnWorker(){
 double off=recordingSpawnOffset();
 checkDemo(off>=14.1 && off<=osmRail0180.length(METER),"worker spawn footprint");
 for(Agent a:osmRail0180.getTrains())if(a instanceof Train){Train t=(Train)a;double lo=Math.min(t.getOffset(true,METER),t.getOffset(false,METER)),hi=Math.max(t.getOffset(true,METER),t.getOffset(false,METER));checkDemo(off+14.1<lo || off-14.1>hi,"worker spawn occupied");}
 recordingWorkerSource.inject(); recordingSpawned++;
}

public int recordingCutMax=20;
public int recordingCarLimit=20;
boolean recordingRoundTrip=false;
boolean recordingUnloadPending=false;
void configureRecordingScenario(){
 switch(recordingScenario.trim().toUpperCase(java.util.Locale.ROOT)){
 case "CLINKER_REGRESSION": break;
 case "TWO_WORKERS": maxTaskCars=0; break;
 case "INVENTORY": runClinkerJobs=false; break;
 case "CLINKER_ROUND_TRIP": taskCommodity="clinker"; taskLoading=true; recordingRoundTrip=true; maxTaskCars=recordingCarLimit; maxLoadCars=recordingCutMax; break;
 case "CEMENT_LOADING": taskCommodity="cement"; taskLoading=true; maxTaskCars=recordingCarLimit; maxLoadCars=recordingCutMax; break;
 case "STORAGE_WAIT": taskCommodity="clinker"; taskLoading=true; maxTaskCars=recordingCarLimit; maxLoadCars=recordingCutMax; demoForceStorageFull=true; break;
 default: throw new IllegalArgumentException("Unknown recording scenario: "+recordingScenario);
 }
 traceln("[SCENARIO START] "+recordingScenario+" maxCars="+maxTaskCars+" maxLoad="+maxLoadCars);
}
public boolean runClinkerJobs=true;
// Scenario configuration, not execution assumptions. Zero maximum means no limit.
public String taskCommodity="clinker";
public boolean taskLoading=true;
public int maxLoadCars=20, maxUnloadCars=20;
public int maxTaskCars=0; // zero: process all matching startup inventory
int selectedCars, taskTotalCars, taskProcessedCars, taskJobCount;
int taskCutSize(int available,int remaining,int maximum){
 return Math.min(Math.min(available,remaining),maximum>0?maximum:Integer.MAX_VALUE);
}
boolean taskMatches(Train t){
 if(t==null || t.size()==0)return false;
 for(int i=0;i<t.size();i++){
  RailCar c=t.myGetCar(i); RailCargo.State cargo=c.cargo;
  if(c.isEngine || !normalizeCommodity(cargo.intendedCommodity).equals(normalizeCommodity(taskCommodity)))return false;
  if(taskLoading ? cargo.amount>0.001 : cargo.amount<0.001)return false;
 }
 return true;
}
Train nextTaskSource(){
 for(Train t:taskSources)if(taskMatches(t) && t.currentBlock()==unpoweredRailCarWait)return t;
 return null;
}

final List<Train> startupCompleted=new ArrayList<>();
final List<Train> taskSources=new ArrayList<>();
final ArrayDeque<Integer> clinkerJobs=new ArrayDeque<>();
final List<Train> clinkerParked=new ArrayList<>();
Train clinkerRemainder, clinkerCut, clinkerWorker;
RailCar splitFirst;
int jobPhase=0, splitExpected, splitReceived, clinkerDone, clinkerPicked;
boolean jobsInitialized=false, workerInjected=false;
double jobProgressAt;
public double jobStallSeconds=14400;
private Train progressTrain;
private RailwayTrack progressFront, progressRear;
private double progressFrontM, progressRearM, progressCargo;
private int progressPhase=-1, progressSize=-1;
void observeClinkerProgress(){
 Train t=clinkerWorker;
 boolean changed=progressPhase!=jobPhase || progressTrain!=t;
 if(t!=null && t.size()>0){
  RailwayTrack f=t.getTrack(true), r=t.getTrack(false);
  double fm=t.getOffset(true,METER), rm=t.getOffset(false,METER), cargo=0;
  for(int i=0;i<t.size();i++) cargo+=t.myGetCar(i).cargo.amount;
  changed |= f!=progressFront || r!=progressRear || t.size()!=progressSize || Math.abs(fm-progressFrontM)>=0.05 || Math.abs(rm-progressRearM)>=0.05 || Math.abs(cargo-progressCargo)>=0.001;
  if(changed){progressFront=f;progressRear=r;progressFrontM=fm;progressRearM=rm;progressCargo=cargo;progressSize=t.size();}
 }
 if(changed){jobProgressAt=time(SECOND);progressPhase=jobPhase;progressTrain=t;}
}
void validateStartupInventory(){
 checkDemo(startupCompleted.size()==startupCounts.length && startupCarsCreated==Arrays.stream(startupCounts).sum(),"startup regression counts");
 Set<RailCar> unique=Collections.newSetFromMap(new java.util.IdentityHashMap<RailCar,Boolean>());
 for(int i=0;i<startupCounts.length;i++){
  Train t=startupCompleted.get(i);
  checkDemo(t.size()==startupCounts[i] && t.getTrack(true)==startupTracks[i] && Math.abs(t.getOffset(true,METER)-startupOffsets[i])<0.05,"startup regression anchor "+startupNames[i]);
  for(int k=0;k<t.size();k++){RailCar c=t.myGetCar(k);checkDemo(unique.add(c) && !c.isEngine && Math.abs(c.cargo.amount-(startupLoaded[i]?118:0))<0.001,"startup regression cargo "+startupNames[i]);}
 }
 checkDemo(unique.size()==Arrays.stream(startupCounts).sum(),"startup unique cars");
 traceln("PASS startup regression: "+startupCounts.length+" anchors, "+unique.size()+" unique cars, cargo states");
}
private double debugJobStart;
private boolean waitingForStorage=false;
String jobPosition(Train t){
 if(t==null || t.size()==0)return "none";
 int locos=0, loaded=0, empty=0; double cargo=0;
 for(int i=0;i<t.size();i++){RailCar c=t.myGetCar(i);if(c.isEngine)locos++;else {if(c.cargo.amount>0.001)loaded++;else empty++;cargo+=c.cargo.amount;}}
 return "T"+t.overlayId+" object="+System.identityHashCode(t)+" front="+t.getTrack(true).getName()+":"+t.getOffset(true,METER)+" rear="+t.getTrack(false).getName()+":"+t.getOffset(false,METER)+" orientations="+t.getOrientation(true)+"/"+t.getOrientation(false)+" locos="+locos+" loaded="+loaded+" empty="+empty+" cargo="+cargo;
}
void jobLog(String event,String details){traceln("["+event+"] time_s="+time(SECOND)+" job="+(clinkerJobs.isEmpty()?"none":clinkerJobs.peek())+" phase="+jobPhase+" completed="+clinkerDone+" pending="+clinkerJobs+" "+details);}
void clinkerTick(){
 if(!jobsInitialized){validateStartupInventory();jobsInitialized=true;if(!runClinkerJobs)return;taskSources.addAll(startupCompleted);for(Train source:taskSources)if(taskMatches(source))taskTotalCars+=source.size();
 if(maxTaskCars>0)taskTotalCars=Math.min(taskTotalCars,maxTaskCars);
 jobProgressAt=time(SECOND);traceln("[TASK] commodity="+taskCommodity+" loading="+taskLoading+" cars="+taskTotalCars);}
 if(!runClinkerJobs){if(recordingScenario.equalsIgnoreCase("INVENTORY"))finishRecording("inventory ready");return;}
 if(taskProcessedCars>=taskTotalCars){if(clinkerWorker==null || clinkerWorker.currentBlock()==workerIdle)finishRecording("all requested cars processed");return;}
 if(recordingMulti() && recordingSpawned<recordingWorkers){
  if(recordingIdleWorkers.size()==recordingSpawned)recordingSpawnWorker();
  return;
 }
 observeClinkerProgress();
 if(!waitingForStorage && time(SECOND)-jobProgressAt>jobStallSeconds)throw new IllegalStateException("Clinker job stalled phase="+jobPhase+" completed="+clinkerDone);
 if(jobPhase==0){
  if(recordingMulti() && !recordingIdleWorkers.isEmpty()){
   if(clinkerWorker!=null && clinkerWorker.currentBlock()!=workerIdle)return;
   clinkerWorker=recordingIdleWorkers.get(recordingNextWorker % recordingIdleWorkers.size());
   workerInjected=true;
  }
  if(workerInjected && (clinkerWorker==null || clinkerWorker.currentBlock()!=workerIdle))return;
  if(clinkerRemainder==null){clinkerRemainder=nextTaskSource();if(clinkerRemainder!=null)taskSources.remove(clinkerRemainder);}
  if(clinkerRemainder==null)return;
  selectedCars=taskCutSize(clinkerRemainder.size(),taskTotalCars-taskProcessedCars,taskLoading?maxLoadCars:maxUnloadCars);
  if(selectedCars<=0)return;
  if(clinkerRemainder.currentBlock()!=unpoweredRailCarWait)return;
  clinkerJobs.add(++taskJobCount);jobLog("JOB QUEUED","commodity="+taskCommodity+" cars="+selectedCars);
  if(clinkerRemainder.size()==selectedCars){clinkerCut=clinkerRemainder;clinkerRemainder=null;jobPhase=2;}
  else {splitExpected=clinkerRemainder.size()-selectedCars;splitReceived=0;splitFirst=clinkerRemainder.myGetCar(0);jobPhase=1;unpoweredRailCarWait.stopDelay(clinkerRemainder);}
  jobProgressAt=time(SECOND);
 }
 if(jobPhase==2){
  // Do not dispatch until the previous drop has actually reached the idle block.
  if(workerInjected && (clinkerWorker==null || clinkerWorker.currentBlock()!=workerIdle))return;
  if(clinkerCut==null || clinkerCut.currentBlock()!=unpoweredRailCarWait)return;
  if(recordingMulti()){
   Train chosen=null;
   RailwayTrack pickupTrack=clinkerCut.getTrack(true);
   double pickupOffset=clinkerCut.getOffset(true,METER)+(clinkerCut.getOrientation(true)?5:-5);
   if(pickupOffset>=0 && pickupOffset<=pickupTrack.length(METER)){
    for(int k=0;k<recordingIdleWorkers.size();k++){
     Train candidate=recordingIdleWorkers.get((recordingNextWorker+k)%recordingIdleWorkers.size());
     if(candidate.currentBlock()!=workerIdle)continue;
     com.anylogic.engine.routing.astar.GraphRoute route=new AStarIsBorn().computeAndTraceTrackRoute(candidate.getRailYard(),candidate,pickupTrack,pickupOffset);
     if(route!=null && route.getVertices()!=null && !route.getVertices().isEmpty()){chosen=candidate;break;}
     jobLog("WORKER REJECT","pickup unreachable "+jobPosition(candidate));
    }
   }
   if(chosen==null){waitingForStorage=true;jobLog("JOB WAIT","no reachable worker for pickup");return;}
   waitingForStorage=false;clinkerWorker=chosen;
  }
  jobLog("JOB DISPATCH", "worker ready; cut="+jobPosition(clinkerCut));
  jobPhase=3;jobProgressAt=time(SECOND);
  if(!workerInjected){workerInjected=true;workerTrains.inject();}
  else {if(recordingMulti()){recordingNextWorker++;traceln("[WORKER ASSIGNED] "+jobPosition(clinkerWorker));}workerIdle.stopDelay(clinkerWorker);}
 }
}
void jobParked(Train t){
 if(jobPhase==1){
  boolean cut=false;for(int i=0;i<t.size();i++)if(t.myGetCar(i)==splitFirst)cut=true;
  checkDemo(t.size()==(cut?selectedCars:splitExpected),"native split size");
  if(cut)clinkerCut=t;else clinkerRemainder=t;
  jobLog("JOB SPLIT", "cut="+cut+" "+jobPosition(t));
  if(++splitReceived==2){jobPhase=2;traceln("PASS native split: "+selectedCars+" + "+splitExpected);}
 }else if(jobPhase==6){
  checkDemo(t.size()==expectedParkedCars,"loaded drop size");
  for(int i=0;i<t.size();i++){RailCar c=t.myGetCar(i);checkDemo(!c.isEngine && Math.abs(c.cargo.amount-(taskLoading && !recordingRoundTrip?c.cargo.capacity:0))<0.001,"loaded drop cargo");}
  clinkerParked.add(t);lastParked=t;parkedReady=true;jobLog("JOB PARKED",jobPosition(t));finishClinkerDrop();
 }else throw new IllegalStateException("Unexpected parked train phase="+jobPhase);
}
boolean dropWorkerReady=false;
Train consolidationPartner;
Job consolidationJob;
int expectedParkedCars;
Train lastParked;
boolean parkedReady=false;
void finishClinkerDrop(){
 if(!dropWorkerReady || !parkedReady)return;
 jobLog("JOB COMPLETE","elapsed_s="+(time(SECOND)-debugJobStart)+" worker="+jobPosition(clinkerWorker)+" parked="+jobPosition(lastParked));
 dropWorkerReady=false;parkedReady=false;consolidationPartner=null;consolidationJob=null;clinkerDone++;clinkerJobs.remove();jobProgressAt=time(SECOND);jobPhase=0;
 taskProcessedCars+=selectedCars;
 traceln("PASS task job "+clinkerDone+"; processed="+taskProcessedCars+" / "+taskTotalCars);
 if(taskProcessedCars==taskTotalCars){checkDemo(clinkerPicked==clinkerDone && (taskLoading?demoLoads:demoUnloads)==clinkerDone && (!recordingRoundTrip || demoUnloads==clinkerDone) && clinkerJobs.isEmpty(),"task job totals");traceln("PASS task complete: "+taskProcessedCars+" cars");traceln("[SCENARIO READY TO PAUSE] "+recordingScenario);}
}
// Check route feasibility before entering the shared movement block.
boolean serviceReachable(Train t,RailwayTrack tr,double off,int sign){
 if(sign==0)return false;
 double approach=off-sign*10;
 if(approach<0 || approach>tr.length(METER))return false;
 if(t.getTrack(true)==tr || t.getTrack(false)==tr)return true;
 com.anylogic.engine.routing.astar.GraphRoute r=new AStarIsBorn().computeAndTraceTrackRoute(t.getRailYard(),t,tr,approach);
 return r!=null && r.getVertices()!=null && !r.getVertices().isEmpty();
}
void prepareClinkerJob(Train t){
 if(clinkerWorker==null){clinkerWorker=t;checkDemo(t.size()==1,"worker source");t.myGetCar(0).isEngine=true;RailCargo.setLocomotive(t.myGetCar(0));}
 Job j=new Job(normalizeCommodity(taskCommodity));t.currentJob=j;
 jobLog("JOB START",jobPosition(t));
 if(jobPhase==3){
  debugJobStart=time(SECOND);
  checkDemo(t.size()==1 && clinkerCut!=null && clinkerCut.size()==selectedCars,"pickup ready");
  RailwayTrack tr=clinkerCut.getTrack(true);double contact=clinkerCut.getOffset(true,METER);
  int sign=clinkerCut.getOrientation(true)?-1:1;
  double approach=contact-sign*5;
  checkDemo(approach>=0 && approach<=tr.length(METER),"pickup approach room");
  jobLog("JOB DECISION","pickup cut="+jobPosition(clinkerCut)+" contact_m="+contact+" approach_m="+approach);
  j.action=3;j.contactOffset=contact;setDemoDestination(j,tr,approach);
 }else if(jobPhase==4){
  boolean loadingNow=taskLoading && !recordingUnloadPending;
  j.action=loadingNow?1:2;double length=t.getLength(METER);
  RailwayTrack tr; double off;
  if(loadingNow && j.commodity.equals("clinker")){boolean second=alternateClinkerLoaders && nextClinkerLoader%2==1;tr=second?loadClinkerPos2.getTrack():loadClinkerPos1.getTrack();off=second?loadClinkerPos2.getOffset(METER):loadClinkerPos1.getOffset(METER);}
  else if(loadingNow && j.commodity.equals("cement")){tr=loadCementPos.getTrack();off=loadCementPos.getOffset(METER);}
  else if(loadingNow && j.commodity.equals("aggregate")){tr=demoAggregateTrack;off=demoAggregateOffset;}
  else if(!loadingNow && j.commodity.equals("coal")){tr=unloadCoalPos.getTrack();off=unloadCoalPos.getOffset(METER);}
  else if(!loadingNow && j.commodity.equals("clinker")){tr=unloadClinkerPos.getTrack();off=unloadClinkerPos.getOffset(METER);}
  else throw new IllegalArgumentException("No configured service for "+j.commodity);
  checkDemo(tr!=null,"configured service track");
  int sign=connectedServiceDirection(t,tr,off,10);
  if(loadingNow && j.commodity.equals("clinker")){
   RailwayTrack other=tr==loadClinkerPos1.getTrack() && off==loadClinkerPos1.getOffset(METER)?loadClinkerPos2.getTrack():loadClinkerPos1.getTrack();
   double otherOff=tr==loadClinkerPos1.getTrack() && off==loadClinkerPos1.getOffset(METER)?loadClinkerPos2.getOffset(METER):loadClinkerPos1.getOffset(METER);
   if(!serviceReachable(t,tr,off,sign)){tr=other;off=otherOff;sign=connectedServiceDirection(t,tr,off,10);}
   if(!serviceReachable(t,tr,off,sign)){waitingForStorage=true;j.action=6;jobLog("JOB WAIT","no reachable clinker loader");return;}
   waitingForStorage=false;nextClinkerLoader++;
  }
  jobLog("JOB DECISION","loader="+tr.getName()+" service_m="+off+" direction="+sign+" consist_m="+length);
  checkDemo(sign!=0,"task service footprint");j.serviceOffset=off;j.serviceSign=sign;setDemoDestination(j,tr,off-sign*10);
 }else if(jobPhase==5){
  StoragePlacement placement=findStorage(t);
  waitingForStorage=placement==null;
  if(waitingForStorage){j.action=6;jobLog("JOB WAIT","storage full; retry");if(recordingScenario.equalsIgnoreCase("STORAGE_WAIT"))finishRecording("illustrative storage wait");return;}
  expectedParkedCars=t.size()-1;
  consolidationPartner=placement.partner;
  if(consolidationPartner!=null){
   expectedParkedCars+=consolidationPartner.size();
   j.action=3;j.storagePartner=consolidationPartner;j.contactOffset=placement.contact;
   jobPhase=7;consolidationJob=j;
  }else j.action=4;
  setDemoDestination(j,placement.track,placement.offset);
 }else {j.action=6;}
 jobProgressAt=time(SECOND);
}
// Storage geometry is derived from the live consist, never the demo cut size.
public double storageClearanceM=5;
static class StoragePlacement {
 RailwayTrack track; double offset; Train partner; double contact;
 StoragePlacement(RailwayTrack tr,double off){track=tr;offset=off;}
}
boolean storageAllowed(RailwayTrack tr,Train t){
 for(Train idle:recordingIdleWorkers)if(idle!=t && idle.currentBlock()==workerIdle && idle.getAllOccupiedTracks().contains(tr))return false;
 return tr!=osmRail0180 && tr!=loadClinkerPos1.getTrack() && tr!=loadClinkerPos2.getTrack()
 && tr!=unloadClinkerPos.getTrack() && tr!=unloadCoalPos.getTrack() && tr!=loadCementPos.getTrack()
 && tr!=demoAggregateTrack && !tr.isBlocked() && tr.isAvailableFor(t);
}
// For multi-track parked trains, conservatively reserve the whole touched segment.
List<double[]> storageGaps(RailwayTrack tr,Train t){
 List<double[]> occupied=new ArrayList<double[]>();
 double len=tr.length(METER);
 for(Agent item:tr.getTrains()){
  if(item==t || !(item instanceof Train))continue;
  Train other=(Train)item;
  if(other.getTrack(true)!=tr || other.getTrack(false)!=tr){occupied.add(new double[]{0,len});continue;}
  double a=other.getOffset(true,METER),b=other.getOffset(false,METER);
  occupied.add(new double[]{Math.min(a,b),Math.max(a,b)});
 }
 Collections.sort(occupied,(a,b)->Double.compare(a[0],b[0]));
 List<double[]> gaps=new ArrayList<double[]>();double cursor=0;
 for(double[] interval:occupied){if(interval[0]>cursor)gaps.add(new double[]{cursor,interval[0]});cursor=Math.max(cursor,interval[1]);}
 if(cursor<len)gaps.add(new double[]{cursor,len});return gaps;
}
RailwaySwitch storageCommon(RailwayTrack a,RailwayTrack b){
 for(RailwaySwitch sw:new RailwaySwitch[]{a.getStartSwitch(),a.getEndSwitch()})if(sw!=null)for(RailwayTrack tr:sw.getTracks())if(tr==b)return sw;
 return null;
}
static boolean storageRoomFits(double room,double length,double gap){return room>=length+gap;}
int storageDegree(RailwaySwitch sw){int count=0;for(RailwayTrack tr:sw.getTracks())count++;return count;}
// A car retains its intended commodity when empty. Mixed or partial loads
// deliberately use separate storage until a manifest-specific policy exists.
String storageManifestKey(Train t,boolean allowEngine){
 String key=null;
 for(int i=0;i<t.size();i++){
  RailCar c=t.myGetCar(i);
  if(c.isEngine){if(!allowEngine)return null;continue;}
  String k=RailCargo.storageKey(c.cargo);if(k==null)return null;
  if(key!=null && !key.equals(k))return null;
  key=k;
 }
 return key;
}
// Prefer an accessible end of a compatible parked string. The entire moving
// consist must fit on the approach side, with the locomotive trailing.
StoragePlacement findConsolidation(Train t,Set<RailwayTrack> allowed){
 String key=storageManifestKey(t,true);if(key==null)return null;
 double length=t.getLength(METER),gap=storageClearanceM;
 StoragePlacement best=null;double bestCost=Double.POSITIVE_INFINITY;
 for(RailwayTrack tr:allowed){
  if(!storageAllowed(tr,t))continue;
  for(Agent item:tr.getTrains()){
   if(!(item instanceof Train) || item==t)continue;
   Train other=(Train)item;
   if(other.currentBlock()!=unpoweredRailCarWait || !key.equals(storageManifestKey(other,false)))continue;
   if(other.getTrack(true)!=tr || other.getTrack(false)!=tr)continue;
   double a=other.getOffset(true,METER),b=other.getOffset(false,METER);
   for(boolean increasing:new boolean[]{true,false}){
    double contact=increasing?Math.min(a,b):Math.max(a,b);
    double approach=contact+(increasing?-gap:gap);
    for(double[] free:storageGaps(tr,t)){
     if(increasing?Math.abs(free[1]-contact)>0.001:Math.abs(free[0]-contact)>0.001)continue;
     if(increasing?free[0]>0.001:free[1]<tr.length(METER)-0.001)continue;
     double room=increasing?approach-free[0]:free[1]-approach;
     if(room<length+gap)continue;
     com.anylogic.engine.routing.astar.GraphRoute r=new AStarIsBorn().computeAndTraceTrackRoute(t.getRailYard(),t,tr,approach);
     if(r==null || r.getVertices()==null || r.getVertices().size()<2)continue;
     List<Object> v=r.getVertices();int n=v.size();
     RailwaySwitch entry=storageCommon((RailwayTrack)v.get(n-2),tr);
     RailwaySwitch first=storageCommon((RailwayTrack)v.get(0),(RailwayTrack)v.get(1));
     if(entry==null || first==null || entry.trackStarts(tr)!=increasing)continue;
     boolean forward=!first.trackStarts((RailwayTrack)v.get(0))==t.getOrientation(true);
     for(int i=1;i<n-1;i++){RailwaySwitch x=storageCommon((RailwayTrack)v.get(i-1),(RailwayTrack)v.get(i));RailwaySwitch y=storageCommon((RailwayTrack)v.get(i),(RailwayTrack)v.get(i+1));if(x!=null && x==y)forward=!forward;}
     if(!t.myGetCar(forward?t.size()-1:0).isEngine || t.myGetCar(forward?0:t.size()-1).isEngine)continue;
     double cost=0;for(Object o:v)cost+=((RailwayTrack)o).length(METER);
     if(cost<bestCost){bestCost=cost;best=new StoragePlacement(tr,approach);best.partner=other;best.contact=contact;}
    }
   }
  }
 }
 if(best!=null)jobLog("STORAGE CONSOLIDATE",key+" partner="+jobPosition(best.partner)+" approach_m="+best.offset+" contact_m="+best.contact);
 return best;
}
StoragePlacement findStorage(Train t){
 if(demoForceStorageFull)return null;
 double length=t.getLength(METER), gap=storageClearanceM;
 Set<RailwayTrack> allowed=new LinkedHashSet<RailwayTrack>(storageTracks);
 // Keep the remaining empty clinker cut accessible until its final pickup.
 if(runClinkerJobs && clinkerRemainder!=null)allowed.remove(storageOuterLoopTrack);
 // Only the active operational flow currently handles a coupling placement.
 StoragePlacement consolidated=runClinkerJobs?findConsolidation(t,allowed):null;if(consolidated!=null)return consolidated;
 StoragePlacement best=null;double bestCost=Double.POSITIVE_INFINITY;
 for(RailwayTrack tr:allowed){
  if(!storageAllowed(tr,t))continue;
  for(double[] free:storageGaps(tr,t)){
   for(boolean increasing:new boolean[]{true,false}){
    double off=increasing?free[1]-gap:free[0]+gap;
    if(off<0 || off>tr.length(METER))continue;
    // The leading end must enter from the clear side. Route determines that side.
    com.anylogic.engine.routing.astar.GraphRoute r=new AStarIsBorn().computeAndTraceTrackRoute(t.getRailYard(),t,tr,off);
    if(r==null || r.getVertices()==null || r.getVertices().size()<2)continue;
    List<Object> v=r.getVertices();int n=v.size();
    RailwaySwitch entry=storageCommon((RailwayTrack)v.get(n-2),tr);
    if(entry==null || entry.trackStarts(tr)!=increasing)continue;
    double len=tr.length(METER);
    // Do not drive through a parked cut to reach a gap.
    if(increasing?free[0]>0.00001:free[1]<len-0.00001)continue;
    double room=increasing?off-free[0]:free[1]-off;
    // Extend the footprint backwards only across non-branching connections,
    // on empty eligible storage segments, never across an operational turnout.
    RailwayTrack next=tr;RailwaySwitch joint=entry;
    for(int i=n-2;room<length+gap && i>=0;i--){
     RailwayTrack prev=(RailwayTrack)v.get(i);
     if(joint==null || storageDegree(joint)!=2 || !allowed.contains(prev) || !storageAllowed(prev,t))break;
     List<double[]> pg=storageGaps(prev,t);double pl=prev.length(METER);
     if(pg.size()!=1 || pg.get(0)[0]!=0 || pg.get(0)[1]!=pl)break;
     room+=pl;next=prev;joint=i>0?storageCommon((RailwayTrack)v.get(i-1),next):null;
    }
    if(!storageRoomFits(room,length,gap)){jobLog("STORAGE DECISION",tr.getName()+" rejected usable_m="+room+" required_m="+(length+gap));continue;}
    // Require a clear locomotive departure after the drop. If the engine is
    // trailing, it can retreat along the approach; if leading, require exit.
    // A dead-end beyond the leading end is conservatively rejected.
    RailwaySwitch exit=increasing?tr.getEndSwitch():tr.getStartSwitch();
    
    // A leading locomotive must not be trapped against a parked cut.
    RailwaySwitch first=storageCommon((RailwayTrack)v.get(0),(RailwayTrack)v.get(1));if(first==null)continue;
    boolean forward=!first.trackStarts((RailwayTrack)v.get(0))==t.getOrientation(true);
    for(int i=1;i<n-1;i++){RailwaySwitch a=storageCommon((RailwayTrack)v.get(i-1),(RailwayTrack)v.get(i));RailwaySwitch b=storageCommon((RailwayTrack)v.get(i),(RailwayTrack)v.get(i+1));if(a!=null && a==b)forward=!forward;}
    boolean engineLeading=t.myGetCar(forward?0:t.size()-1).isEngine;
    if(engineLeading){jobLog("STORAGE REJECT","locomotive would be ahead of parked cars: "+tr.getName());continue;}
    // Do not park across the only escape of another idle locomotive.
    boolean idleConflict=false;
    for(Train idle:recordingIdleWorkers)if(idle!=t && idle.currentBlock()==workerIdle){
     for(int i=0;i<n;i++)if(v.get(i)==idle.getTrack(true) || v.get(i)==idle.getTrack(false))idleConflict=true;
    }
    if(idleConflict)continue;
    double cost=0;for(Object o:v)cost+=((RailwayTrack)o).length(METER);
    boolean compatible=false;String key=storageManifestKey(t,true);
    for(Agent item:tr.getTrains())if(item instanceof Train && item!=t && key!=null && key.equals(storageManifestKey((Train)item,false)))compatible=true;
    if(compatible)cost-=1e9;
    if(cost<bestCost){bestCost=cost;best=new StoragePlacement(tr,off);}
   }
  }
 }
 if(best!=null)jobLog("STORAGE DECISION",best.track.getName()+" selected offset_m="+best.offset+" moving_m="+length+" "+jobPosition(t));
 return best;
}
void preparePickupContact(Train t){
 Job j=t.currentJob;
 if(jobPhase==7){
  Train partner=j.storagePartner;
  checkDemo(partner!=null && partner.currentBlock()==unpoweredRailCarWait,"consolidation partner available");
  boolean front=t.getTrack(true)==j.track && Math.abs(t.getOffset(true,METER)-j.offset)<0.05;
  boolean rear=t.getTrack(false)==j.track && Math.abs(t.getOffset(false,METER)-j.offset)<0.05;
  checkDemo(front || rear,"consolidation approach reached");
  j.contactForward=front;
  checkDemo(t.myGetCar(front?t.size()-1:0).isEngine,"consolidation locomotive trailing");
  clinkerParked.remove(partner);
  unpoweredRailCarWait.stopDelay(partner);
  return;
 }
 jobLog("PICKUP APPROACH CHECK",jobPosition(t)+" expected="+j.track.getName()+":"+j.offset+" contact_m="+j.contactOffset);checkDemo(t.size()==1 && t.getTrack(true)==j.track,"pickup approach reached");
 j.contactForward=(j.contactOffset>t.getOffset(true,METER))==t.getOrientation(true);
 unpoweredRailCarWait.stopDelay(clinkerCut);
}
void pickupCompleted(Train t){
 checkDemo(t.size()==selectedCars+1,"native coupling size");int engines=0;for(int i=0;i<t.size();i++)if(t.myGetCar(i).isEngine)engines++;
 checkDemo(engines==1,"native coupling engine");replaceRecordingWorker(t);clinkerWorker=t;clinkerCut=null;clinkerPicked++;jobPhase=4;jobProgressAt=time(SECOND);traceln("PASS native pickup "+clinkerPicked);jobLog("JOB PHASE COMPLETE","pickup "+jobPosition(t));
}
void prepareDrop(Train t){
 checkDemo(t.size()==expectedParkedCars+1 && t.getAllOccupiedTracks().contains(t.currentJob.track),"drop footprint");
 checkDemo(t.myGetCar(0).isEngine || t.myGetCar(t.size()-1).isEngine,"engine at consist end");
 jobLog("JOB PHASE COMPLETE","storage arrival "+jobPosition(t));jobPhase=6;jobProgressAt=time(SECOND);
}
void dropOutput(Train t){
 checkDemo(t.size()==1 && t.myGetCar(0).isEngine,"drop worker alone");replaceRecordingWorker(t);clinkerWorker=t;dropWorkerReady=true;finishClinkerDrop();
}

// The existing reusable coupling block returns the joined train to dropReady.
void consolidationJoined(Train t){
 checkDemo(t.size()==expectedParkedCars+1,"consolidation joined count");
 replaceRecordingWorker(t);clinkerWorker=t;t.currentJob=consolidationJob;
 jobLog("STORAGE JOINED",jobPosition(t));
}

void replaceRecordingWorker(Train t){if(recordingMulti()){int i=recordingIdleWorkers.indexOf(clinkerWorker);if(i>=0)recordingIdleWorkers.set(i,t);}}
