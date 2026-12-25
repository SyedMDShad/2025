# Nothing special to keep: no reflection is used.

# Receivers and activities are kept through the manifest.
-keep class bd.shad.loanbook.ReminderReceiver { *; }
-keep class bd.shad.loanbook.BootReceiver { *; }

# Receivers, services, workers and activities are kept through the manifest and WorkManager rules.
-keep class bd.shad.gold.RateWorker { *; }

# Activities are kept through the manifest. Nothing uses reflection.
