package com.example.literature.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.serializer.SerializationException;

final class RedisFailOpenCacheErrorHandler implements CacheErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(RedisFailOpenCacheErrorHandler.class);

    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        handle(exception, cache, "读取", key);
    }

    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
        handle(exception, cache, "写入", key);
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        handle(exception, cache, "失效", key);
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        handle(exception, cache, "清理", "*");
    }

    private static void handle(RuntimeException exception, Cache cache, String operation, Object key) {
        if (!(exception instanceof DataAccessException)
                && !(exception instanceof SerializationException)) {
            throw exception;
        }
        log.warn("Redis 缓存{}失败，继续使用 MySQL，cache={}, key={}, reason={}",
                operation, cache.getName(), key, exception.getMessage());
    }
}
