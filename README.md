# MS-Settings

Single Liquibase master changelog for settings / reference data. Schema objects go in **`qbill`** (not `public`), matching table shapes from `BITS_MS`.

## Layout

```
src/main/resources/db/changelog/
  db.changelog-master.xml   ← one XML, many changeSets / sqlFile scripts
  data/
    business_units.txt      ← from C:\Users\Gouse\Downloads\business_units.txt
    Customer/               ← from C:\Users\Gouse\Downloads\Customer
      customer.sql
```

## Run locally

1. Copy `src/main/resources/liquibase.properties.example` → `liquibase.properties` and set JDBC URL / user / password.
2. Drop in the real `business_units.txt` and `Customer` scripts under `db/changelog/data/`.
3. Run Liquibase against `db.changelog-master.xml`.
4. After real data files are in place, run again with context `with-data` so the load changeSets execute.

## Notes

- PostgreSQL folds unquoted `QBILL` to `qbill`; changeSets use `schemaName="qbill"`.
- Schema/table changeSets run by default. Data loads use Liquibase context `with-data`.
- Add another `<sqlFile>` (or `<sql>`) changeSet in the same master XML for each extra script under `data/Customer/`.
