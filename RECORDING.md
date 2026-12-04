# Recording scenarios
Before running, edit Main > Additional class code > recordingScenario. Restart between runs. Start Windows screen recording manually. Default preserves the five-cut regression.

- CLINKER_REGRESSION: original five-cut scenario.
- INVENTORY: startup assembly only, for aerial and storage views.
- CLINKER_ROUND_TRIP: retrieve, load, unload at river, store empty. Default one cut; set recordingCarLimit and recordingCutMax as needed. Not continuous circulation.
- CEMENT_LOADING: retrieve available empty cement, load, store. Default up to 20 cars total.
- STORAGE_WAIT: deliberately force storage unavailable after loading. Illustrative constraint only, not measured capacity.

Watch [SCENARIO START], existing job/route diagnostics, PASS task complete and [SCENARIO COMPLETE]. Inventory and forced wait are intentionally nonterminating. Existing native assertions remain active. Round trip additionally checks unload count and empty parked cars. Native runtime not tested here. Mainline, aggregate and concurrent conflict scenarios are not implemented in this revision; no aggregate marker was found in the supplied layout. No changes to routing or service modules. Git history omitted from delivery archive; apply over your working tree without deleting assets or .git.
