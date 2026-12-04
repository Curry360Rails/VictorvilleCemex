// Public runtime statistics (legacy tonne-named quantities are US short tons, seconds, metres/second).
public long trainsCompleted, carsCompleted;
public double tonnesTransferred, lastTrainTonnes, lastTrainSeconds, lastCrawlSpeed;
public int lastTrainCars;
public boolean targetTrackChanged = false;
private Agent activeTrain;
private RailCargo.Plan plan;
private int travelSign;
private double enteredAt, serviceStarted, distanceAtStart, activeTransferred;
private int activeCars;
private boolean transferring;
// Latch the route before service starts. SelectOutput may inspect its condition
// before AND after the preceding block executes On exit (which advances index).
private boolean lastServiceStep;

// Validate configuration and construct a fresh plan for the admitted train.
private void beginTrain(Agent train) {
    if (activeTrain != null) throw new IllegalStateException("Station already occupied");
    if (track == null) throw new IllegalArgumentException("Set the station track");
    if (!Double.isFinite(offset) || offset < 0 || offset > track.length(METER))
        throw new IllegalArgumentException("Station offset must be within the track (metres from its beginning)");
    plan = new RailCargo.Plan(train, commodity, isLoading, constantSpeed, forward,
                             transferRateTph, crawlSpeedMps, approachSpeedMps);
    lastServiceStep=false;
    activeTrain = train; enteredAt=time(SECOND); activeTransferred=0; activeCars=0;
    lastCrawlSpeed=plan.speed;
    if (RailCargo.side(train,"getTrack",forward)==track && plan.eligible>0) {
        int sign=((Boolean)RailCargo.side(train,"getOrientation",forward))==forward?1:-1;
        plan.validateFootprint(offset,sign,track.length(METER));
        double current=train instanceof Train ? ((Train)train).getOffset(forward, METER) : ((Number)RailCargo.side(train,"getOffset",forward)).doubleValue();
        if(sign*(offset-current)<-0.001)
            throw new IllegalArgumentException("Station is behind the leading end; choose the other direction or route upstream first");
    }
}
// Resolve physical track direction after native routing.
private void arrivedAtStation(Agent train) {
    travelSign = ((Boolean)RailCargo.side(train,"getOrientation",plan.forward))==plan.forward?1:-1;
    plan.validateFootprint(offset,travelSign,track.length(METER));
}
// Bypass movement entirely if no cars can transfer cargo.
private boolean hasWork() { return plan.eligible>0; }
// Pure target lookup: never advance the plan from a parameter expression.
private double carTarget() { return plan.target(offset,travelSign,plan.rolling); }
// Stationary transfer duration = tonnes / short tons per second.
private double dwellSeconds() { return plan.current().quantity/plan.rate; }
// Capture a stable routing decision for this step, not a mutable index expression.
private void startTransfer(Agent train) {
    lastServiceStep = plan.index + 1 == plan.steps.size();
    if (plan.rolling) RailCargo.speed(train,plan.speed);
    else if (RailCargo.number(train,"getSpeed")>1e-5)
        throw new IllegalStateException("Train must be stopped before loading/dumping");
    serviceStarted=time(SECOND);
    distanceAtStart=RailCargo.number(train,"getDistanceDriven");
    transferring=true;
}
// Convert elapsed time or distance into monotonic cargo progress.
private void updateTransfer() {
    if(!transferring || activeTrain==null) return;
    RailCargo.Step step=plan.current();
    double fraction=plan.rolling
        ? (RailCargo.number(activeTrain,"getDistanceDriven")-distanceAtStart)/step.length
        : (time(SECOND)-serviceStarted)/(step.quantity/plan.rate);
    double delta=step.apply(fraction,plan.commodity,plan.loading);
    activeTransferred+=delta; tonnesTransferred+=delta;
}
// Verify movement, apply exact remaining cargo, and advance exactly once.
private void finishCar(Agent train) {
    if (!transferring) throw new IllegalStateException("Car has not started service");
    RailCargo.Step step=plan.current();
    if(plan.rolling) {
        double driven=RailCargo.number(train,"getDistanceDriven")-distanceAtStart;
        if(Math.abs(driven-step.length)>0.01)
            throw new IllegalStateException("Car did not traverse its full service interval");
    }
    double delta=step.apply(1,plan.commodity,plan.loading);
    activeTransferred+=delta; tonnesTransferred+=delta;
    if(step.quantity>RailCargo.EPS) {
        activeCars++; carsCompleted++;
        if(plan.loading) step.state.loads++; else step.state.dumps++;
    }
    transferring=false; plan.index++;
}
// A no-work train may bypass service; otherwise every planned step must finish.
private void finishTrain(Agent train) {
    if (plan.eligible>0 && !plan.done())
        throw new IllegalStateException("Station exited before all service steps completed: "
            +plan.index+"/"+plan.steps.size());
    lastTrainTonnes=activeTransferred; lastTrainCars=activeCars;
    lastTrainSeconds=time(SECOND)-enteredAt; trainsCompleted++;
    activeTrain=null; plan=null; transferring=false;
}
// Read-only runtime inspection methods used by the watchdog and UI.
public boolean isTransferring() { return transferring; }
public boolean isRolling() { return plan!=null && plan.rolling; }
public Agent getActiveTrain() { return activeTrain; }
public double getActiveQuantity() { return activeTransferred; }
public double getConfiguredCrawlSpeed() { return plan==null?lastCrawlSpeed:plan.speed; }
public int getCurrentCarIndex() { return plan==null?-1:plan.index; }
