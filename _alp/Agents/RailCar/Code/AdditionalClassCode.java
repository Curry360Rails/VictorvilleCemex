// Each physical car owns its cargo for its entire lifetime.
// No static registry is needed; recoupling does not change this record.
public final RailCargo.State cargo = new RailCargo.State("", 0, 118);

// Shared contract used by RailCargo and the standalone test fixture.
public RailCargo.State getCargoState() {
    return cargo;
}

private static final Map<String, Color> commodityColors =
    Map.ofEntries(
        Map.entry("clinker", new Color(160, 105, 65)),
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
