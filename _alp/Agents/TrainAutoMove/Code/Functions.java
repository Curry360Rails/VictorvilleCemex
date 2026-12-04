double computeRoute(Train train)
{/*ALCODESTART::1796331468660*/
AStarIsBorn star =new AStarIsBorn();

traceln("testststststs");
traceln(train.getRailYard().getName());
traceln(targetTrack.getName());
traceln(targetOffset);
traceln("[MOVE ROUTE] train="+train.id+" front="+train.getTrack(true).getName()+" front_m="+train.getOffset(true,METER)+" rear="+train.getTrack(false).getName()+" rear_m="+train.getOffset(false,METER)+" target="+targetTrack.getName()+" raw_offset="+targetOffset+" length_m="+targetTrack.length(METER)+" length_model="+targetTrack.length());
currentRoute=star.computeAndTraceTrackRoute(train.getRailYard(), train, targetTrack, targetOffset);
traceln("[MOVE ROUTE RESULT] "+(currentRoute==null?"NULL":String.valueOf(currentRoute.getVertices())));
if (train.getTrack(true)!=targetTrack && train.getTrack(false)!=targetTrack &&
    (currentRoute==null || currentRoute.getVertices()==null || currentRoute.getVertices().isEmpty()))
    throw new IllegalStateException("No feasible route with switchback clearance to "+targetTrack.getName());
routeTrackIndex = 0;
/*ALCODEEND*/}

RailwayTrack getRouteTrack(int index)
{/*ALCODESTART::1796331468662*/
if (currentRoute == null) {
    return null;
}

List<Object> vertices = currentRoute.getVertices();

if (vertices == null || index < 0 || index >= vertices.size()) {
    return null;
}

return (RailwayTrack) vertices.get(index);
/*ALCODEEND*/}

RailwayTrack getCurrentRouteTrack()
{/*ALCODESTART::1796331468664*/
return getRouteTrack(routeTrackIndex);
/*ALCODEEND*/}

RailwayTrack getNextRouteTrack()
{/*ALCODESTART::1796331468666*/
return getRouteTrack(routeTrackIndex+1);
/*ALCODEEND*/}

RailwayTrack getNextNextRouteTrack()
{/*ALCODESTART::1796331468668*/
return getRouteTrack(routeTrackIndex+2);
/*ALCODEEND*/}

RailwaySwitch getCommonSwitch(RailwayTrack a,RailwayTrack b)
{/*ALCODESTART::1796331468670*/
if (a == null || b == null) {
    return null;
}

RailwaySwitch aStart = a.getStartSwitch();
RailwaySwitch aEnd = a.getEndSwitch();

if (aStart != null) {
    for (RailwayTrack t : aStart.getTracks()) {
        if (t == b) {
            return aStart;
        }
    }
}

if (aEnd != null) {
    for (RailwayTrack t : aEnd.getTracks()) {
        if (t == b) {
            return aEnd;
        }
    }
}

return null;
/*ALCODEEND*/}

boolean nextNextTrackIsAcuteWithCurrentTrack()
{/*ALCODESTART::1796331468672*/
RailwayTrack currentTrack = getCurrentRouteTrack();
RailwayTrack nextTrack = getNextRouteTrack();
RailwayTrack nextNextTrack = getNextNextRouteTrack();

if (currentTrack == null || nextTrack == null || nextNextTrack == null) {
    return false;
}

RailwaySwitch sw = getCommonSwitch(currentTrack, nextNextTrack);

if (sw == null) {
    return false;
}

return getCommonSwitch(currentTrack,nextTrack)==sw && getCommonSwitch(nextTrack,nextNextTrack)==sw
    && RailwayAStarProvider.angleAtSwitchIsAcute(sw, currentTrack, nextNextTrack);
/*ALCODEEND*/}

