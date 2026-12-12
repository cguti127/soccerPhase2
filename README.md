# Soccer Card Collection and Trade Tracker
 Cesar Gutierrez

Search soccer cards, manage collections and wishlists, create trade offers, and run six reports. The Java Swing app connects to PostgreSQL using the JDBC driver included in `lib/`.

## What you need

- Windows with a JDK (tested with JDK 21), PowerShell and SSH. Check that both `java -version` and `javac -version` work.
- A CS166 lab account with PostgreSQL access.
Run commands from the folder containing `run.bat` and `create_tables.sql`.

## 1. Start PostgreSQL on the lab server

In the remote VS Code terminal, run `cs166_db_start` if PostgreSQL is stopped.

**First setup only.** Skip this block if your database already has the tables and sample data. To create a fresh database, run these commands in the lab terminal.

```bash
cs166_psql postgres -c "CREATE DATABASE ${USER}_soccer_db;"
cs166_psql "${USER}_soccer_db" < create_tables.sql
cs166_psql "${USER}_soccer_db" < sample_data.sql
```

Check the database connection and table counts.

```bash
cs166_psql "${USER}_soccer_db" < check_database.sql
```

Note the database name, user and server port. Our fresh load has 100 cards and 200 physical copies.

## 2. Connect Windows to the lab server

In a separate Windows PowerShell window, replace `26895` with the server port from step 1. Use your SSH alias for the same lab machine running PostgreSQL, or replace `cs166lab` with `username@hostname`.

```powershell
ssh -N -o ExitOnForwardFailure=yes -L 55432:127.0.0.1:26895 cs166lab
```

Sign in and leave this window open so we are able to connect to PostgreSQL

## 3. Launch the GUI on Windows

In the local VS Code PowerShell terminal, create the settings file once.

```powershell
Copy-Item db.properties.example db.properties
```

Edit `db.properties` to match the database and user from step 1. Keep the Windows port at `55432`. Leave the password blank if the database allows it.

```properties
url=jdbc:postgresql://localhost:55432/YOUR_USER_soccer_db
user=YOUR_USER
password=
```

Save the file and run the launcher. It compiles the Java files and opens the window.

```powershell
.\run.bat
```

Once the application opens, you can use the Catalog Search tab to search for cards, Manage Records to add, edit, or delete records, Trade Offers to manage trades, and Reports to run the six SQL queries.

For future launches, make sure PostgreSQL is running, establish the SSH connection from Step 2, and run `.\run.bat`. When finished, close the application and press Ctrl+C in PowerShell to disconnect from the lab server.

## Optional checks

To run the six reports or repeat the index comparison, use the lab terminal.

```bash
cs166_psql "${USER}_soccer_db" < phase2_queries.sql
cs166_psql "${USER}_soccer_db" < performance.sql
```
The benchmark uses a temporary table. See [performance analysis](PERFORMANCE.md), [recorded results](performance_results.txt) and [references](REFERENCES.md).
