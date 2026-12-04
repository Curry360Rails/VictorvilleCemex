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

// Presentation-only state. First car represents the current consist.
public boolean overlayVisible=false;
public void hideTrainOverlay() { overlayVisible=false; trainOverlay.setVisible(false); }
public void refreshTrainOverlay(Train train,double zoom,double multiplier,String timing,boolean expanded,double[] slot) {
    int engines=0;
    Map<String,int[]> counts=new TreeMap<>();
    for(int i=0;i<train.size();i++) {
        RailCar car=train.myGetCar(i);
        if(car.isEngine) {engines++;continue;}
        String c=car.cargo.commodity==null?"":car.cargo.commodity.trim().toLowerCase(java.util.Locale.ROOT);
        if(c.equals("petcoke")||c.equals("coke")) c="coal";
        if(c.isEmpty()) c="empty";
        int[] n=counts.computeIfAbsent(c,k->new int[2]);
        n[car.cargo.amount>0?0:1]++;
    }
    String key=counts.size()==1?counts.keySet().iterator().next():"mixed";
    Color color=Color.GRAY;
    switch(key) {
        case "coal": color=new Color(69,69,69);break;
        case "clinker": color=new Color(197,141,69);break;
        case "cement": color=new Color(114,159,207);break;
        case "aggregate": color=new Color(101,155,101);break;
    }
    String manifest=""; int loaded=0,empty=0;
    for(Map.Entry<String,int[]> e:counts.entrySet()) {
        int[] n=e.getValue(); loaded+=n[0];empty+=n[1];
        manifest+=(manifest.isEmpty()?"":" | ")+e.getKey()+" "+n[0]+"/"+n[1];
    }
    String action="Waiting";
    if(train.currentJob!=null) {
        switch(train.currentJob.action) {
            case 1: action="Load";break; case 2: action="Unload";break;
            case 4: action="Storage";break; case 5: action="Interchange";break;
            case 6: action="Waiting for storage";break;
            default: action="Job "+train.currentJob.action;
        }
        if(train.currentJob.track!=null) action+=" > "+train.currentJob.track.getName();
    }
    String line="T"+train.overlayId+": "+engines+"L"+(manifest.isEmpty()?"":" | "+manifest);
    if(line.length()>42) line=line.substring(0,39)+"...";
    trainDescription.setText(expanded?line+"\n"+action+(timing.isEmpty()?"":"\n"+timing):"T"+train.overlayId+" "+loaded+"/"+empty);
    trainMarker.setFillColor(color);
    trainOverlay.setScale(40.0*multiplier/Math.max(zoom,0.001));
    trainOverlay.setRotation(-getRotation());
    trainBackdrop.setVisible(slot!=null); trainDescription.setVisible(slot!=null);
    if(slot!=null) {
        trainBackdrop.setX(slot[0]); trainBackdrop.setY(slot[1]);
        trainBackdrop.setWidth(expanded?248:86); trainBackdrop.setHeight(expanded?58:20);
        trainDescription.setX(slot[0]+4); trainDescription.setY(slot[1]+3);
    }
    overlayVisible=true; trainOverlay.setVisible(true);
}
