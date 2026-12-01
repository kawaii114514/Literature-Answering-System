package com.example.literature.document;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IndexingTaskClaimService {

    private static final int CLAIM_RACE_RETRIES = 8;

    private final IndexingTaskRepository tasks;

    public IndexingTaskClaimService(IndexingTaskRepository tasks) {
        this.tasks = tasks;
    }

    @Transactional
    public Optional<ClaimedIndexingTask> claimNext(String workerId, Duration leaseDuration) {
        if (leaseDuration.isZero() || leaseDuration.isNegative()) {
            throw new IllegalArgumentException("Task lease must be positive");
        }

        for (int attempt = 0; attempt < CLAIM_RACE_RETRIES; attempt++) {
            Instant now = Instant.now();
            Optional<String> candidate = tasks.findClaimableTaskIds(now, PageRequest.of(0, 1)).stream().findFirst();
            if (candidate.isEmpty()) {
                return Optional.empty();
            }

            String taskId = candidate.get();
            String claimToken = UUID.randomUUID().toString();
            int claimed = tasks.claim(taskId, workerId, claimToken, now, now.plus(leaseDuration));
            if (claimed == 1) {
                return Optional.of(new ClaimedIndexingTask(taskId, claimToken));
            }
        }
        return Optional.empty();
    }

    @Transactional
    public boolean renewLease(String taskId, String claimToken, Duration leaseDuration) {
        Instant leaseUntil = Instant.now().plus(leaseDuration);
        return tasks.renewLease(taskId, claimToken, leaseUntil) == 1;
    }

    @Transactional
    public boolean release(String taskId, String claimToken) {
        return tasks.releaseClaim(taskId, claimToken) == 1;
    }
}
