package com.example.literature.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
        "app.indexing.worker-enabled=false",
        "spring.datasource.url=jdbc:h2:mem:index-claim-tests;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class IndexingTaskClaimServiceTest {

    private static final String DEFAULT_SPACE = "00000000-0000-0000-0000-000000000001";

    @Autowired private IndexingTaskRepository tasks;
    @Autowired private LiteratureDocumentRepository documents;
    @Autowired private IndexingTaskClaimService claims;

    private String documentId;
    private String taskId;

    @BeforeEach
    void createPendingTask() {
        documentId = UUID.randomUUID().toString();
        String hash = UUID.randomUUID().toString().replace("-", "").repeat(2);
        LiteratureDocument document = documents.save(
                new LiteratureDocument(DEFAULT_SPACE, "claim-test.pdf", "unused", hash));
        taskId = tasks.save(new IndexingTask(document.id())).id();
    }

    @AfterEach
    void removePendingTask() {
        tasks.deleteAllByDocumentId(documentId);
        documents.deleteById(documentId);
    }

    @Test
    void concurrentWorkersCannotClaimTheSameTask() throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<Optional<ClaimedIndexingTask>> first = CompletableFuture.supplyAsync(
                    () -> claims.claimNext("worker-a", Duration.ofMinutes(1)), workers);
            CompletableFuture<Optional<ClaimedIndexingTask>> second = CompletableFuture.supplyAsync(
                    () -> claims.claimNext("worker-b", Duration.ofMinutes(1)), workers);

            List<Optional<ClaimedIndexingTask>> results = List.of(first.get(), second.get());
            assertEquals(1, results.stream().filter(Optional::isPresent).count());
            assertEquals(1, tasks.findById(taskId).orElseThrow().attemptCount());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void anotherWorkerCanClaimAnExpiredLease() throws InterruptedException {
        ClaimedIndexingTask first = claims.claimNext("worker-a", Duration.ofMillis(1)).orElseThrow();
        Thread.sleep(50);

        assertTrue(tasks.findById(taskId).orElseThrow().leaseUntil().isBefore(Instant.now()));

        ClaimedIndexingTask second = claims.claimNext("worker-b", Duration.ofMinutes(1)).orElseThrow();

        assertEquals(taskId, second.taskId());
        assertNotEquals(first.claimToken(), second.claimToken());
        assertEquals(2, tasks.findById(taskId).orElseThrow().attemptCount());
        assertTrue(tasks.findById(taskId).orElseThrow().leaseUntil().isAfter(Instant.now()));
    }
}
