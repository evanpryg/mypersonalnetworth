# My Networth & Money Management Tracker

A personal finance tracker and portfolio management tool migrated from Google Sheets to a serverless architecture using **Supabase** as the database and hosted on **GitHub Pages**.

---

## 🚀 Features

- **Double Workspace**: Investment Portfolio Tracker + Money Management (Daily Transaction Budgeting).
- **Supabase Backend**: Fully serverless, querying your personal database directly from the browser.
- **Security**: The Supabase anon key is bundled into the published page. That is how Supabase is designed to work — the anon key is *not* a secret, and privacy comes from Row Level Security instead. See [Security](#-security) below; if you have not applied `migrations/002_enable_rls.sql` yet, your database is readable by anyone who views the page source.
- **Automatic GitHub Pages Deployment**: Push code to the `main` branch, and a GitHub Action automatically compiles and deploys the app to the live URL.

---

## 🛠️ Step 1: Supabase Setup (Database)

1. Create a free account at [Supabase](https://supabase.com).
2. Create a new project (e.g., `my-networth`).
3. Once the database is ready, go to the **SQL Editor** tab from the left sidebar.
4. Click **New query**, paste the entire contents of the [supabase_schema.sql](supabase_schema.sql) file, and click **Run**.
   - This creates all 9 tables (matching your old spreadsheets) with preloaded default settings and optimization indexes.

---

## 📥 Step 2: Import Your Old Data (CSV)

If you have old data from Google Sheets, export each sheet as a `.csv` file and import it directly into Supabase:

1. In Supabase, go to the **Table Editor** page.
2. Select one of the tables (e.g. `Transactions`).
3. Click the **Insert** button at the top and select **Import data from CSV**.
4. Drag and drop your exported CSV file.
   - The headers in your CSV match the double-quoted table columns exactly (`Timestamp`, `Date`, `Platform`, `AmountIDR`, etc.), so Supabase will automatically map them without any manual intervention!
5. Click **Import Data** to load your history. Repeat for other tables like `MM_Transactions` if needed.

---

## 🌐 Step 3: Hosting on GitHub Pages

1. Create a new **public** repository on GitHub.
2. Initialize git and push this codebase to the repository:
   ```bash
   git init
   git add .
   git commit -m "Initial commit with Supabase integration"
   git branch -M main
   git remote add origin https://github.com/your-username/your-repo-name.git
   git push -u origin main
   ```
3. Once pushed, the **GitHub Actions** workflow will automatically compile the application and push the static bundle to a new branch called `gh-pages`.
4. Go to your repository settings on GitHub:
   - Scroll down to **Pages** in the left sidebar.
   - Under **Build and deployment**, select **Deploy from a branch**.
   - Change the branch from `none` to **`gh-pages`** and keep the folder as `/ (root)`.
   - Click **Save**.
5. Wait 1-2 minutes, and your site will be live at:
   `https://your-username.github.io/your-repo-name/`

---

## ⚡ Step 4: Connecting the App

1. Open your live GitHub Pages URL.
2. On the first load, a setup screen will ask you for your **Supabase Project URL** and **Anon Key**.
   - You can find these in Supabase under **Project Settings** → **API**.
3. Click **Connect & Sync App**.
4. The app will verify connection, load your imported data, and you're good to go!
5. If you ever need to change your database connection, go to the **Settings** page inside the app and look for the **Supabase Connection** panel.

---

## 🔒 Security

The published page contains the Supabase project URL and anon key. The app currently runs in **single-user mode** with **RLS off** and **no login required** — the anon key grants full read/write access.

This is fine if you are the only user. If you ever need to lock it down:

- Apply `migrations/002_enable_rls.sql` to enable Row Level Security and require login.
- To revert back to open mode, run `migrations/003_disable_rls.sql`.

---

## 🗃️ Migrations

Run these in Supabase → SQL Editor, in order. Each one is a single transaction: if a step fails, nothing is written.

| File | What it does |
|---|---|
| `migrations/001_archive_2025.sql` | Folds 2025 detail into per-category monthly summaries in `mm_summary`, rolls each account's 2025 net into `initialbalance`, then deletes the detail rows. Refuses to run twice. |
| `migrations/002_enable_rls.sql` | Enables RLS on every table and restricts access to one authenticated email. **Log in through the app first** — see Security above. |
| `migrations/003_disable_rls.sql` | Reverts migration 002: disables RLS, drops owner-only policies, restores anonymous access. No login needed after this. |
| `migrations/004_restore_anon_grants.sql` | Fixes `permission denied for table …` (code 42501): re-grants the `anon` role schema, table and sequence access, plus default privileges for future tables. Safe to re-run. |

The balance roll-up in `001` is not optional: account balances are computed as `initialbalance` plus every transaction, so deleting history without it moves your net worth.

---

## 💻 Local Development

To run the app locally:
1. Ensure you have [Node.js](https://nodejs.org) installed.
2. Build the production HTML:
   ```bash
   node build.js
   ```
3. Open `dist/index.html` directly in your browser or serve it using a local server extension.

---

## 📱 Android App (Capacitor)

The same web app ships as a native Android app in `android/`, with a home-screen widget and a daily reminder. Moni, the mascot, lives in `Script_Moni.html`.

| Piece | Where |
|---|---|
| Mascot geometry, moods, Home banner | `Script_Moni.html` |
| Fresh visual layer (fonts, colours, banner, sticker buttons) | `Style_Fresh.html` |
| Native bridge: reminders, widget data, deep links, back button | `Script_Native.html` |
| Widget (native) | `android/app/src/main/java/com/moneymate/app/MoneyWidget*.java`, `res/layout/widget_money{_small,,_large}.xml` (1 row / 2 rows / 3+ rows, picked by the widget's size) |
| Moni as Android vectors (widget faces, launcher + notification icon) | `node scripts/gen-moni-android.js` |

### Build & run

```bash
npm install
npm run cap:sync          # node build.js + copy dist/ into android/
npm run android:open      # open in Android Studio, then Run ▶
# or a debug APK from the command line:
cd android && gradlew assembleDebug   # → app/build/outputs/apk/debug/app-debug.apk
```

After changing Moni's shapes in `Script_Moni.html`, run `node scripts/gen-moni-android.js` so the widget and icons match.

- **Daily reminder** — Settings → *Pengingat & Widget*: on/off, time (default 20:00), and a test button. Today's reminder is skipped automatically once something was logged today. The notification has a *Catat sekarang* action.
- **Widget** — long-press the home screen → Widgets → MoneyMate. Shows today's allowance, this month's spending, budget %, streak and Moni's mood; *+ Catat* opens the expense sheet (`moneymate://add/expense`).
- **No CDNs** — Supabase, ApexCharts, Lucide and the two fonts come from `node_modules` and are copied into `dist/vendor/` by `build.js`, so the app starts without waiting on a CDN (an earlier build broke with `supabase.createClient` undefined when the CDN was slow). Run `npm ci` before `node build.js`; CI does this too (Node 24, which Capacitor 9's CLI requires).
- Reminders are scheduled as inexact alarms (`isExactNotification: false`): exact alarms need the "Alarms & reminders" permission on Android 14+, and asking for it opens a settings screen on launch.
- Gradle needs a Java 21 toolchain for the Capacitor plugins; `android/settings.gradle` lets Gradle download one automatically.
