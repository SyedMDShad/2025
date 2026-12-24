package com.shad.photosearch;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Finishes the reading while the phone charges. Never runs on battery. */
public class ScanJob extends JobService {

    private static final int ID = 28;

    /** Asks for one charging run, only when something is left to read. */
    static void plan(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        boolean left = Db.get(c).count(Db.WAITING) > 0 || Db.get(c).count(Db.CODES) > 0 || People.left(c) > 0;
        if (!left) js.cancel(ID);
        else if (js.getPendingJob(ID) == null) {
            js.schedule(new JobInfo.Builder(ID, new ComponentName(c, ScanJob.class))
                    .setRequiresCharging(true).setRequiresBatteryNotLow(true)
                    .setMinimumLatency(60_000).setPersisted(true)
                    // A long backlog goes on soon after each stop, all night if needed.
                    .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_LINEAR).build());
        }
    }

    @Override public boolean onStartJob(JobParameters p) {
        Indexer.start(this, Indexer.CHARGE, finished -> jobFinished(p, !finished && !Indexer.stoppedByUser));
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) {
        Indexer.stop(Indexer.CHARGE);
        return !Indexer.stoppedByUser;
    }
}
