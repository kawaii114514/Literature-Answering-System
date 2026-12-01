package com.example.literature.document;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.indexing.worker-enabled", havingValue = "true", matchIfMissing = true)
public class IndexingTaskWorker {

    private static final Logger log = LoggerFactory.getLogger(IndexingTaskWorker.class);

    private final IndexingTaskClaimService claims;
    private final IndexingTaskProcessor processor;
    private final ThreadPoolTaskExecutor executor;
    private final Duration leaseDuration;
    private final String workerId = "worker-" + UUID.randomUUID();
    private final Map<String, String> activeClaims = new ConcurrentHashMap<>();

    public IndexingTaskWorker(
            IndexingTaskClaimService claims,
            IndexingTaskProcessor processor,
            @Qualifier("indexingExecutor") ThreadPoolTaskExecutor executor,
            @Value("${app.indexing.task-lease-seconds:300}") long leaseSeconds,
            @Value("${app.indexing.lease-renewal-interval-millis:30000}") long renewalIntervalMillis) {
        if (leaseSeconds <= 0 || renewalIntervalMillis <= 0
                || renewalIntervalMillis >= Duration.ofSeconds(leaseSeconds).toMillis()) {
            throw new IllegalArgumentException("Task lease must outlast its renewal interval");
        }
        this.claims = claims;
        this.processor = processor;
        this.executor = executor;
        this.leaseDuration = Duration.ofSeconds(leaseSeconds);
    }

    // 每个应用实例独立轮询 MySQL，真正开始处理的任务数受本机线程池上限约束。
    @Scheduled(fixedDelayString = "${app.indexing.poll-interval-millis:1000}")
    public void pollForTasks() {
        int availableSlots = executor.getMaxPoolSize()
                - executor.getActiveCount()
                - executor.getThreadPoolExecutor().getQueue().size();

        for (int slot = 0; slot < availableSlots; slot++) {
            claims.claimNext(workerId, leaseDuration).ifPresent(this::submit);
        }
    }

    // 处理期间定期续租，节点退出后则让租约自然过期，交给其他实例重新领取。
    @Scheduled(fixedDelayString = "${app.indexing.lease-renewal-interval-millis:30000}")
    public void renewActiveLeases() {
        activeClaims.forEach((taskId, claimToken) -> {
            if (!claims.renewLease(taskId, claimToken, leaseDuration)) {
                log.debug("Indexing lease is no longer owned by this worker, taskId={}", taskId);
            }
        });
    }

    private void submit(ClaimedIndexingTask task) {
        activeClaims.put(task.taskId(), task.claimToken());
        try {
            executor.execute(() -> process(task));
        } catch (TaskRejectedException exception) {
            activeClaims.remove(task.taskId(), task.claimToken());
            claims.release(task.taskId(), task.claimToken());
            log.warn("Indexing worker could not accept a claimed task, taskId={}", task.taskId(), exception);
        }
    }

    private void process(ClaimedIndexingTask task) {
        try {
            processor.process(task.taskId(), task.claimToken());
        } catch (RuntimeException exception) {
            log.error("Indexing task ended before its state was committed, taskId={}", task.taskId(), exception);
            try {
                claims.release(task.taskId(), task.claimToken());
            } catch (RuntimeException releaseFailure) {
                exception.addSuppressed(releaseFailure);
                log.error("Indexing task lease will expire before another worker can retry it, taskId={}",
                        task.taskId(), releaseFailure);
            }
        } finally {
            activeClaims.remove(task.taskId(), task.claimToken());
        }
    }
}
