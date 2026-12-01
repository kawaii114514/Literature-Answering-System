package com.example.literature.config;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableCaching
public class CachePolicyConfiguration implements CachingConfigurer {

    private final CacheManager cacheManager;

    public CachePolicyConfiguration(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @Override
    public CacheManager cacheManager() {
        return cacheManager;
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new RedisFailOpenCacheErrorHandler();
    }
}
