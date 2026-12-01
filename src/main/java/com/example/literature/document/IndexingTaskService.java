package com.example.literature.document;

import com.example.literature.auth.SpaceAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IndexingTaskService {

    private final IndexingTaskRepository tasks;
    private final DocumentListCache documentLists;
    private final SpaceAuthorizationService authorization;
    private final LiteratureDocumentRepository documents;

    public IndexingTaskService(
            IndexingTaskRepository tasks,
            SpaceAuthorizationService authorization,
            LiteratureDocumentRepository documents,
            DocumentListCache documentLists) {
        this.tasks = tasks;
        this.authorization = authorization;
        this.documents = documents;
        this.documentLists = documentLists;
    }

    @Transactional
    public IndexingTaskView retry(String taskId) {
        return retry(taskId, com.example.literature.auth.CurrentUser.LOCAL_DEVELOPER_ID);
    }

    @Transactional
    public IndexingTaskView retry(String taskId, String userId) {
        IndexingTask task = tasks.findById(taskId)
                .orElseThrow(() -> new IndexingTaskNotFoundException(taskId));
        LiteratureDocument document = documents.findById(task.documentId())
                .orElseThrow(() -> new DocumentNotFoundException(task.documentId()));
        authorization.requireEdit(document.spaceId(), userId);
        task.scheduleRetry();
        tasks.save(task);
        documentLists.evict(document.spaceId());
        return IndexingTaskView.from(task);
    }

    @Transactional(readOnly = true)
    public IndexingTaskView find(String taskId) {
        return find(taskId, com.example.literature.auth.CurrentUser.LOCAL_DEVELOPER_ID);
    }

    @Transactional(readOnly = true)
    public IndexingTaskView find(String taskId, String userId) {
        IndexingTask task = tasks.findById(taskId)
                .orElseThrow(() -> new IndexingTaskNotFoundException(taskId));
        LiteratureDocument document = documents.findById(task.documentId())
                .orElseThrow(() -> new DocumentNotFoundException(task.documentId()));
        authorization.requireView(document.spaceId(), userId);
        return IndexingTaskView.from(task);
    }

}
