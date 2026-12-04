# Original-first integration

Baseline: og shite(1).zip. Donor: latest patch(1).zip.

## Integrated
- Original Main layout, seven load/unload instances, source0, existing movement/coupling instances, rail network, model resources and experiment retained.
- AStarIsBorn and RailwayAStarProvider: metre/model-unit conversion, occupied interval checks, multi-track reversal clearance, rejection/replanning when clearance cannot be found.
- TrainAutoMove: existing block topology and function IDs retained; direction continuity, clearance endpoint and destination checks imported. Blanket unexpected-contact exceptions removed to preserve intentional coupling.
- CoupleDecouple: corrected stale package and generic type reference only.
- Main: isolated startup inventory flow using native TrainSource, existing TrainAutoMove and CoupleDecouple types, manual parking delay and cyclic event. No Main.Job dependency. Explicit continuation paths retained from donor for the 13- and 58-car strings. initializeInventory defaults true; set false to disable. Original startup code retained. Inventory target is 305 cars in 12 consists.

## Left behind
- Main's legacy demo job policy, five sequential clinker jobs, worker dispatcher, split/pickup/drop-specific native blocks, watchdog, and job phase state. No operational dispatch or staging policy added; original Main had unconnected operational blocks.
- Storage allocator (free intervals, multi-segment storage, loop reservation, intentional waiting), useful candidate for a future facility-level decision helper; not a prerequisite for startup or routing.
- Train.currentJob and overlayId, RailCar overlays, timing UI, load/unload presentation estimates, Main overlay refresh and timing controls.
- Donor Main rail geometry/presentation changes, model resource changes, experiment changes, dataset timing changes, and other AOC metadata changes.
- Donor startup-to-clinker handoff and additional startup regression routine; startup count, cargo and anchor assertions remain.

## Verification and limitations
- Both standalone Java test harnesses compiled and ran: 14 checks passed. These are stub tests, not native AnyLogic integration tests.
- XML parsed successfully. Native AnyLogic compile/run not available. Startup continuation paths were copied from donor and not physically verified on original geometry. Check native source placement, contact/coupling and multi-track reverse movement first. Original unconnected blocks remain unconnected. Routing interval checks do not fully model other multi-track consists. Clearance search chooses first eligible extension, not a globally optimal or reserved path. No guarantee against concurrent occupation changes.
- No repository changes or commits.
