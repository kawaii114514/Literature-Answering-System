package com.example.literature.document;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.example.literature.config.CacheConfiguration;

@Component
final class DocumentListCache {

    private static final Logger log = LoggerFactory.getLogger(DocumentListCache.class);
    static final String CACHE_NAME = CacheConfiguration.DOCUMENT_LIST_CACHE;

    private final Cache cache;

    DocumentListCache(CacheManager cacheManager) {
        this.cache = cacheManager.getCache(CACHE_NAME);
        if (cache == null) {
            throw new IllegalStateException("Document list cache is not configured");
        }
    }

    void evict(String spaceId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evictNow(spaceId);
                }
            });
            return;
        }
        evictNow(spaceId);
    }

    private void evictNow(String spaceId) {
        // 所有实例共用空间键，提交后失效一次即可让其他实例回源 MySQL。
        try {
            cache.evict(spaceId);
        } catch (DataAccessException | SerializationException exception) {
            log.warn("Redis 文献列表缓存失效失败，继续由 MySQL 提供数据，spaceId={}, reason={}",
                    spaceId, exception.getMessage());
        }
    }
}