double getMoveToOffset(Train train)
{/*ALCODESTART::1796331468674*/
RailwayTrack currentTrack = getCurrentRouteTrack();
RailwayTrack nextTrack = getNextRouteTrack();

if (currentTrack == null || nextTrack == null) {
    return 0.0;
}
if (nextTrack == targetTrack) {
    return targetOffset;
}
RailwaySwitch entrySwitch = getCommonSwitch(currentTrack, nextTrack);

if (entrySwitch == null) {
    if(debugMovement)traceln("null entry Switch");
    return 0.0;
}

boolean isNextTrackForwards = entrySwitch.trackStarts(nextTrack);

// IMPORTANT: offset is on nextTrack, not currentTrack
double len = nextTrack.length(METER);

if (nextNextTrackIsAcuteWithCurrentTrack()) {
    RailwayAStarProvider.Clearance c=RailwayAStarProvider.clearance(train,nextTrack,entrySwitch);
    if(c==null) throw new IllegalStateException("No switchback clearance on "+nextTrack.getName());
    return c.offset;
}

// If nextTrack starts at the entry switch,
// moving away from the entry switch means increasing offset.
if (isNextTrackForwards) {
    if(debugMovement)traceln("d");
    return len;
}

if(debugMovement)traceln("e");

// If nextTrack ends at the entry switch,
// the far end of nextTrack is offset 0.
return 0.0;
/*ALCODEEND*/}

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

double setNewTarget(Train train,RailwayTrack newTrack,double newOffset)
{/*ALCODESTART::1796331468678*/
if(!isTrainOccupyingOffset(train, newTrack, newOffset)){
	targetTrackChanged=true;
	targetTrack = newTrack;
	targetOffset = newOffset;
	if(train.currentBlock() instanceof Delay) ((Delay)train.currentBlock()).stopDelay(train);
	if(debugMovement){
		traceln("\n+++++++++++");
		traceln(targetTrack.getName());
		traceln(targetOffset);
		traceln(train.getTrack(true).getName());
		traceln(train.myGetCar(0).getOffset(true, METER));
		traceln(train.getTrack(false).getName());
		traceln(train.myGetCar(train.size()-1).getOffset(false, METER));
		//traceln("isAtDestination: %b", b);
	    traceln("[TARGET CHANGED] time_s=" + time(SECOND)
		    + " index=" + routeTrackIndex
		    + " target=" + targetTrack.getName()
		    + " offset_m=" + targetOffset
		    + " sameTrackTarget=" + sameTrackTarget
		    + " changed=" + targetTrackChanged);
	    traceln();
	}
}else{
	getExperimentHost().showMessageDialog("Invalid Target, ambiguous destination.\nPlease choose somewhere the train is not occupying");
}

/*ALCODEEND*/}

boolean reserve(Train train,boolean forwardIsEnter,boolean isLocked)
{/*ALCODESTART::1796331468680*/

boolean trainIsMovingForward = ((RailcarForUnloading)train.getFirst()).isForwardOnTrack(true);


/*
traceln("enter");
traceln("is Moving Forward %b", trainIsMovingForward);
traceln("forward is Enter  %b", forwardIsEnter);
traceln("isEntering  %b", trainIsMovingForward == forwardIsEnter);
*/
//train is entering


if(trainIsMovingForward == forwardIsEnter){
	//if(doPauseSimulation) pauseSimulation();

	if(train.equals(trainHoldingLock)){
		return true;
	}
	/*
	if(trainHoldingLock.currentBlock().equals(delay13)){
		return true;
	}
	*/
/*
if(((RailcarForUnloading)train.getCar(0)).engineNumberText.getText().equals("4")
		|| ((RailcarForUnloading)train.getCar(0)).engineNumberText.getText().equals("1002")
){
	pauseSimulation();
}*/
	//if(doPauseSimulation) pauseSimulation();
	
	
	/**if(((RailcarForUnloading)train.getFirst()).OBT_id!=-1
			&& (//trainMoveTo4.size() > 0 
				|| (trainMoveNorthB4StagingOrNextPickup1.size() > 0	&& !trainMoveNorthB4StagingOrNextPickup1.getTrain(0).equals(train)
				|| (First30CarsToS3.size() > 0	&& !First30CarsToS3.getTrain(0).equals(train))
				)
			)
	){
		if((trainMoveTo4.size() > 0 
				|| (trainMoveNorthB4StagingOrNextPickup1.size() > 0	&& !trainMoveNorthB4StagingOrNextPickup1.getTrain(0).equals(train)
				|| (First30CarsToS3.size() > 0	&& !First30CarsToS3.getTrain(0).equals(train))
				)
			)){
			train.pausedForOBTmoveToNextEmpties=true;	
		}
		traceln("special reserve");
		train.pauseTrain();
		pausedTrainsAtDangerZone.add(train);
		return false;
	}
	**/
	
	//pauseSimulation();
	
	traceln("enter success");
	String time = formatTimeInterval(time());
	traceln("%s logOBT %s reserve", time, ((RailcarForUnloading)train.getCar(0)).engineNumberText.getText());
	
	if(isLocked){
		time = formatTimeInterval(time());
		traceln("South LOG_OBT %s, %d: WAIT", time, train.id-1);
		train.pauseTrain();
		pausedTrainsAtDangerZone.add(train);
	}
	else {
		time = formatTimeInterval(time());
		traceln("South LOG_OBT %s, %d: CLAIM LOCK", time, train.id-1);
		isLocked = true;
		trainHoldingLock=train;
	}
}

/*
for(Train pausedTrain : pausedTrainsAtDangerZone){
	trace("%d ,", ((RailcarForUnloading)pausedTrain.getFirst()).engineNumber);
	traceln("END ENTER");
}
*/
return isLocked;
/*ALCODEEND*/}

