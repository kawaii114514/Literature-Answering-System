package com.example.literature.config;

import com.example.literature.document.DocumentView;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

@Configuration
public class CacheConfiguration {

    public static final String DOCUMENT_LIST_CACHE = "documents-by-space";

    @Bean
    RedisCacheManager cacheManager(
            RedisConnectionFactory connectionFactory,
            ObjectMapper objectMapper,
            @Value("${app.cache.document-list-ttl-seconds:60}") long ttlSeconds) {
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("Document list cache TTL must be positive");
        }
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(ttlSeconds))
                .disableCachingNullValues();
        RedisCacheConfiguration documentLists = defaults.serializeValuesWith(
                RedisSerializationContext.SerializationPair.fromSerializer(cacheValueSerializer(objectMapper)));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaults)
                .withInitialCacheConfigurations(Map.of(DOCUMENT_LIST_CACHE, documentLists))
                .disableCreateOnMissingCache()
                .build();
    }

    static Jackson2JsonRedisSerializer<List<DocumentView>> cacheValueSerializer(ObjectMapper objectMapper) {
        var documentListType = objectMapper.getTypeFactory().constructCollectionType(List.class, DocumentView.class);
        return new Jackson2JsonRedisSerializer<>(objectMapper, documentListType);
    }
}
