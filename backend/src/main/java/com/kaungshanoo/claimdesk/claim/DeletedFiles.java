package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.storage.FileStorage;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Deletes stored files once the database no longer refers to them. Storage isn't part of the database transaction,
 * so files go only after the delete commits: if it rolls back (say, an adjuster started the review at the same
 * moment), the claim keeps its files. If storage fails afterwards, a file is left with nothing pointing at it,
 * which is harmless, never a document whose file is missing.
 */
@Component
class DeletedFiles {

    private static final Logger log = LoggerFactory.getLogger(DeletedFiles.class);

    private final ApplicationEventPublisher events;
    private final FileStorage storage;

    DeletedFiles(ApplicationEventPublisher events, FileStorage storage) {
        this.events = events;
        this.storage = storage;
    }

    /** Within a transaction that deletes these documents: removes their files, and previews, after it commits. */
    void afterCommit(List<Attachment> attachments) {
        var keys = attachments.stream()
                .<String>mapMulti((a, out) -> {
                    out.accept(a.getStorageKey());
                    // On AWS the thumbnail Lambda also removes it; deleting it here covers storage without the Lambda
                    a.thumbnailKey().ifPresent(out);
                })
                .toList();
        if (!keys.isEmpty()) {
            events.publishEvent(new Removed(keys));
        }
    }

    @TransactionalEventListener
    void delete(Removed removed) {
        for (String key : removed.keys()) {
            try {
                storage.delete(key);
            } catch (RuntimeException e) {
                log.warn("Couldn't delete stored file {}; nothing refers to it any more", key, e);
            }
        }
    }

    record Removed(List<String> keys) {}
}