boolean release(Train train,boolean forwardIsEnter,boolean isLocked)
{/*ALCODESTART::1796331468682*/

/*
if(doPauseSimulation){
	pauseSimulation();
	runSimulation();
	traceln("BEGIN EXIT");
	traceln("engineNumber: %d", ((RailcarForUnloading)train.getFirst()).engineNumber);
}
*/
boolean trainIsMovingForward = ((RailcarForUnloading)train.getFirst()).isForwardOnTrack(true);
/*
traceln("exit");
traceln("is Moving Forward %b", trainIsMovingForward);
traceln("forward is Enter  %b", forwardIsEnter);
traceln("isExiting  %b", trainIsMovingForward != forwardIsEnter);
*/
//train is exiting


if(trainIsMovingForward != forwardIsEnter ){
	//if(doPauseSimulation) pauseSimulation();
/*if(((RailcarForUnloading)train.getCar(0)).engineNumberText.getText().equals("4")
		|| ((RailcarForUnloading)train.getCar(0)).engineNumberText.getText().equals("1002")
){
	pauseSimulation();
}*/
	//if(doPauseSimulation) pauseSimulation();
	
	traceln("exit success");
	String time = formatTimeInterval(time());
	traceln("%s logOBT %s release", time, ((RailcarForUnloading)train.getCar(0)).engineNumberText.getText());
	
	/*
	if(isLocked){
		//traceln("tracks are locked");
	}
	else {
		//traceln("tracks are not locked");
		String time = formatTimeInterval(time());
		traceln("NORTH LOG_OBT %s, %d: RELEASE LOCK", time, train.id-1);
	}*/
	
	//pauseSimulation();
	
	isLocked = false;
	traceln("lock released");
	
	if(!pausedTrainsAtDangerZone.isEmpty()){
		time = formatTimeInterval(time());
		traceln("South LOG_OBT %s, %d: TRANSFER LOCK TO %d", time, train.id-1, pausedTrainsAtDangerZone.get(0).id-1);
		
		Train nextTrain = pausedTrainsAtDangerZone.get(0);
		trainHoldingLock = nextTrain;
		if(nextTrain.currentBlock().equals(delay9)){
			delay9.stopDelay(pausedTrainsAtDangerZone.remove(0));
			
		}else{
			pausedTrainsAtDangerZone.remove(0).resumeTrain();
		}
		isLocked = true;
		/*	
		if(trainWaitingForEmptyHopperTrack!=null && !isOBTReturningEmptiesToUnclearTrack(trainWaitingForEmptyHopperTrack)){
			time = formatTimeInterval(time());
			traceln("%s logOBT train %s", time, ((RailcarForUnloading)nextTrain.getCar(0)).engineNumberText.getText());
			traceln("train taking lock: %d", ((RailcarForUnloading)nextTrain.getFirst()).engineNumber);
			trainHoldingLock = trainWaitingForEmptyHopperTrack;
			trainWaitingForEmptyHopperTrack = null;
			return true;
		}
		else if(!nextTrain.pausedForOBTmoveToNextEmpties){
			time = formatTimeInterval(time());
			traceln("%s logOBT train %s", time, ((RailcarForUnloading)nextTrain.getCar(0)).engineNumberText.getText());
			traceln("train taking lock: %d", ((RailcarForUnloading)nextTrain.getFirst()).engineNumber);
			trainHoldingLock = nextTrain;
			if(nextTrain.currentBlock().equals(delay9)){
				delay9.stopDelay(pausedTrainsAtDangerZone.remove(0));
				
			}else{
				pausedTrainsAtDangerZone.remove(0).resumeTrain();
			}
			isLocked = true; //designate claimed true for resumedTrain that will not retrigger the entry positionsOnTrack
		}
		*/
	}
	else{
		time = formatTimeInterval(time());
		traceln("South LOG_OBT %s, %d: RELEASE LOCK", time, train.id-1);
		trainHoldingLock=new Train();
	}
}
/**
for(Train pausedTrain : pausedTrainsAtDangerZone){
	trace("%d ,", ((RailcarForUnloading)pausedTrain.getFirst()).engineNumber);
	traceln("END EXIT");
}
*/
return isLocked;

/*ALCODEEND*/}

