# 001: Planner

## Tasks

A task has a title, date, optional time, minutes (5 to 600, default 30), effort (light, medium, heavy), and the marks *important*, *fixed* and *done*. It may repeat.

If effort is not given: up to 15 minutes is light, up to 45 is medium, longer is heavy.

## Energy

Energy is 0 to 100 for each day. A day with no entry counts as 100.

| Level | Range | What stays today |
|---|---|---|
| High | 70 to 100 | Everything |
| Medium | 35 to 69 | Fixed and pinned tasks, then others up to 180 minutes in total |
| Low | 0 to 34 | Fixed and pinned tasks, then others up to 45 minutes in total |

- Flexible tasks are considered important first, then lighter, then shorter.
- Done tasks stay on today and use up the budget.
- If nothing fixed, pinned or done is on today, at least one flexible task stays, even if it is over budget.
- Both budgets can be changed in Settings.
- Every other task is **shown** on the least busy of the next four days. Its own date does not change.

| Example | Result |
|---|---|
| Energy 100 → 15 → 100 | Every task is back where it began |
| "Doctor 3pm" at energy 5 | Stays today |
| "Float it back" on a flexible task at energy 5 | Stays today |
| Energy goes from 50 to 15 | Tasks that had already moved keep their day. Only more tasks move |

## End of the day

When a new day starts:

- Tasks that were shown on a later day are moved there.
- Unfinished flexible tasks from the past move to today.
- Unfinished fixed tasks from the past keep their date and appear under **Missed**, until done, rescheduled or deleted.
- Done tasks keep their date.
- A missed fixed task that repeats moves to its next scheduled date instead, so the series never stalls.
- If the app was closed for several days, these rules run once for the last day used.

## Quick add

Words are read in any order. Whatever is left is the title.

| Text (on Sunday 27 December 2026) | Understood as |
|---|---|
| `laundry` | today, 30 min |
| `doctor 3pm 1h` | today 15:00, 60 min, fixed |
| `dentist tue 9am` | 29 December 09:00, fixed |
| `gym tomorrow 18:00` | 28 December 18:00, fixed |
| `call mum 10 min !` | today, 10 min, important |
| `pay rent jan 5`, `pay rent 5 jan`, `pay rent 2027-01-05` | 5 January 2027 |
| `standup every monday 9am` | 28 December 09:00, every Monday |
| `gym every mon wed fri 7am` | 28 December 07:00, three days a week |
| `water plants every day` | today, daily |
| `pay rent every month jan 31` | 31 January 2027, monthly |
| `buy 2 apples` | today, title "Buy 2 apples" |
| `finish deck 1.5h heavy` | today, 90 min, heavy |
| `read sun` | next Sunday, 3 January |
| `call sam feb 30` | not a real date, so it stays in the title |

- A date without a year that has already passed means next year.
- A weekday name means the next one, never today. With `every`, today counts.
- Text with nothing left for a title is not added.
- Each line is its own task.
- `light` and `heavy` count as effort only at the end, so "buy light bulbs" keeps its title.
- `feb 29` means the next leap year.

## Repeats

Daily, chosen weekdays, or monthly.

- Finishing one occurrence creates the next one.
- Only one unfinished occurrence exists at a time.
- The next date comes after both the scheduled date and today, so missed ones do not pile up.
- Moving an occurrence does not change the schedule.
- Monthly on the 31st uses the last day of shorter months, then goes back to the 31st.
- Undoing "done" removes the next occurrence if it is untouched. If it was changed, both are kept and only the newer one repeats.
- "Skip" moves the task to its next date without marking it done.

## Logbook

- Shows energy for the last five weeks and the average for each weekday.
- Names a lowest weekday only after 7 days of entries, and only if the highest and lowest averages differ by at least 8.

## Saving

- One JSON file with a version number in the system's app-data folder.
- Write to a temporary file, then replace. Keep the previous copy.
- A damaged file is renamed and kept, and the previous copy is loaded. The user is told.
- A file from a newer version is not overwritten.
- Import checks the file and backs up current data first.
