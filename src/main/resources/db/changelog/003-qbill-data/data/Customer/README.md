# Customer data drop-in

Copy every file from `C:\Users\Gouse\Downloads\Customer` into this folder.

- If you have a single SQL script, name it `customer.sql` (or update `changelog-005-load-customer.xml` to match your filename).
- If you have multiple `.sql` files, add one `<sqlFile>` entry per file in `changelog-005-load-customer.xml`.
- If you have CSV instead of SQL, switch that changeSet to Liquibase `<loadData>` and tell the agent to regenerate it.