boolean reserve1(Train train,boolean forwardIsEnter,boolean isLocked,ArrayList<Train> waitingTrainList)
{/*ALCODESTART::1796331468684*/
/*
if(doPauseSimulation){
	pauseSimulation();
	runSimulation();
	traceln("BEGIN ENTER");
	traceln("engineNumber: %d", ((RailcarForUnloading)train.getFirst()).engineNumber);
}
*/

((RailcarForUnloading)train.getHeadCar()).highlightCar(true, Color.green);
((RailcarForUnloading)train.getTailCar()).highlightCar(true, Color.red);



boolean trainIsMovingForward = ((RailcarForUnloading)train.getHeadCar()).isForwardOnTrack(true);

/*
traceln("enter");
traceln("is Moving Forward %b", trainIsMovingForward);
traceln("forward is Enter  %b", forwardIsEnter);
traceln("isEntering  %b", trainIsMovingForward == forwardIsEnter);
*/
//train is entering
if(trainIsMovingForward == forwardIsEnter){
	//pauseSimulation();
//	traceln("enter success");
	//String time = formatTimeInterval(time());
	//traceln("%s logOBT %d %s %s", time, train.id, isEntering ? "ENTER" : "EXIT ", isWesternSide ? "WEST" : "EAST");
	
	if(isLocked){
		String time = formatTimeInterval(time());
		traceln("NORTH LOG_OBT %s, %d: WAIT", time, train.id-1);
//		traceln("tracks are locked");
		train.pauseTrain();
		waitingTrainList.add(train);
	}
	else {
//		traceln("tracks are not locked");
		String time = formatTimeInterval(time());
		traceln("NORTH LOG_OBT %s, %d: CLAIM LOCK", time, train.id-1);
		isLocked = true;
	}
		//if(doPauseSimulation) pauseSimulation();
}

/*
for(Train pausedTrain : pausedTrainsAtDangerZone){
	trace("%d ,", ((RailcarForUnloading)pausedTrain.getFirst()).engineNumber);
	traceln("END ENTER");
}
*/
return isLocked;
/*ALCODEEND*/}

