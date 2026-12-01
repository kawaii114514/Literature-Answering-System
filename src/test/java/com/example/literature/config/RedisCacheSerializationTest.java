package com.example.literature.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.example.literature.document.DocumentStatus;
import com.example.literature.document.DocumentView;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class RedisCacheSerializationTest {

    @Test
    void cachedDocumentListsKeepTheirRecordTypesAfterRedisRoundTrip() {
        DocumentView document = new DocumentView(
                "document-id", "space-id", "paper.pdf", "paper", null, null,
                8, DocumentStatus.READY, null, Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"));
        var objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        var serializer = CacheConfiguration.cacheValueSerializer(objectMapper);

        Object restored = serializer.deserialize(serializer.serialize(List.of(document)));

        List<?> restoredDocuments = assertInstanceOf(List.class, restored);
        DocumentView restoredDocument = assertInstanceOf(DocumentView.class, restoredDocuments.get(0));
        assertEquals(document, restoredDocument);
    }
}
