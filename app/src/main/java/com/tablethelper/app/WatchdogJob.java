package com.tablethelper.app;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Раз в 15 минут поднимает службу, если система её закрыла. */
public class WatchdogJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        if (!HelperService.running) HelperService.start(this);
        return false;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }
}
