Startup assembly test
=====================

One anchor is generated at each named position. Additional strings are generated on single tracks in nearest-first order, one at a time, and move to the exposed rear of the anchor. The anchor is released from the holding delay into coupling input 1; the moving string enters input 2. The merged train returns to the holding delay. Worker jobs remain disabled. The two long consists use explicit continuation tracks inferred from geometry; verify these in AnyLogic. The 100-car string fits on its anchor track. Runtime assertions check counts, cargo and anchor position; timeout detects stalled coupling. Native coupling and exact endpoint behavior have not been tested in AnyLogic. The holding delay output is temporarily dedicated to startup assembly, not regular worker pickup.

Place all PNG image assets in the 2d/ folder beside test3D.alpx. Keep 3D assets in their existing locations.
