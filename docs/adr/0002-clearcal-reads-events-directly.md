# clearcal reads events directly, cleardays never writes to the calendar

cleardays events are to appear in clearcal. clearcal will read them through a read-only interface that cleardays offers on the same phone, so cleardays can keep its promise to only read calendars and never write to them. Contact birthdays and countdowns linked to a calendar appointment are not offered, because clearcal already shows both from their source.

## Considered Options

- **A local "cleardays" calendar in Android's calendar store**, as clearcal does for holidays. Every calendar app would have shown the events without changes, but cleardays would need write access to the calendar.

## Consequences

- Other calendar apps do not see cleardays events, and clearcal has to add support for the interface.
- cleardays sends the reminders by default. clearcal may offer its own as an opt-in, so the user decides which app notifies.
