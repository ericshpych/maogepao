# 空间陪伴实验：手动停靠和自由模式

独立 QA 包 `io.github.ericshpych.maogepao.spaceqa`，基于 2.0 候选 `26f530f`。不发布、不覆盖原有陪伴测试包。

## SDK 6.3.4 能力边界

PICO 6.3.x API reference: `PlacementContext.containers` is the list of containers in **the current spatial app**. `Placement` sets initial placement relative to an anchor container when a new window is created. `ContainerProxy` exposes id, tag and state, not a cross-app pose. `WindowContainerParamsUpdater` exposes caption, resize restriction, volume base and material settings, not external-window transforms. `LocalSpatialContainerStateManager` is scoped to the current container. [Declare WindowContainer](https://developer.picoxr.com/document/spatial-sdk/register-window-containers/), [Shared/Full Space](https://developer.picoxr.com/document/spatial-sdk/learn-about-spatial-containers-and-space-states/), [Spatial anchor](https://developer.picoxr.com/document/spatial-sdk/spatial-anchor/).

No public API for binding an independent Shared Space window to a different application's frame was found. This is not a proof that the OS cannot implement it. ADB debugging information is not an app API. No hidden APIs, usage access, accessibility surveillance, screen recording or new permissions.

## Current prototype

Move the pet's own system window next to the desired stream window. Long-press pet → 空间陪伴 · 停靠 / 自由 → 靠左 / 自由 / 靠右 → 返回设置. Selection takes effect immediately. Use 取消 to close settings without changing pairing. Left/right mode narrows patrol around a local perch (44dp from the center, radius 20dp); free mode retains the original ±72dp. All four skins retain their gait profile, and incoming notification interruption returns to the chosen local perch without moving the system window. Mode persists; external-window position is not stored or inferred. Right/left refer to the pet's own window, not the stream.

## Next capability gated on public platform support

True attach requires a public, permissioned provider for target-window identity and pose/bounds, lifecycle/change events, and a non-focus-stealing move API for the pet host. Then use proximity entry/exit with hysteresis, follow only while bound, drop to free on deliberate removal, missing anchor or policy denial. Never snap to screen center. Until these exist, call the mode **manual perch**, not auto-attach.

## Acceptance

- `-PmaopaoSpaceQa=true :app:testDebugUnitTest :app:assembleDebug`; check separate package identity.
- Move own window near stream, switch all three modes and all four skins. Confirm dock radius smaller, free restores original, notification readable at chosen perch, no focus reclaim or new window.
- Restart and verify saved preference; no cross-app follow claim. Validate on hardware when user is not using it.
