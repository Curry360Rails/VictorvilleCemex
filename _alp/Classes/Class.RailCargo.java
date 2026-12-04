import java.io.Serializable;
import java.lang.reflect.InvocationTargetException;
import java.util.*;

/** Cargo follows car identity, independently of train order and movement blocks. */
public class RailCargo implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final double EPS = 1e-8;
    /** Persistent runtime cargo record for one physical vehicle. */
    public static class State implements Serializable {
        private static final long serialVersionUID = 1L;
        public String commodity;
        public String intendedCommodity;
        public double amount, capacity;
        public boolean serviceable = true;
        public int loads, dumps;
        public State(String commodity, double amount, double capacity) {
            positive(capacity, "Car capacity");
            if (!Double.isFinite(amount) || amount < 0 || amount > capacity)
                throw new IllegalArgumentException("Cargo amount must be between zero and capacity");
            if (amount > EPS) requireCommodity(commodity);
            this.commodity = amount > EPS ? commodity.trim() : "";
            this.intendedCommodity = commodity == null ? "" : commodity.trim();
            this.amount = amount; this.capacity = capacity;
        }
    }
    /** Storage grouping distinguishes intended empty commodity from actual full cargo. */
    public static String storageKey(State s) {
        if (!s.serviceable) return null;
        boolean empty=s.amount<=0.001;
        if (!empty && Math.abs(s.amount-s.capacity)>0.001) return null;
        String c=empty?s.intendedCommodity:s.commodity;
        if(c==null || c.trim().isEmpty())return null;
        c=c.trim().toLowerCase(Locale.ROOT);
        if(c.equals("petcoke") || c.equals("coke"))c="coal";
        return c+(empty?":empty":":full");
    }
    /** Read the state owned by the physical railcar, never a global registry. */
    public static State state(Object car) {
        if (car == null) throw new IllegalArgumentException("Null railcar");
        Object result = call(car, "getCargoState", new Class<?>[0]);
        if (!(result instanceof State))
            throw new IllegalArgumentException("Railcar must provide a non-null RailCargo.State");
        return (State) result;
    }
    /** Initialize the car-owned record at creation, not on each station visit. */
    public static void setCargo(Object car, String commodity, double amount, double capacity) {
        State next = new State(commodity, amount, capacity);
        State current = state(car);
        // Keep the same record identity; reset the fields just as initialization did before.
        current.commodity = next.commodity;
        current.intendedCommodity = next.intendedCommodity;
        current.amount = next.amount;
        current.capacity = next.capacity;
        current.serviceable = next.serviceable;
        current.loads = next.loads;
        current.dumps = next.dumps;
    }
    /** Exclude traction vehicles from commodity service. */
    public static void setLocomotive(Object car) {
        State s = state(car); s.serviceable = false;
    }
    public static String requireCommodity(String s) {
        if (s == null || s.trim().isEmpty()) throw new IllegalArgumentException("Set a nonempty commodity");
        return s.trim();
    }
    public static void positive(double n, String label) {
        if (!Double.isFinite(n) || n <= 0) throw new IllegalArgumentException(label + " must be finite and positive");
    }
    /** Determine eligible cargo quantity (US short tons) without mutating cargo. */
    public static double required(State s, String commodity, boolean loading) {
        commodity = requireCommodity(commodity);
        if (!s.serviceable) return 0;
        if (s.amount > EPS && !commodity.equals(s.commodity)) return 0;
        return loading ? Math.max(0, s.capacity - s.amount) : Math.max(0, s.amount);
    }
    /** Uses the public generated train API without tying the block to a custom Train class. */
    public static Object call(Object object, String method, Class<?>[] types, Object... args) {
        try { return object.getClass().getMethod(method, types).invoke(object, args); }
        catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException)cause;
            throw new IllegalStateException("Train API failed: " + method, cause);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalArgumentException("Agent must be a Rail Library train/car with public " + method, ex);
        }
    }
    public static double number(Object o, String method) {
        return ((Number)call(o, method, new Class<?>[0])).doubleValue();
    }
    public static Object car(Object train, int i) {
        return call(train, "getCar", new Class<?>[]{int.class}, i);
    }
    public static Object side(Object train, String method, boolean front) {
        return call(train, method, new Class<?>[]{boolean.class}, front);
    }
    public static void speed(Object train, double value) {
        call(train, "setSpeed", new Class<?>[]{double.class}, value);
    }
    /** One physical interval, with initial cargo and monotonic applied quantity. */
    public static class Step implements Serializable {
        private static final long serialVersionUID = 1L;
        public final Object car;
        public final State state;
        public final double length, before, initial, quantity;
        public double applied;
        public Step(Object car, double length, double before, String commodity, boolean loading) {
            positive(length, "Car length");
            this.car = car; this.state = state(car); this.length = length; this.before = before;
            this.initial = state.amount; this.quantity = required(state, commodity, loading);
        }
        public double center() { return before + length / 2; }
        public double end() { return before + length; }
        /** Apply only incremental progress; repeated calls are idempotent. */
    public double apply(double fraction, String commodity, boolean loading) {
            if (!Double.isFinite(fraction)) throw new IllegalArgumentException("Nonfinite progress");
            double next = quantity * Math.max(0, Math.min(1, fraction));
            next = Math.max(applied, next);
            double delta = next - applied;
            applied = next;
            state.amount = Math.max(0, Math.min(state.capacity, initial + (loading ? next : -next)));
            if (next > EPS) { state.commodity = state.amount > EPS ? commodity : ""; state.intendedCommodity = commodity; }
            return delta;
        }
    }
    /** Ordered service steps and safe crawl speed for one train visit. */
    public static class Plan implements Serializable {
        private static final long serialVersionUID = 1L;
        public final ArrayList<Step> steps = new ArrayList<Step>();
        public final String commodity;
        public final boolean loading, rolling, forward;
        public final double rate, length, speed;
        public final int eligible;
        public int index;
        /** Build in travel order; retain every physical interval in rolling mode. */
    public Plan(Object train, String commodity, boolean loading, boolean rolling,
                    boolean forward, double tph, double requestedSpeed, double maxAutoSpeed) {
            this.commodity = requireCommodity(commodity);
            this.loading=loading; this.rolling=rolling; this.forward=forward;
            positive(tph,"Transfer rate (short tons/hour)"); positive(maxAutoSpeed,"Approach speed (m/s)");
            if (!Double.isFinite(requestedSpeed) || requestedSpeed < 0)
                throw new IllegalArgumentException("Crawl speed must be zero (automatic) or positive");
            rate=tph/3600;
            int n=(int)number(train,"size"), count=0; double d=0, safe=Double.POSITIVE_INFINITY;
            for(int k=0;k<n;k++) {
                Object car=car(train,forward?k:n-1-k);
                Step step=new Step(car,number(car,"getLength"),d,this.commodity,loading);
                d+=step.length;
                if(step.quantity>EPS) { count++; safe=Math.min(safe,step.length*rate/step.quantity); }
                if(rolling || step.quantity>EPS) steps.add(step);
            }
            length=d; eligible=count;
            speed=requestedSpeed>0?requestedSpeed:Math.min(maxAutoSpeed,safe);
            if(rolling && count>0 && speed>safe+EPS)
                throw new IllegalArgumentException("Crawl speed exceeds transfer capacity; use automatic speed or <= " + safe + " m/s");
        }
        /** True only after all planned steps have been committed. */
    public boolean done() { return index>=steps.size(); }
        public Step current() {
            if(done()) throw new IllegalStateException("No car remaining");
            return steps.get(index);
        }
        /** Leading-end target from station offset and signed car geometry. */
    public double target(double station, int sign, boolean end) {
            Step s=current(); return station+sign*(end?s.end():s.center());
        }
        /** Require sufficient track beyond the service point for the consist. */
    public void validateFootprint(double station, int sign, double trackLength) {
            if(!Double.isFinite(station) || !Double.isFinite(trackLength) || station<0 || station>trackLength ||
               station+sign*length<0 || station+sign*length>trackLength)
                throw new IllegalArgumentException("Service track needs a full train length beyond the station in the movement direction");
        }
    }
}
