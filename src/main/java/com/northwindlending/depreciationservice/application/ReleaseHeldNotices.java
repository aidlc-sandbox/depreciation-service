package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.HeldCapitalisation;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.HashSet;
import java.util.Set;
import org.jboss.logging.Logger;

/**
 * Applies the held capitalisations whose cause is gone, in order of receipt (DEP-AD-003): the fiscal period of the
 * in-service date now exists (DEP-BR-037). A notice that stays held keeps the later notices of its asset behind it, so
 * that the notices of one asset are applied in the order they were received (DEP-BR-122).
 */
@ApplicationScoped
public class ReleaseHeldNotices {

    private static final Logger LOG = Logger.getLogger(ReleaseHeldNotices.class);

    private final CapitaliseAsset capitalise;

    /** Creates the job over the command that applies one notice. */
    public ReleaseHeldNotices(CapitaliseAsset capitalise) {
        this.capitalise = capitalise;
    }

    /** Tries every held notice once and returns how many were dealt with. */
    public int release() {
        Set<String> waiting = new HashSet<>();
        int dealtWith = 0;
        for (HeldCapitalisation held : capitalise.held()) {
            String assetId = held.capitalisation().assetId();
            if (waiting.contains(assetId)) {
                continue;
            }
            if (releaseOne(held)) {
                dealtWith++;
            } else {
                waiting.add(assetId);
            }
        }
        return dealtWith;
    }

    private boolean releaseOne(HeldCapitalisation held) {
        try {
            return capitalise.release(held);
        } catch (RuntimeException failure) {
            // The job runs again at its next interval; a calendar that cannot be reached must not stop the other
            // notices.
            LOG.warnf(
                    "Held notice %s of asset %s stays held: %s",
                    held.eventId(), held.capitalisation().assetId(), failure.getMessage());
            return false;
        }
    }
}