boolean release1(Train train,boolean forwardIsEnter,boolean isLocked,ArrayList<Train> waitingTrainList)
{/*ALCODESTART::1796331468686*/
/*
if(doPauseSimulation){
	pauseSimulation();
	runSimulation();
	traceln("BEGIN EXIT");
	traceln("engineNumber: %d", ((RailcarForUnloading)train.getFirst()).engineNumber);
}
*/

((RailcarForUnloading)train.getHeadCar()).highlightCar(true, Color.green);
((RailcarForUnloading)train.getTailCar()).highlightCar(true, Color.red);

boolean trainIsMovingForward = ((RailcarForUnloading)train.getTailCar()).isForwardOnTrack(false);
/*
traceln("exit");
traceln("is Moving Forward %b", trainIsMovingForward);
traceln("forward is Enter  %b", forwardIsEnter);
traceln("isExiting  %b", trainIsMovingForward != forwardIsEnter);
*/
//train is exiting
if(trainIsMovingForward != forwardIsEnter ){
	//pauseSimulation();
//	traceln("exit success");
	//String time = formatTimeInterval(time());
	//traceln("%s logOBT %d %s %s", time, train.id, isEntering ? "ENTER" : "EXIT ", isWesternSide ? "WEST" : "EAST");
	if(isLocked){
	//	traceln("tracks are locked");
	}
	else {
	//	traceln("tracks are not locked");
	}
	
	isLocked = false;
	//traceln("lock released");
	if(!waitingTrainList.isEmpty()){
		String time = formatTimeInterval(time());
		traceln("NORTH LOG_OBT %s, %d: TRANSFER LOCK TO %d", time, train.id-1, waitingTrainList.get(0).id-1);
		//traceln("logOBT resuming OBT %d", pausedOBT.id);
		//traceln("train taking lock: %d", ((RailcarForUnloading)pausedTrainsAtDangerZone.get(0).getFirst()).engineNumber);
		if((isNorthBoundPaused && isNorthBound) || !(isNorthBoundPaused && isNorthBound)){
			waitingTrainList.remove(0).resumeTrain();
		}else if (isNorthBound){
			waitingTrainList.remove(0);
		}
		isLocked = true; //designate claimed true for resumedTrain that will not retrigger the entry positionsOnTrack
	}else{
		String time = formatTimeInterval(time());
		traceln("NORTH LOG_OBT %s, %d: RELEASE LOCK", time, train.id-1);
	}
		//if(doPauseSimulation) pauseSimulation();
}
/**
for(Train pausedTrain : pausedTrainsAtDangerZone){
	trace("%d ,", ((RailcarForUnloading)pausedTrain.getFirst()).engineNumber);
	traceln("END EXIT");
}
*/
return isLocked;

/*ALCODEEND*/}

boolean isForwardOnTargetTrack(Train train,RailwayTrack track)
{/*ALCODESTART::1796331468688*/
if(train.getTrack(true).equals(track) && train.getOrientation(true)
		|| train.getTrack(false).equals(track) && train.getOrientation(false))
{
	return true;	
}
return false;
/*ALCODEEND*/}

double getOffsetOnTrack(Train train,RailwayTrack track)
{/*ALCODESTART::1796331468690*/
if(train.getTrack(true).equals(track)){
	return train.getOffset(true, METER);
}
else if(train.getTrack(false).equals(track)){
	return train.getOffset(false, METER);	
}
error(String.format("getOffsetOnTrack | Train: %d | Neither head or tail track matches target", train.id));
return -1.0;
/*ALCODEEND*/}

