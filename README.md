# SPEW Workshop Accounts

Offline desktop accounting application for **Sri Periyandavar Engineering Works**, built for Fedora and Linux using **Java 21**, **Swing + FlatLaf**, and a portable single-file **SQLite** database.

## Features

- **Two Workspaces (`OFFICE` / `FAMILY`):** Top-level switch with no password. Keeps personal and household expenses completely separate from workshop profit.
- **Home Dashboard:** Live **Cash in Hand**, **Bank Savings**, **Today's Money In / Out**, **Own Pocket Total**, **Money to Collect** (customers who still owe and since when), and **80% Job Cost Profit Warnings**.
- **Day Book:** Fast, keyboard-friendly entry (`DD/MM/YYYY` prefilled, party & category autocomplete, last-used job and money source remembered). Supports:
  - 3-way **Fuel** routing (Specific Job, General regular work, or Personal → Family log)
  - **Taken for Home** (moves money from Office to Family without distorting business profit)
  - Edit and delete (with confirmation) on every entry
- **Cash Tally & Balance Corrections:** Compares expected cash against physical counted cash with live difference calculation, plus an immutable **Correct Balance** audit log.
- **Jobs (WhatsApp-Style View):** Job names listed on the left; clicking a job opens its spendings, payments, design changes (`+/-`), Estimate vs Actual comparison (days, total labour cost, total material cost), 80% cost warning, and a quick **Add Spend** bar. Includes an **All Jobs Totals** consolidated view.
- **Small Works:** Quick 1–2 hour jobs using leftover material, kept separate from full Jobs (`Profit = Amount Received - Product Cost`).
- **Parties:** Full per-person ledger (advances, returns, payments, and net balance).
- **Quotations & Bills:** Generates clean PDF Quotations (titled `QUOTATION`) and Bills (no title word) with `S.No`, `Description`, `Amount (Rs.)`, `TOTAL`, automatic amount in words, shop details, and Canara Bank details.
- **Reports & Excel Import/Export:** Date-range reports with monthly profit breakdown (`Completed Job Profits + Small Works Profit - General Expenses`), PDF export (OpenPDF), Excel export (Apache POI), and read-only Excel import with row-by-row review before saving.
- **Automatic Backups:** Creates a consistent SQLite backup (`VACUUM INTO`) on every close, plus **Copy Backup to Folder...** for USB pen drives or cloud-synced folders.

---

## Install on Fedora (Prebuilt Release)

```bash
curl -fsSL https://github.com/saijawagar/spew-accounts/releases/download/v1.0.0/spew-accounts-linux.tar.gz | tar -xz && cd spew-accounts && ./install-fedora.sh
```

This installs Java 21 if needed, copies `spew-accounts.jar` to `~/.local/opt/spew-accounts/`, and adds **SPEW Workshop Accounts** to your Fedora app menu.

> **Note for Fedora:** If `java-*-openjdk-headless` was preinstalled, install the matching GUI runtime (`java-*-openjdk`, e.g. `sudo dnf install -y java-21-openjdk`). On high-DPI screens, launch with `-Dsun.java2d.uiScale=2`.

---

## Build & Run from Source

### Prerequisites
- Java 21+ (with GUI/headful OpenJDK)
- Apache Maven 3.9+

### Commands
```bash
# Run unit tests and build the runnable fat JAR
mvn test package

# Run with default data directory (~/.local/share/spew-accounts/)
java -jar target/spew-accounts.jar

# Run with an isolated test data directory
java -jar target/spew-accounts.jar --data-dir=/tmp/spew-test
```

---

## Data & Backups Location

- **Database:** `~/.local/share/spew-accounts/spew.db` (or `./data/spew.db` if present next to the app, or `--data-dir=<path>` / `SPEW_DATA_DIR`)
- **Automatic Backups:** `~/.local/share/spew-accounts/backups/`
