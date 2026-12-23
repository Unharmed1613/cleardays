# Month ends clamp, but 29 February becomes 1 March

When a month lacks the day, a month count is complete on that month's last day (31 January plus one month is 28 or 29 February). A yearly date of 29 February falls on 1 March in common years instead. The owner chose this for birthdays and anniversaries; it differs from `java.time`, whose `plusYears` gives 28 February, so the date library's result must not be used unchecked.

The two rules would disagree on a count that starts on 29 February. There the yearly rule wins: in a common year, 12, 24, … months are complete on 1 March too, so "12 months" and "1 year" always arrive on the same day. Everything is computed from the original date, never from the previous repeat, so 31 January plus two months is 31 March.

A count until a date starts at that date as well and goes backwards, never forwards from today. The same two rules apply in that direction: 31 March minus one month is 28 or 29 February, and 29 February minus 12 months is 1 March. Counted forwards from today, a countdown to 28 February would say "1 month" on each day from 28 to 31 January.
