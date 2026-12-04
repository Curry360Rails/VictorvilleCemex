// Each physical car owns its cargo for its entire lifetime.
// No static registry is needed; recoupling does not change this record.
public final RailCargo.State cargo = new RailCargo.State("", 0, 118);

// Shared contract used by RailCargo and the standalone test fixture.
public RailCargo.State getCargoState() {
    return cargo;
}

private static final Map<String, Color> commodityColors =
    Map.ofEntries(
        Map.entry("coal",      new Color(40, 40, 40)),
        Map.entry("coke",      new Color(90, 90, 90)),
        Map.entry("cement",    new Color(200, 195, 180)),
        Map.entry("limestone", new Color(230, 225, 200)),
        Map.entry("sand",      new Color(210, 180, 120)),
        Map.entry("gravel",    new Color(140, 130, 120)),
        Map.entry("iron ore",  new Color(160, 65, 40)),
        Map.entry("grain",     new Color(220, 180, 50)),
        Map.entry("crude",     new Color(100, 60, 30)),
        Map.entry("diesel",    new Color(60, 130, 180)),
        Map.entry("empty",     new Color(190, 190, 190))
    );

public Color getCargoColor() {
    if (cargo.amount <= 0)
        return commodityColors.get("empty");

    return commodityColors.getOrDefault(
        cargo.commodity.trim().toLowerCase(),
        Color.GRAY
    );
}

// Presentation-only state. The first car represents the entire current consist.
public boolean overlayVisible = false;
public void hideTrainOverlay() {
    overlayVisible = false;
    trainOverlay.setVisible(false);
}
public void refreshTrainOverlay(Train train, double zoom, double multiplier, String timing) {
    int loaded=0, empty=0, engines=0;
    double tons=0;
    Map<String,Integer> manifest = new TreeMap<String,Integer>();
    for(int i=0;i<train.size();i++) {
        RailCar car=train.myGetCar(i);
        if(car.isEngine) { engines++; continue; }
        if(car.cargo.amount<=0) { empty++; continue; }
        loaded++; tons+=car.cargo.amount;
        String c=car.cargo.commodity.toLowerCase(java.util.Locale.ROOT);
        if(c.equals("petcoke") || c.equals("coke")) c="coal";
        manifest.put(c,manifest.getOrDefault(c,0)+1);
    }
    String commodity=manifest.size()==1?manifest.keySet().iterator().next():manifest.isEmpty()?"empty":"mixed";
    String job=train.currentJob==null?"Unassigned":train.currentJob.commodity;
    String colorKey=commodity.equals("empty")?job:commodity;
    Color color=Color.GRAY;
    switch(colorKey) {
        case "coal": color=new Color(69,69,69); break;
        case "clinker": color=new Color(197,141,69); break;
        case "cement": color=new Color(114,159,207); break;
        case "aggregate": color=new Color(101,155,101); break;
    }
    String action="Waiting";
    if(train.currentJob!=null) {
        switch(train.currentJob.action) {
            case 1: action="Loading job"; break;
            case 2: action="Unloading job"; break;
            case 4: action="Storage job"; break;
            case 5: action="Interchange job"; break;
            case 6: action="Waiting for storage"; break;
        }
    }
    String detail=manifest.toString();
    if(detail.length()>33) detail=detail.substring(0,30)+"...";
    trainDescription.setText("Train "+train.id+" | "+job+"\n"+engines+" loco | "+loaded+" loaded | "+empty+" empty\n"+String.format(java.util.Locale.ROOT,"%,.0f tons | %s",tons,detail)+"\n"+action+(timing.isEmpty()?"":"\n"+timing));
    trainMarker.setFillColor(color);
    // RailCar uses 10 px/m; Main uses 0.25 px/m.
    double ratio=40.0;
    trainOverlay.setScale(ratio*multiplier/Math.max(zoom,0.001));
    trainOverlay.setRotation(-getRotation());
    overlayVisible=true;
    trainOverlay.setVisible(true);
}
