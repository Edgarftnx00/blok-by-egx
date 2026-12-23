package com.egxgio.sinanuncios;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Actualización automática semanal de listas, solo con red disponible. */
public class UpdateJobService extends JobService {
    private static final int JOB_ID = 2001;

    public static void schedule(Context ctx) {
        try {
            JobScheduler js = ctx.getSystemService(JobScheduler.class);
            if (js == null) return;
            // Reprogramar reinicia el temporizador semanal: solo si no existe.
            if (js.getPendingJob(JOB_ID) != null) return;
            JobInfo job = new JobInfo.Builder(JOB_ID,
                    new ComponentName(ctx, UpdateJobService.class))
                    .setPeriodic(ListUpdater.WEEK_MS)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        } catch (Exception ignored) {}
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!ListUpdater.dueWeekly(this)) return false;
        ListUpdater.updateAsync(this, (ok, msg) -> jobFinished(params, !ok));
        return true; // trabajo asíncrono en curso
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true; // reintentar después
    }
}
