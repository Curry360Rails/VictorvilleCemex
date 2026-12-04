import java.util.*;
import java.io.Serializable;
/** Atomic authority policy. Resource names must represent physical conflict zones. */
public class TrafficPolicy implements Serializable {
 public static class Claim implements Serializable {
  public final String corridor; public final int direction; public final Set<String> zones;
  public Claim(String c,int d,Collection<String> z){if(d!=1&&d!=-1)throw new IllegalArgumentException("direction");corridor=Objects.requireNonNull(c);direction=d;zones=new HashSet<>(z);}
 }
 private final Map<String,Claim> active=new LinkedHashMap<>();
 public synchronized Set<String> blockers(String worker,Claim request){
  Set<String> result=new LinkedHashSet<>();
  for(Map.Entry<String,Claim> e:active.entrySet())if(!e.getKey().equals(worker)){
   Claim a=e.getValue();if((a.corridor.equals(request.corridor)&&a.direction!=request.direction)||!Collections.disjoint(a.zones,request.zones))result.add(e.getKey());
  }return result;
 }
 public synchronized boolean acquire(String worker,Claim request){if(!blockers(worker,request).isEmpty())return false;active.put(worker,request);return true;}
 public synchronized void release(String worker){active.remove(worker);}
 public synchronized void reset(){active.clear();}
 public synchronized int count(){return active.size();}
 public static boolean visitDay(String days,int day){for(String s:days.split(","))if(s.trim().equalsIgnoreCase(new String[]{"Mon","Tue","Wed","Thu","Fri","Sat","Sun"}[Math.floorMod(day,7)]))return true;return false;}
 public static int demandCars(double tons,double capacity){if(!Double.isFinite(tons)||tons<0||!Double.isFinite(capacity)||capacity<=0)throw new IllegalArgumentException("demand/capacity");return (int)Math.min(Integer.MAX_VALUE,Math.ceil(tons/capacity));}
}
