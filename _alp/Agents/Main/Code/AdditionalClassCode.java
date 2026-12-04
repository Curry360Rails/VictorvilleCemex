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
    traceln("PASS: 11 job policy tests");
}
// Conservative allocation: reserve an entire empty track for this single worker.
RailwayTrack findDemoStorage(Train t) {
    for(RailwayTrack track : new LinkedHashSet<RailwayTrack>(storageTracks)) {
        if(track==osmRail0180 || track==loadClinkerPos1.getTrack() || track==loadClinkerPos2.getTrack()
           || track==unloadClinkerPos.getTrack() || track==unloadCoalPos.getTrack() || track==loadCementPos.getTrack()
           || track==demoAggregateTrack) continue;
        if(storageFits(track.length(METER),2*t.getLength(METER),!track.getTrains().isEmpty() || track.isBlocked() || !track.isAvailableFor(t),demoForceStorageFull)) return track;
    }
    return null;
}
void setDemoDestination(Job j,RailwayTrack track,double offset) {
    j.track=track; j.offset=offset;
    if(track!=null) traceln("[DEST SET] step="+j.step+" action="+j.action+" track="+track.getName()+" offset_m="+offset+" length_m="+track.length(METER)+" length_model="+track.length()+" equivalent_model="+(offset*track.length()/track.length(METER)));
    if(track==null || offset<0 || offset>track.length(METER)) throw new IllegalArgumentException("Invalid job destination");
}
// Executed on entry to the one-second preparation delay, never in an upstream exit callback.
void prepareDemoJob(Train t) {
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
        RailwayTrack track=findDemoStorage(t);
        if(track==null) { j.action=6; j.track=null; demoOverflowWaits++; traceln("STORAGE FULL: waiting and retrying"); return; }
        // Stop at the middle only if the full consist fits on either side.
        traceln("[STORAGE SELECT] train="+t.id+" track="+track.getName()+" consist_m="+t.getLength(METER)+" midpoint_m="+track.length(METER)/2+" midpoint_model="+track.length()/2);
        setDemoDestination(j,track,track.length(METER)/2);
    } else setDemoDestination(j,osmRail0180,250);
    if(j.action==1 || j.action==2) {
        j.serviceOffset=j.offset;
        double len=j.track.length(METER), consist=t.getLength(METER), gap=10;
        j.serviceSign=serviceDirection(j.serviceOffset,len,consist,gap);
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
        if(distance>0.05 && finish>=0 && finish<=j.track.length(METER)) {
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
    for(int i=1;i<t.size();i++) {
        RailCargo.State s=t.myGetCar(i).cargo;
        checkDemo(Math.abs(s.amount-(loading?s.capacity:0))<0.001,"actual cargo transfer");
    }
    if(loading) demoLoads++; else demoUnloads++;
    j.step++; traceln("PASS native cargo service: "+j.commodity+" loading="+loading);
}
void completeDemoStage(Train t) {
    if(t.currentJob.action==4) {
        checkDemo(t.getAllOccupiedTracks().size()==1 && t.getAllOccupiedTracks().contains(t.currentJob.track),"consist fits storage track");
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

// Train identification overlay; 2D presentation only.
public double trainOverlayZoomThreshold = 0.25;
public double trainOverlaySizeMultiplier = 1.0;
private final Set<RailCar> overlayPrevious = Collections.newSetFromMap(new java.util.IdentityHashMap<RailCar, Boolean>());
public void refreshTrainOverlays() {
    refreshTimingModeButton();
    double zoom = getExperimentHost().getZoom();
    Set<RailCar> next = Collections.newSetFromMap(new java.util.IdentityHashMap<RailCar, Boolean>());
    if (Double.isFinite(zoom) && zoom > 0 && zoom < trainOverlayZoomThreshold) {
        Set<Train> seen = Collections.newSetFromMap(new java.util.IdentityHashMap<Train, Boolean>());
        for (RailwayTrack track : railwayNetwork.getTracks()) {
            for (Object item : track.getTrains()) {
                if (!(item instanceof Train)) continue;
                Train train = (Train)item;
                if (!seen.add(train) || train.size()==0) continue;
                RailCar first = train.myGetCar(0);
                first.refreshTrainOverlay(train, zoom, trainOverlaySizeMultiplier, timingLabel(train));
                next.add(first);
            }
        }
    }
    for (RailCar car : overlayPrevious) if (!next.contains(car)) car.hideTrainOverlay();
    overlayPrevious.clear(); overlayPrevious.addAll(next);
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
