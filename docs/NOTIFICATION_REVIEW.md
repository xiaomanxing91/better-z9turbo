# Notification Surface Review

## Scope

This review covers the traditional View layer of OriginOS 6 SystemUI on the
current Android 16 target. It is an offline code review only. No notification
hooks were added and no device behavior was changed.

## Current project coverage

`MainHook` currently registers hooks for status bar icons, QS headers, the
control center panel, battery views, network views, and optional shade motion.
There are no hooks for:

- `com.android.systemui.statusbar.notification.row.ActivatableNotificationView`
- `com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout`
- `com.android.systemui.statusbar.StatusBarIconView` notification branches
- `NotificationPanelView` or `NotificationShadeWindowView`

The existing `StatusBarIconView` hooks explicitly skip views whose
`getNotification()` is non-null. That protects notification icons from the
custom home-status glyph drawing path.

## Recommended order

1. Observe-only instrumentation for notification row attach, layout, and
   visibility. Log class names and measured bounds once per class loader.
2. Add a separate `NotificationStyle` helper that only changes a row's
   outline provider and clipping after the row has valid dimensions.
3. Add stack spacing and horizontal inset changes through
   `NotificationStackScrollLayout` layout callbacks only after screenshots
   confirm the native row hierarchy.
4. Treat heads-up notifications and lock-screen notifications as separate
   states. Do not reuse expanded shade geometry for either state.

## Low-risk candidate

The safest first visual change is a per-row rounded outline on
`ActivatableNotificationView` after `onLayout`, guarded by:

- exact class-name match
- `width > 0` and `height > 0`
- a tag to ensure the outline provider is installed once
- no change to click, swipe, expansion, or dismiss listeners

The background itself should remain native during the first pass. Replacing
the background drawable can break notification action buttons, remote-input
fields, contrast handling, and heads-up elevation.

## Main risks

- OEM builds may rename or relocate the row and stack classes.
- Notification rows can be recreated during a single expansion, so state must
  be attached to the View instance and released on detach.
- `ExpandableOutlineView` already owns clipping and outline behavior. A second
  outline hook can interfere with swipe translation, roundness interpolation,
  or dismiss animations.
- `NotificationStackScrollLayout` participates in touch, over-scroll, and
  shelf geometry. Direct child repositioning can create gesture regressions.
- Binder-created icon containers are not reliably handled by constructor hooks.
  `StatusBarIconView` remains the safer icon-level observation point.
- Heads-up, ambient, lock-screen, and split-shade layouts may use different
  parents and dimensions.

## Acceptance matrix for the first device pass

- one ordinary notification
- two notifications with different app icons
- expanded notification with action buttons
- swipe-to-dismiss and swipe cancellation
- heads-up appearance and timeout
- notification shade collapse and reopen
- lock screen notification visibility
- dark and light wallpaper/background
- rotation if the device permits it

The first implementation should be limited to a rounded outline and native
background retention. Blur, custom shadows, stack reordering, and notification
content replacement should wait until this matrix passes.
