package com.example.leader.service;

import java.time.Instant;

import com.example.leader.config.LeaderProperties;
import com.example.leader.model.LeaseDocument;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@Profile("!test")
@RequiredArgsConstructor
public class LeaseRenewalService {

    private final LeaderProperties properties;
    private final LeaderElectionService leaderElectionService;
    private final NodeIdentity nodeIdentity;
    private final MongoTemplate mongoTemplate;
    private final MeterRegistry meterRegistry;

    public void renewIfLeader() {
        if (!leaderElectionService.isLeader()) {
            return;
        }

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.getLeaseDurationSeconds());

        Query query = Query.query(Criteria.where("_id").is(properties.getJobId())
                .and("owner").is(nodeIdentity.getNodeId())
                .and("generation").is(leaderElectionService.getCurrentGeneration()));

        Update update = new Update()
                .set("expiresAt", expiresAt)
                .set("lastRenewedAt", now);

        var result = mongoTemplate.updateFirst(query, update, LeaseDocument.class);

        if (result.getModifiedCount() == 0) {
            meterRegistry.counter("lease.renewal.failures").increment();
            leaderElectionService.loseLeadership("Lease renewal failed");
            return;
        }

        meterRegistry.counter("lease.renewals").increment();
        log.debug("Lease renewed by node {} until {}", nodeIdentity.getNodeId(), expiresAt);
    }
}
