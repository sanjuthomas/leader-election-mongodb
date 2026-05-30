package com.example.leader.service;

import java.time.Instant;

import com.example.leader.config.LeaderProperties;
import com.example.leader.model.LeaseDocument;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.annotation.Profile;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@Profile("!test")
@RequiredArgsConstructor
public class LeaderElectionService {

    private final LeaderProperties properties;
    private final NodeIdentity nodeIdentity;
    private final MongoTemplate mongoTemplate;
    private final MeterRegistry meterRegistry;

    private volatile boolean leader;
    private volatile long currentGeneration;

    @PostConstruct
    void registerMetrics() {
        Gauge.builder("leader.status", this, service -> service.isLeader() ? 1.0 : 0.0)
                .description("1 if this node is the current leader, else 0")
                .register(meterRegistry);
    }

    public boolean isLeader() {
        return leader;
    }

    public long getCurrentGeneration() {
        return currentGeneration;
    }

    public String getNodeId() {
        return nodeIdentity.getNodeId();
    }

    public boolean tryAcquireLeadership() {
        if (leader) {
            return true;
        }

        meterRegistry.counter("lease.acquisition.attempts").increment();

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getLeaseDurationSeconds());

        LeaseDocument takenOver = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(properties.getJobId())
                        .and("expiresAt").lt(now)),
                new Update()
                        .set("owner", nodeIdentity.getNodeId())
                        .inc("generation", 1)
                        .set("expiresAt", expiresAt)
                        .set("lastRenewedAt", now),
                FindAndModifyOptions.options().returnNew(true),
                LeaseDocument.class);

        if (takenOver != null) {
            becomeLeader(takenOver);
            return true;
        }

        try {
            LeaseDocument lease = new LeaseDocument(
                    properties.getJobId(),
                    nodeIdentity.getNodeId(),
                    1,
                    expiresAt,
                    now,
                    now);
            mongoTemplate.insert(lease);
            becomeLeader(lease);
            return true;
        } catch (DuplicateKeyException ex) {
            meterRegistry.counter("lease.acquisition.failures").increment();
            return false;
        }
    }

    public boolean stillLeader() {
        if (!leader) {
            return false;
        }

        LeaseDocument lease = mongoTemplate.findById(properties.getJobId(), LeaseDocument.class);
        if (lease == null
                || !nodeIdentity.getNodeId().equals(lease.getOwner())
                || lease.getGeneration() != currentGeneration
                || !lease.getExpiresAt().isAfter(Instant.now())) {
            loseLeadership("Lease verification failed before batch execution");
            return false;
        }

        return true;
    }

    public void loseLeadership(String reason) {
        if (!leader) {
            return;
        }

        leader = false;
        currentGeneration = 0;
        log.warn("Leadership lost on node {}: {}", nodeIdentity.getNodeId(), reason);
    }

    @PreDestroy
    public void releaseLeaseOnShutdown() {
        if (!leader) {
            return;
        }

        Query query = Query.query(Criteria.where("_id").is(properties.getJobId())
                .and("owner").is(nodeIdentity.getNodeId())
                .and("generation").is(currentGeneration));

        mongoTemplate.remove(query, LeaseDocument.class);
        leader = false;
        currentGeneration = 0;
        log.info("Released lease on shutdown for node {}", nodeIdentity.getNodeId());
    }

    private void becomeLeader(LeaseDocument lease) {
        leader = true;
        currentGeneration = lease.getGeneration();
        log.info("Leadership acquired by node {} for job {} (generation={})",
                nodeIdentity.getNodeId(), properties.getJobId(), currentGeneration);
    }
}
