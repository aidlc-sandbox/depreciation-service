package com.northwindlending.depreciationservice.adapters.messaging;

import com.northwindlending.depreciationservice.application.ReleaseHeldNotices;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

/** Runs the application of the held notices at an interval, so that a notice waits no longer than the interval. */
@ApplicationScoped
public class HeldNoticesJob {

    private static final Logger LOG = Logger.getLogger(HeldNoticesJob.class);

    private final ReleaseHeldNotices release;

    HeldNoticesJob(ReleaseHeldNotices release) {
        this.release = release;
    }

    /** Tries the held notices; the interval is set in {@code depreciation.held-notices.interval}. */
    @Scheduled(
            every = "{depreciation.held-notices.interval:5m}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        int dealtWith = release.release();
        if (dealtWith > 0) {
            LOG.infof("%s held notice(s) applied", dealtWith);
        }
    }
}
