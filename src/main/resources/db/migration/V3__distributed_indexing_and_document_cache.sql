ALTER TABLE indexing_task ADD COLUMN claimed_by VARCHAR(100);
ALTER TABLE indexing_task ADD COLUMN claim_token VARCHAR(36);
ALTER TABLE indexing_task ADD COLUMN lease_until TIMESTAMP(6);

CREATE INDEX idx_task_claimable ON indexing_task(status, lease_until, created_at);

-- 升级前遗留的 RUNNING 任务没有租约，迁移后立即允许 worker 接手。
UPDATE indexing_task
SET lease_until = CURRENT_TIMESTAMP(6)
WHERE status = 'RUNNING' AND lease_until IS NULL;