boolean isTrainOccupyingOffset(Train train,RailwayTrack track,double offset)
{/*ALCODESTART::1796331468692*/
double minOffset=infinity;
double maxOffset=0.0;

if(train==null){
	error("null train");
}
if(track==null){
	error("null track");
}

train.highlightCar(0, true, Color.green);
train.highlightCar(train.size()-1, true, Color.red);
boolean isFrontOnTrack = train.getTrack(true).equals(track);
boolean isBackOnTrack = train.getTrack(false).equals(track);

RailCar firstCar = train.myGetCar(0);
RailCar lastCar  = train.myGetCar(train.size()-1);

ArrayList<Double> offsets = new ArrayList();
offsets.add(firstCar.getOffset(true, METER));
offsets.add(firstCar.getOffset(false, METER));
offsets.add(lastCar.getOffset(true, METER));
offsets.add(lastCar.getOffset(false, METER));
offsets.sort(null);//null tells to automatically sort low to high or alphabetically


traceln("\n==================");
traceln("targetTrack %s", track.getName());
traceln("targetOffset %f", offset);

List<RailwayTrack> occupiedTracks = train.getAllOccupiedTracks();
if(occupiedTracks.size()==1 && occupiedTracks.get(0).equals(track))
{
	if(offset > offsets.get(0) && offset < offsets.get(3)){
		traceln("Only occupying target track train ON offset\n");
		return true;
	}else{
		traceln("Only occupying target track train NOT ON offset\n");
		return false;	
	}
}

if(!isFrontOnTrack && !isBackOnTrack && occupiedTracks.contains(track)){
	traceln("Occupying entire track, but head and tail are not on it\n");
	return true;
}




if(isFrontOnTrack && isBackOnTrack && occupiedTracks.size()>1){

	if(offsets.get(1) < offset && offset < offsets.get(2)){
		traceln("Offset in empty middle between head and tail\n");
		return false;
	}
	traceln("Offset NOT in empty middle between head and tail\n");
	return true;
	
}

if(firstCar.getTrack(true).equals(track) && firstCar.getTrack(false).equals(track)){
	if(firstCar.getOffset(true) > firstCar.getOffset(false)){
		traceln("First Towards Beginning\n");
		return offset < firstCar.getOffset(true);
	}else{
		traceln("First Towards End\n");
		return offset > firstCar.getOffset(true);
	}
}else if(lastCar.getTrack(true).equals(track) && lastCar.getTrack(false).equals(track)){
	if(lastCar.getOffset(false) > lastCar.getOffset(true)){
		traceln("Last Towards Beginning\n");
		return offset < lastCar.getOffset(false);
	}else{
		traceln("Last Towards End\n");
		return offset > lastCar.getOffset(false);
	}
}

return false;
/**
train.getAllOccupiedTracks().size()==1 && train.getAllOccupiedTracks().get(0).equals(getTrack)
if(train.getTrack(true).equals(track) && train.getTrack(false).equals(track){
	return train.getOffset(true, METER) > offset && train.getOffset(false, METER) < offset;
}
else if(train.getTrack(true).equals(track) && !train.getTrack(false).equals(track){
	boolean getFrontOffset = train.myGetCar(0).getOffset(true, METER) > train.myGetCar(0).getOffset(false, METER)
	
	return train.getOffset(getFrontOffset, METER) > offset	
}
if(!train.getTrack(true).equals(track) && train.getTrack(false).equals(track){
	boolean getFrontOffset = train.myGetCar(train.size()-1).getOffset(true, METER) > train.myGetCar(train.size()-1).getOffset(false, METER)
	return train.getOffset(getFrontOffset, METER) < offset && train.getOffset(getFrontOffset, METER) < offset	
}

train.getTra
if(train.getTrack(true).equals(track) && train.getOrientation(true)
		|| train.getTrack(false).equals(track) && train.getOrientation(false))
{
	return true;	
}
return false;
**/
/*ALCODEEND*/}

boolean isAtDestination(Train agent)
{/*ALCODESTART::1796331468694*/
boolean b = (agent.getTrack(true) == targetTrack 
				&& (Math.abs(agent.myGetCar(0).getOffset(true, METER)-targetOffset) < .00001)
			)
			|| 
			(agent.getTrack(false) == targetTrack 
				&& (Math.abs(agent.myGetCar(agent.size()-1).getOffset(false, METER)-targetOffset) < .00001)
			);
if(debugMovement){
	traceln("\n+++++++++++");
	traceln(targetTrack.getName());
	traceln(targetOffset);
	traceln(agent.getTrack(true).getName());
	traceln(agent.myGetCar(0).getOffset(true, METER));
	traceln(agent.getTrack(false).getName());
	traceln(agent.myGetCar(agent.size()-1).getOffset(false, METER));
	traceln("isAtDestination: %b", b);
    traceln("[ROUTE DECISION] time_s="+time(SECOND)+" index="+routeTrackIndex+" reached="+b+" sameTrackTarget="+sameTrackTarget+" changed="+targetTrackChanged);
	traceln();
}
return b;

/*ALCODEEND*/}

boolean shouldMoveForward(Train agent,RailwayTrack targetTrack,double targetOffset)
{/*ALCODESTART::1796331468696*/
return (isForwardOnTargetTrack(agent, targetTrack) 
	&& targetOffset > getOffsetOnTrack(agent, targetTrack)
) ||
(!isForwardOnTargetTrack(agent, targetTrack) 
	&& targetOffset < getOffsetOnTrack(agent, targetTrack)
);
/*ALCODEEND*/}

