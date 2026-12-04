// Startup inventory only. Operational policy remains outside this module.
public boolean initializeInventory = true;
final List<Train> startupCompleted=new ArrayList<>();
static void checkDemo(boolean b,String name) { if(!b) throw new IllegalStateException(name); }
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
 if(startupIndex>=startupCounts.length){return;}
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
 for(int k=0;k<t.size();k++) RailCargo.setCargo(t.myGetCar(k),startupCommodity[startupIndex],startupLoaded[startupIndex]?118:0,118);
 startupCarsCreated+=t.size();
 traceln("[STARTUP CARGO] "+startupNames[startupIndex]+" cars="+t.size()+" amount="+t.myGetCar(0).cargo.amount);

}
void startupArrived(Train t){
 if(startupIndex>=startupCounts.length){return;}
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
   if(startupIndex==startupCounts.length){checkDemo(startupCarsCreated==305,"startup total");traceln("PASS startup: 305 cars in 12 consists");}
 }
}

