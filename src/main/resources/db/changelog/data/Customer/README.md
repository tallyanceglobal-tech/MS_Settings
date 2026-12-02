# Customer data drop-in

Copy every file from `C:\Users\Gouse\Downloads\Customer` into this folder.

All load changeSets live in the single `db.changelog-master.xml`. For each extra `.sql` script here, add another `<sqlFile>` (or a new changeSet) in that master XML.
