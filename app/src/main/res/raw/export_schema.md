# Tables and columns

The tables are the same in `data/json`, `data/csv` and `data/littlewardrobes.sqlite`. This list was made from the
database of the app when the file was written.

- **IDs** are texts. A column that points to another table says so as `Table.id`. The row it points to can be
  missing, for example if it belongs to another child.
- **Dates** are ISO 8601: `2026-12-18`, or with a time `2026-12-18T09:30:00`. Times with a `Z` at the end are in UTC.
- **Timestamps** (`createdAt`, `updatedAt`, `deletedAt` and others) say which of two changes is the later one, also
  between phones whose clocks differ: `<milliseconds since 1970, as 12 hexadecimal digits>-<counter>-<phone>`. Their text
  sorts in the right order. They can be ahead of the real time.
- **Types** are those of SQLite: TEXT, INTEGER, REAL. Yes and no are 1 and 0.
- **Empty** is `null` in JSON. In CSV it is an empty field, while `""` is an empty text.
