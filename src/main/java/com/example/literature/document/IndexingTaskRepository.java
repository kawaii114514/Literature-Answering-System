package com.example.literature.document;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

interface IndexingTaskRepository extends JpaRepository<IndexingTask, String> {

    void deleteAllByDocumentId(String documentId);

    @Query("select task.id from IndexingTask task "
            + "where task.status = com.example.literature.document.TaskStatus.PENDING "
            + "or (task.status = com.example.literature.document.TaskStatus.RUNNING and task.leaseUntil < :now) "
            + "order by task.createdAt")
    List<String> findClaimableTaskIds(@Param("now") Instant now, Pageable pageable);

    // 状态和租约条件与认领写入放在同一条 SQL 中，多个节点抢同一任务时只有一个能成功。
    @Modifying
    @Transactional
    @Query(value = "UPDATE indexing_task SET status = 'RUNNING', attempt_count = attempt_count + 1, "
            + "failure_reason = NULL, started_at = :now, completed_at = NULL, claimed_by = :workerId, "
            + "claim_token = :claimToken, lease_until = :leaseUntil, version = version + 1 "
            + "WHERE id = :taskId AND (status = 'PENDING' OR (status = 'RUNNING' AND lease_until < :now))",
            nativeQuery = true)
    int claim(@Param("taskId") String taskId, @Param("workerId") String workerId,
            @Param("claimToken") String claimToken, @Param("now") Instant now,
            @Param("leaseUntil") Instant leaseUntil);

    // 续租不修改实体版本，旧工作线程仍会在过期后被新认领的版本号挡住。
    @Modifying
    @Transactional
    @Query(value = "UPDATE indexing_task SET lease_until = :leaseUntil "
            + "WHERE id = :taskId AND status = 'RUNNING' AND claim_token = :claimToken",
            nativeQuery = true)
    int renewLease(@Param("taskId") String taskId, @Param("claimToken") String claimToken,
            @Param("leaseUntil") Instant leaseUntil);

    @Modifying
    @Transactional
    @Query(value = "UPDATE indexing_task SET status = 'PENDING', attempt_count = GREATEST(attempt_count - 1, 0), "
            + "started_at = NULL, claimed_by = NULL, claim_token = NULL, lease_until = NULL, version = version + 1 "
            + "WHERE id = :taskId AND status = 'RUNNING' AND claim_token = :claimToken",
            nativeQuery = true)
    int releaseClaim(@Param("taskId") String taskId, @Param("claimToken") String claimToken);
}
