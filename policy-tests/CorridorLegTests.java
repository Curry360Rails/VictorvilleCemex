public class CorridorLegTests {
 static void eq(double a,double b){if(Math.abs(a-b)>1e-8)throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  eq(TrafficPolicy.limitLeg(1,100,400,600,750,1050,30),600);
  eq(TrafficPolicy.limitLeg(1,100,400,900,750,1050,30),720);
  eq(TrafficPolicy.limitLeg(-1,750,1050,500,100,600,30),630);
  eq(TrafficPolicy.limitLeg(1,750,1050,1250,100,600,30),1250);
  boolean rejected=false;try{TrafficPolicy.limitLeg(1,100,400,600,350,700,30);}catch(IllegalStateException e){rejected=true;}if(!rejected)throw new AssertionError();
  // Three trains receive nonoverlapping swept intervals in one dispatch tick.
  double a=TrafficPolicy.limitLeg(1,1400,1700,1900,750,1050,30);
  double b=TrafficPolicy.limitLeg(1,750,1050,1250,1400,a,30);
  double c=TrafficPolicy.limitLeg(1,100,400,600,750,b,30);
  eq(a,1900);eq(b,1250);eq(c,600);
  System.out.println("PASS: 8 corridor leg assertions");
 }
}
