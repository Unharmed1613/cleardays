# cleardays

A plain Android app that keeps important days in view: how long until, how long since, and whose birthday is next. It works offline, apart from a **Backup** to a cloud the user has connected, and only ever reads contacts and calendars.

## Events

**Event**:
One important day the user keeps in cleardays. It is exactly one of **Countdown**, **Days since**, **Birthday** or **Anniversary**.
_Avoid_: entry, item, Termin (in code)

**Countdown**:
An **Event** that counts down to one date in the future.
_Avoid_: timer, deadline

**Days since**:
An **Event** that counts up from one date in the past.
_Avoid_: counter, streak, count-up

**Birthday**:
A yearly **Event** for a person, with the age they turn when the birth year is known.

**Anniversary**:
A yearly **Event** that is not a person's **Birthday**, with the number of years since the original date.
_Avoid_: Jahrestag (in code), recurring event

**Archive**:
Where a **Countdown** goes the day after its date, unless it carries on as **Days since**, and a **Contact birthday** whose contact is gone, unless the user entered it by hand. Nothing leaves it on its own.
_Avoid_: trash, history

## Counting

**Original date**:
The date the user entered for an **Event**. Every count and every repeat is computed from it, never from the previous repeat.
_Avoid_: base date

**Occurrence**:
One dated repeat of a yearly **Event**.
_Avoid_: instance

**Unit**:
What an **Event** is counted in: days, weeks, months or years, always shown with the remainder.
_Avoid_: format, scale

**Count the first day**:
The choice, per **Days since**, to call the **Original date** day 1 instead of day 0.
_Avoid_: inclusive mode

**Milestone**:
A round number of days or years the user picked for an **Event** to be told about, such as 1,000 days.
_Avoid_: goal, achievement

## Showing

**Section**:
A heading in the list that groups **Events**. From top to bottom: **Pinned**, then by how near they are today, this week (the next seven days) and later, then **Days since**.
_Avoid_: category

**Pinned**:
What an **Event** is that the user wants to see first. It stands in a **Section** of its own above today, and only there.
_Avoid_: favorite, starred

**Widget**:
Shows one **Event** on the home screen.
_Avoid_: tile, gadget

**Category**:
A label the user gives an **Event**, such as family, travel or work.
_Avoid_: section, tag, folder

**Reminder**:
A notification for an **Event**, on the day itself or a chosen number of days before.
_Avoid_: alarm, alert

## Coming from the phone

**Contact birthday**:
A **Birthday** read from the phone's contacts that keeps following its contact. One the user entered by hand can become one, too; it stays when its contact goes.
_Avoid_: imported birthday (an import comes from an **Export** or **Backup**)

**Hidden**:
What a **Contact birthday** is that the user does not want to see. It shows nowhere but in the settings, where it can be brought back.
_Avoid_: deleted, ignored

**Linked countdown**:
A **Countdown** the user picked from the phone's calendar that keeps following that appointment.
_Avoid_: imported event, synced event

## Data

**Backup**:
The ZIP file cleardays writes into the **Connected cloud**, on demand or on its own after a change, keeping the last three of each phone.
_Avoid_: export

**Export**:
A ZIP file the user saves once by hand, with the same content as a **Backup**.
_Avoid_: backup

**Connected cloud**:
The one service, Koofr, Google Drive or Dropbox, that the user has given cleardays access to for its **Backups**.
_Avoid_: sync, account

**Google backup**:
Android's own backup of the app's data in the user's Google account. Off until the user switches it on.
_Avoid_: backup (alone), cloud backup
