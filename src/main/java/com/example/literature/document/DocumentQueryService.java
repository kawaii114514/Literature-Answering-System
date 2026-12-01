package com.example.literature.document;

import java.util.List;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentQueryService {

    private final LiteratureDocumentRepository documents;
    private final EvidencePassageRepository passages;
    private final DocumentListCache documentLists;

    public DocumentQueryService(
            LiteratureDocumentRepository documents,
            EvidencePassageRepository passages,
            DocumentListCache documentLists) {
        this.documents = documents;
        this.passages = passages;
        this.documentLists = documentLists;
    }

    @Transactional(readOnly = true)
    public DocumentView find(String spaceId, String documentId) {
        return DocumentView.from(documents.findForSpace(documentId, spaceId));
    }

    @Transactional(readOnly = true)
    // 控制器先校验空间权限，Redis 只复用文献列表结果，不参与授权判断。
    @Cacheable(cacheNames = DocumentListCache.CACHE_NAME, key = "#spaceId")
    public List<DocumentView> list(String spaceId) {
        return documents.findBySpaceIdOrderByCreatedAtDesc(spaceId).stream()
                .map(DocumentView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EvidencePassageView> passages(String spaceId, String documentId) {
        documents.findForSpace(documentId, spaceId);
        return passages.findByDocumentIdOrderByOrdinal(documentId).stream()
                .map(EvidencePassageView::from)
                .toList();
    }

    @Transactional
    public DocumentView updateMetadata(String spaceId, String documentId, UpdateDocumentMetadata command) {
        LiteratureDocument document = documents.findForSpace(documentId, spaceId);
        document.updateMetadata(command.title(), command.authors(), command.publicationYear());
        documentLists.evict(spaceId);
        return DocumentView.from(documents.save(document));
    }
}
