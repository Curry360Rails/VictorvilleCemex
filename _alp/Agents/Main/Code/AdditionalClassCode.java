// Native operating controller. All physical movements are performed by the
// existing TrainAutoMove and TrainLoadUnload flowcharts, not a parallel engine.
// A single movement token protects the custom router's mutable route state.
private static final double DAY = 86400.0;
private static final double HOUR_SEC = 3600.0;
public boolean demoEnabled = true;
// Enable only after verifying native split/rejoin in your AnyLogic version.
public boolean demoUseCoupling = false;
public int demoStorageLimit = 250;
public int demoArrivals, demoDepartures, demoCarsServiced, demoStoredCars;
public int demoPeakStoredCars, demoStorageRefusals, demoClinkerTrips;
public double demoTonsTransferred, demoDispatchWaitSeconds;
public RailwayTrack demoTargetTrack;
public double demoTargetOffset;
private final java.util.ArrayList<DemoJob> demoWaiting = new java.util.ArrayList<>();
private final java.util.LinkedHashMap<Train, DemoJob> demoParkedJobs = new java.util.LinkedHashMap<>();
private final java.util.IdentityHashMap<RailwayTrack, DemoJob> demoReserved = new java.util.IdentityHashMap<>();
private DemoJob demoPending, demoActive;
private DemoStep demoStep;
private int demoDay = -1;
private static class DemoStep {
    // 0 service, 1 storage, 2 interchange departure
    int kind; RailwayTrack track; double offset; boolean loading; double hold;
    String station;
    DemoStep(int k, RailwayTrack t, double o, boolean l, double h, String n) {
        kind=k; track=t; offset=o; loading=l; hold=h; station=n;
    }
}
private static class DemoJob {
    String commodity; int cars; boolean loaded; double due, ready;
    int index; boolean persistent; Train train, split1, split2; RailwayTrack reserved;
    java.util.ArrayList<DemoStep> steps = new java.util.ArrayList<>();
    DemoJob(String c,int n,boolean l,double d) { commodity=c;cars=n;loaded=l;due=d; }
}
private DemoStep demoStation(String name, RailwayTrack t, double modelOffset, boolean loading) {
    return new DemoStep(0,t,modelOffset*t.length(METER)/t.length(),loading,0,name);
}
private DemoStep demoStorage(double seconds) { return new DemoStep(1,null,0,false,seconds,"storage"); }
private DemoStep demoExit() { return new DemoStep(2,osmRail0023,500,false,0,"mainline departure"); }
private DemoStep demoClinkerLoad(int set) {
    return set%2==0 ? demoStation("loadClinkerPos1",osmRail0187,91,true)
                    : demoStation("loadClinkerPos2",osmRail0001,87,true);
}
private DemoStep demoClinkerUnload() { return demoStation("unloadClinkerPos",osmRail0042,10,false); }
private DemoStep demoFuel() { return demoStation("unloadCoalPos",osmRail0007,198,false); }
private DemoStep demoCement() { return demoStation("loadCementPos",osmRail0102,7,true); }
private DemoStep demoAggregate() { return demoStation("loadNorthPlantOther",osmRail0155,51,true); }
private void demoInitialize() {
    if(!demoEnabled) return;
    // Three permanent sets, staggered by seven hours. Native cars survive every trip.
    for(int i=0;i<3;i++) {
        DemoJob j=new DemoJob("clinker",20,false,i*7*HOUR_SEC);j.persistent=true;
        j.steps.add(demoClinkerLoad(i));j.steps.add(demoClinkerUnload());j.steps.add(demoStorage(12*HOUR_SEC));demoWaiting.add(j);
    }
    traceln("Victorville native demo: " + storageTracks.size()+" unique storage tracks");
}
private void demoAddDay(int d) {
    double start=d*DAY;
    if(d%7<6) {
        // Cement station is only ~107 m long. Four-car cuts plus a locomotive
        // fit its service footprint; a 20-car manifest is represented by five cuts.
        for(int i=0;i<5;i++) {
            DemoJob j=new DemoJob("cement",4,false,start+6*HOUR_SEC+i*60);
            if(i==4) j.steps.add(demoStorage(7*DAY));
            j.steps.add(demoCement());j.steps.add(demoExit());demoWaiting.add(j);
        }
        DemoJob p=new DemoJob("coke",10,true,start+6*HOUR_SEC+300);
        p.steps.add(demoFuel());p.steps.add(demoExit());demoWaiting.add(p);
    }
    if(d%30==0) for(int i=0;i<6;i++) {
        DemoJob j=new DemoJob("coal",i==5?10:20,true,start+8*HOUR_SEC+i*60);
        j.steps.add(demoFuel());j.steps.add(demoStorage(14*DAY));j.steps.add(demoExit());demoWaiting.add(j);
    }
    if(d%7==0) for(int i=0;i<4;i++) {
        DemoJob j=new DemoJob("gravel",20,false,start+5*HOUR_SEC+i*60);
        j.steps.add(demoAggregate());j.steps.add(demoStorage(4*DAY));j.steps.add(demoExit());demoWaiting.add(j);
    }
}
private void demoTick() {
    if(!demoEnabled)return;
    if(!texts.isEmpty()) {
        ShapeText status=texts.get(0);
        status.setX(3100); status.setY(-3650);
        status.setText("Native operations | arrivals "+demoArrivals+" | departures "+demoDepartures+" | stored "+demoStoredCars+" | queue "+demoWaiting.size()+" | clinker trips "+demoClinkerTrips);
    }
    int day=(int)(time(SECOND)/DAY);
    while(demoDay<day)demoAddDay(++demoDay);
    if(demoActive!=null || demoPending!=null)return;
    double now=time(SECOND);
    // Retrieval has priority over new arrivals; no two trains enter the router together.
    for(java.util.Map.Entry<Train,DemoJob> e:new java.util.ArrayList<>(demoParkedJobs.entrySet())) {
        DemoJob j=e.getValue();if(j.ready>now)continue;
        demoActive=j;demoParkedJobs.remove(e.getKey());demoStoredCars-=j.cars;
        if(j.split1!=null && j.split2!=null) {
            Train a=j.split1,b=j.split2;j.split1=null;j.split2=null;
            demoSplitHold1.stopDelay(a);demoSplitHold2.stopDelay(b);
        } else demoStorageHold.stopDelay(e.getKey());
        return;
    }
    DemoJob best=null;
    for(DemoJob j:demoWaiting) if(j.due<=now && (best==null || j.due<best.due))best=j;
    if(best==null)return;
    demoWaiting.remove(best);demoPending=best;demoDispatchWaitSeconds+=now-best.due;
    source0.inject();
}
private void demoCreated(Train t) {
    if(demoPending==null)throw new IllegalStateException("Unexpected native train arrival");
    demoActive=demoPending;demoPending=null;demoActive.train=t;demoArrivals++;
    for(int i=0;i<t.size();i++) {
        RailCar c=(RailCar)t.getCar(i);c.isEngine=(i==0);
        RailCargo.setCargo(c,demoActive.commodity,i>0&&demoActive.loaded?118:0,118);
        if(i==0)RailCargo.setLocomotive(c);
    }
    demoPrepare(t);
}
private RailwayTrack demoChooseStorage(Train t) {
    if(demoStoredCars+demoActive.cars>demoStorageLimit)return null;
    RailwayTrack best=null;double bestLength=Double.POSITIVE_INFINITY;
    double required=t.getLength(METER)+40;
    for(RailwayTrack tr:storageTracks) {
        if(tr==storageOuterLoopTrack || tr==storageInnerLoopTrack || tr==storageInnerLoopTrack_2)continue;
        if(demoReserved.containsKey(tr) || tr==t.getTrack(true) || tr==t.getTrack(false))continue;
        double len=tr.length(METER);
        // Use one complete consist per track and leave clearance at both ends.
        if(len>=2*required && len<bestLength){best=tr;bestLength=len;}
    }
    return best;
}
private void demoPrepare(Train t) {
    DemoJob j=demoActive;
    demoStep=j.steps.get(j.index);
    if(demoStep.kind==1) {
        RailwayTrack tr=demoChooseStorage(t);
        if(tr==null) {
            demoStorageRefusals++;
            traceln("Storage unavailable for "+j.commodity+"; demo bypasses holding step");
            if(j.persistent) { j.index=0;demoPrepare(t);return; }
            j.index++;demoPrepare(t);return;
        }
        demoStep.track=tr;demoStep.offset=tr.length(METER)/2;
        j.reserved=tr;demoReserved.put(tr,j);
    }
    demoTargetTrack=demoStep.track;
    demoTargetOffset=demoStep.offset;
    if(demoStep.kind==0) {
        // Approach just before the station on the side with room to process the cut.
        double len=demoTargetTrack.length(METER), need=t.getLength(METER);
        boolean increasing=len-demoStep.offset>=need;
        if(!increasing && demoStep.offset<need)throw new IllegalStateException("Cut too long for "+demoStep.station);
        demoTargetOffset=demoStep.offset+(increasing?-2:2);
    }
    traceln("Native "+j.commodity+" "+j.cars+" cars -> "+demoStep.station+" / "+demoTargetTrack.getName());
}
private void demoConfigureService(Train t) {
    TrainLoadUnload b=trainLoadUnload;
    b.track=demoStep.track;b.offset=demoStep.offset;b.commodity=demoActive.commodity;
    b.isLoading=demoStep.loading;b.constantSpeed=false;b.transferRateTph=1416;b.approachSpeedMps=2;
    boolean increasing=b.track.length(METER)-b.offset>=t.getLength(METER);
    // Native orientation describes the end's facing direction on the track.
    boolean head=t.getTrack(true)==b.track && t.getOrientation(true)==increasing;
    boolean tail=t.getTrack(false)==b.track && t.getOrientation(false)!=increasing;
    if(head && tail) {
        double a=Math.abs(t.getOffset(true,METER)-b.offset),z=Math.abs(t.getOffset(false,METER)-b.offset);
        b.forward=a<=z;
    } else if(head)b.forward=true;
    else if(tail)b.forward=false;
    else throw new IllegalStateException("Cannot align train at "+demoStep.station);
}
private void demoServiceFinished(Train t) {
    demoCarsServiced+=trainLoadUnload.lastTrainCars;
    demoTonsTransferred+=trainLoadUnload.lastTrainTonnes;
    if(demoActive.persistent && !demoStep.loading)demoClinkerTrips++;
}
private void demoSplitParked(Train t,int side) {
    DemoJob j=demoActive;
    if(side==1)j.split1=t;else j.split2=t;
    if(j.split1!=null && j.split2!=null)demoParked(j.split1);
}
private void demoParked(Train t) {
    DemoJob j=demoActive;
    j.ready=time(SECOND)+demoStep.hold;
    demoParkedJobs.put(t,j);demoStoredCars+=j.cars;
    demoPeakStoredCars=Math.max(demoPeakStoredCars,demoStoredCars);
    demoActive=null;
}
private void demoAdvance(Train t) {
    DemoJob j=demoActive;
    if(j==null || j.train!=t)throw new IllegalStateException("Dispatcher token lost");
    // Keep the storage reservation until this train has moved away. It is
    // released at the next completed movement, not when retrieval is requested.
    j.index++;
    if(j.index>=j.steps.size()) {
        if(!j.persistent)throw new IllegalStateException("Unexpected end of job");
        j.index=0;
    }
    demoPrepare(t);
}
private void demoReleaseOldStorage(Train t) {
    DemoJob j=demoActive;
    if(j!=null && j.reserved!=null && demoStep.kind!=1 && t.getTrack(true)!=j.reserved && t.getTrack(false)!=j.reserved) {
        demoReserved.remove(j.reserved);j.reserved=null;
    }
}
private void demoDeparted(Train t) {
    demoReleaseOldStorage(t);demoDepartures++;demoActive=null;
}
