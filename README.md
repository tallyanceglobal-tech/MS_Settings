# MS-Settings

Liquibase changelogs for settings / reference data. Schema objects are created in **`qbill`** (not `public`), matching the table shapes from `BITS_MS` `src/main/resources/db/changelog`.

## Layout

```
src/main/resources/db/changelog/
  db.changelog-master.xml
  001-qbill-schema/     → CREATE SCHEMA qbill
  002-qbill-tables/     → qbill.business_units, qbill.customer
  003-qbill-data/       → load Downloads exports into qbill
    data/
      business_units.txt          ← from C:\Users\Gouse\Downloads\business_units.txt
      Customer/                   ← from C:\Users\Gouse\Downloads\Customer
```

## Run locally

1. Copy `src/main/resources/liquibase.properties.example` → `liquibase.properties` and set JDBC URL / user / password.
2. Drop in the real `business_units.txt` and `Customer` files under `003-qbill-data/data/`.
3. Update data changeSets if your export filenames differ.
4. Run Liquibase against that master changelog.
5. After real data files are in place, run again with context `with-data` so the load changeSets execute.

## Notes

- PostgreSQL folds unquoted `QBILL` to `qbill`; changelogs use `schemaName="qbill"`.
- Schema/table changeSets run by default. Data loads use Liquibase context `with-data`.
- Data changeSets also skip when the target table already has rows (`MARK_RAN` via `sqlCheck`).
