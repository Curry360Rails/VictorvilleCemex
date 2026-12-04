# Victorville native AnyLogic operating prototype

Open `test3D.alpx` with its `_alp` directory intact. The source archive did not include the external 3D assets; retain your existing local assets. This is an edited AnyLogic split-format model, not a separate Java simulation. The native flowchart is in Main near the existing source and movement blocks. The dispatcher is in Main > Additional class code and the `demoDispatch` cyclic event.

## Run and debug

1. Build the model in AnyLogic 8.9.10. The AnyLogic compiler/runtime is not available in the authoring environment, so build and movement validation remain required.
2. Run the Simulation experiment. The dispatcher starts automatically, issuing native trains via `source0.inject(1)`.
3. Watch the console and Main's `demo*` fields. The first job is a 20-car clinker set plus a locomotive. A second job will not move until the first reaches storage or departs.
4. For a physical split/rejoin test, set `demoUseCoupling = true` in Main Additional class code. This branch uses `CoupleDecouple` in decouple mode and another instance in couple mode, holding both native sections in adjacent positions on the same track. It is disabled by default because the exact split/rejoin behavior cannot be validated here. It does not send the locomotive away and retrieve it with a different locomotive.
5. `demoStorageLimit` sets the nominal storage cap. The allocator additionally requires sufficient track length and reserves one track per consist. It excludes the inner and outer operating loops. Storage is conservative, not optimized packing.

## Native operating flow

TrainSource -> TrainAutoMove -> service / storage / departure selector. Service uses the existing TrainLoadUnload block, then returns to TrainAutoMove. Storage uses a native Delay and resumes the same train with stopDelay when its hold expires. The optional split/rejoin branch uses two native delays and CoupleDecouple. Departure uses TrainDispose. Three clinker consists persist and circulate. Coal arrivals are represented as six cuts totaling 110 cars rather than physically splitting a full arriving unit train. BNSF manifest sorting and aggregate unit-train assembly are likewise abstracted into arriving cuts. Interchange track assignments (osmRail0119 and osmRail0023) are provisional.

## Assumptions and limitations

- All moving trains share one dispatch token because TrainAutoMove maintains mutable route state. Queue delay is a proxy for contention, not a detailed simultaneous movement conflict analysis.
- Cement uses four-car cuts because the marked loading track is short. Aggregate loading uses loadNorthPlantOther on osmRail0155, the eastern side of the teardrop loop. Verify the station assignment and all service directions in the actual model.
- The native loading block is configured for stopped loading/unloading, 1416 short tons/hour (5 minutes per 118-ton car). Other parameters are illustrative.
- Coal holding 14 days, cement holding 7 days, aggregate holding 4 days are illustrative. Actual departure times depend on dispatcher availability; there is no strict BNSF evening pickup gate yet.
- No storage overflow train is silently created; a refused storage request bypasses the hold and is counted. For persistent clinker, the next cycle starts instead.
- The seven-day run configuration is illustrative. A longer run is needed to observe coal and seasonal cement retrieval.
- No AnyLogic build or runtime test has been performed. XML parsing and connector endpoint consistency were checked. Native library API signatures, generated generic substitutions, station alignment, and routing through acute switches still require runtime validation.
