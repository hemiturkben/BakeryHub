# My Bakery — Android starter app (Version 1)

A native Kotlin + Jetpack Compose Android application for a small, sourdough-focused bakery. It is designed to work offline. All operational data is stored in a local SQLite database on the device.

## Included in this starter
- Customer catalogue (name and phone number)
- Permanent product catalogue (add, rename, activate/deactivate)
- Create weekly periods and choose which catalogue products are offered that week
- Enter customer orders with multiple products and quantities
- Edit orders, cancel orders, and mark orders paid/unpaid
- Baking summary aggregated by product
- Previous-week list and order review
- Home overview and separate menu destinations

## Build
1. Install Android Studio (current stable) with Android SDK 35.
2. Open this folder (`BakeryBuddy`) in Android Studio.
3. Allow Gradle sync to complete.
4. Connect an Android phone with USB debugging enabled, or create an emulator.
5. Press **Run**.

The app has no network permission and does not require an account or server.

## Important Version 1 notes
- Week dates are entered as text (for example, `08 Dec 2026`) to keep the first version simple.
- Payment is binary: Paid / Unpaid. No payment processing or partial payments.
- Product names are copied into order items when saved, so later catalogue edits do not rewrite historical order descriptions.
- Data is local to the device. Do not uninstall the app or clear its storage until a backup/export feature is added. Android's automatic app backup may be available depending on device settings, but it should not be treated as a verified backup.
- This is a source project, not a signed APK. It should be compiled and tested on a device before being used for live customer records.


## Backup and restore

Open Settings and choose **Back up data** to save a `MyBakery-Backup.db` file using Android’s file picker. Choose **Restore backup** and select a previously created My Bakery database backup. Restore replaces the current database, so create a fresh backup first if the current data matters.

## Build an APK without installing Android Studio

This project includes a GitHub Actions workflow at `.github/workflows/build-apk.yml`. Upload the project to a GitHub repository, open the **Actions** tab, run **Build My Bakery APK**, and download the `My-Bakery-debug-apk` artifact from the completed workflow. The APK is a debug build for testing and direct installation, not a Play Store release. GitHub account access and an internet connection are needed for this cloud build; the installed app itself works offline.
