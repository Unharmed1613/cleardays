# Contact birthdays are stored events that follow their contact

A birthday from the phone's contacts is an ordinary event in our own table, with a link to its contact. We compare the two again and again instead of reading the contacts each time the list shows. Only a stored event can keep what the user adds in cleardays (color, note, unit, reminders, pin), and widgets and reminders work without asking for contacts, even after the permission is taken away.

The comparison is one pure function in `core`, `followContacts`. It never deletes. When a contact is gone, its birthday goes to the archive; when the contacts cannot be read, nothing changes at all.

## Finding a contact again

Android's contact ids and lookup keys both change, for example when contacts are linked, renamed or synced to a new phone. So a birthday is matched by its key first, then by asking Android where the old key leads, then by the same name and date. Last, a birthday the user has entered by hand is taken over when name, day and month fit and no year would be lost. The link remembers that it was the user's own: when the contact goes or the feature is switched off, such a birthday only loses the link and stays.

## Noticing changes

A job of Android's `JobScheduler` waits for changes to the contacts, also while the app is closed. It needs neither WorkManager nor another permission (see ADR 0003). Such a job is good for one change only: each run schedules the next one in place of finishing, and a restart of the phone means scheduling it anew.

## Consequences

- Switching the feature off hides the birthdays that came from contacts but keeps them stored, names included, so that nothing the user added is lost.
- With Google backup turned on in Android, the stored names are part of that backup until cleardays has its own.
- `READ_CONTACTS` is the third permission. From target API 37 on, Google Play wants a declaration for it.
