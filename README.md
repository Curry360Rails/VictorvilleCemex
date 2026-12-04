# Victorville authoritative working baseline

Open test3D.alpx in AnyLogic. Restore your existing 2d and 3d asset directories alongside the model.

Baseline: Victorville_demo_dispatch_fix(1).zip, selected to retain the demonstrated four-job sequence, startup inventory, overlays and storage allocator. Original-first integration and generated Java are reference inputs, not replacement compiled sources. The generated TrainAutoMove uses toPixels on a metre input; the editable baseline already removes this conversion. Routing now rejects invalid metre offsets before A*. CoupleDecouple refreshes its decoupling direction on entry to its native decoupling block.

The existing five-job controller and native split/pickup/drop blocks remain as a compatibility demonstration. They are not the intended final architecture. Generic local/mainline dispatch and staging remain unfinished. Future work should configure TrainAutoMove, CoupleDecouple and TrainLoadUnload from per-train jobs and manifests, preserving the localized clearance and direction fixes.

Validation: 14 standalone clearance/direction checks passed; all XML parsed. No native AnyLogic compilation or simulation was possible here. Fifth-job completion remains unverified. No repository changes.
