import java.util.*;
public class TrafficPolicyTests {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static TrafficPolicy.Claim c(int d,String z){return new TrafficPolicy.Claim("corridor",d,Arrays.asList(z));}
 public static void main(String[] args){TrafficPolicy p=new TrafficPolicy();check(p.acquire("A",c(1,"a")));check(p.acquire("B",c(1,"b")));check(p.acquire("C",c(1,"c")));check(!p.acquire("D",c(-1,"d")));check(!p.acquire("D",c(1,"b")));check(p.count()==3);p.release("A");check(p.acquire("D",c(1,"a")));p.reset();check(p.count()==0);check(p.acquire("D",c(-1,"d")));check(TrafficPolicy.visitDay("Mon, Fri",4));check(!TrafficPolicy.visitDay("Mon, Fri",1));check(TrafficPolicy.demandCars(119,118)==2);check(TrafficPolicy.demandCars(0,118)==0);System.out.println("PASS 13 policy assertions");}
}
