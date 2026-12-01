# Persist indexing tasks and execute them in-process for the MVP

Each indexing attempt is persisted before a bounded Spring executor processes it asynchronously. RabbitMQ and Kafka were deferred for the first vertical slice. The later multi-instance implementation uses the database task table and leases, as recorded in [ADR 0003](0003-distributed-indexing-and-redis-cache.md).

