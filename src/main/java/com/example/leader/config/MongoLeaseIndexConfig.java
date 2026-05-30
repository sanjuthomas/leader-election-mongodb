package com.example.leader.config;

import com.example.leader.model.LeaseDocument;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@RequiredArgsConstructor
public class MongoLeaseIndexConfig {

    private final MongoTemplate mongoTemplate;

    @EventListener(ApplicationReadyEvent.class)
    public void ensureTtlIndex() {
        mongoTemplate.indexOps(LeaseDocument.class)
                .ensureIndex(new Index().on("expiresAt", Sort.Direction.ASC).expire(0));
    }
}
