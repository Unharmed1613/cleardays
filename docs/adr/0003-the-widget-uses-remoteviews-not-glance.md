# The widget uses RemoteViews, not Glance

Glance would let us write the widget in Compose like the rest of the app. But Glance 1.2.0 brings WorkManager along, and with it permissions in the manifest that cleardays does not need, the network state among them. The app promises to get by with two permissions, notifications and starting after a restart. So the widget is made of `RemoteViews`, which are part of Android, with two XML layouts.

## A new day

The widget has to change at midnight. We set an inexact alarm with a window of ten minutes that does not wake the phone: a sleeping phone shows the widget to nobody, and the alarm comes as soon as it wakes up. To change on the minute, the app would need the right to exact alarms, which Google Play restricts to alarm clocks and calendars.

## Consequences

- Colors, sizes and texts are set by hand in `WidgetViews.kt`; Compose components cannot be reused.
- While the phone is awake, the widget may show the old day for up to ten minutes after midnight. The app itself changes at midnight.
