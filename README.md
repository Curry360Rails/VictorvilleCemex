# Victorville startup and five clinker jobs

Run the model normally. Set `runClinkerJobs=false` in Main additional class code for startup-only regression. Startup must pass 12 anchors, 305 unique cars and cargo checks before any worker is injected. Five jobs split 20 cars from the accessible front of the 100-car clinker consist, couple a single locomotive, load, park and decouple. Native assertions report each stage. Storage uses empty reachable tracks with room on either side of midpoint; if none exists the worker waits and retries. Worker remains in workerIdle after final drop.

Native AnyLogic compilation and execution have not been tested here. Pickup contact, native split output identity, storage accessibility and 20-car service footprint require runtime verification. Routing and startup assembly logic preserved.
