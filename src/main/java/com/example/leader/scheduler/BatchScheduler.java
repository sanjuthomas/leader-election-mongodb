package com.example.leader.scheduler;

import com.example.leader.config.LeaderProperties;
import com.example.leader.service.LeaderElectionService;
import com.example.leader.service.LeaseRenewalService;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!test")
@RequiredArgsConstructor
public class BatchScheduler {

    private final LeaderProperties leaderProperties;
    private final LeaderElectionService leaderElectionService;
    private final LeaseRenewalService leaseRenewalService;

    @PostConstruct
    void logSchedulerEnabled() {
        log.info("BatchScheduler active — acquisition every {}ms, renewal every {}ms, batch every {}ms",
                leaderProperties.getAcquisitionRetryMs(),
                leaderProperties.getRenewIntervalMs(),
                leaderProperties.getBatchIntervalMs());
    }

    @Scheduled(fixedDelayString = "${leader.acquisition-retry-ms}")
    public void attemptLeadership() {
        log.debug("Running leadership acquisition check for node {}", leaderElectionService.getNodeId());
        if (!leaderElectionService.isLeader()) {
            boolean acquired = leaderElectionService.tryAcquireLeadership();
            log.debug("Leadership acquisition attempt on node {}: {}",
                    leaderElectionService.getNodeId(), acquired ? "acquired" : "not acquired");
        } else {
            log.debug("Node {} is already leader, skipping acquisition attempt",
                    leaderElectionService.getNodeId());
        }
    }

    @Scheduled(fixedDelayString = "${leader.renew-interval-ms}")
    public void renewLease() {
        log.debug("Running lease renewal check for node {}", leaderElectionService.getNodeId());
        leaseRenewalService.renewIfLeader();
    }

    @Scheduled(fixedDelayString = "${leader.batch-interval-ms}")
    public void runBatchIfLeader() {
        log.debug("Running batch eligibility check for node {}", leaderElectionService.getNodeId());
        if (!leaderElectionService.stillLeader()) {
            log.debug("Node {} is not leader, skipping batch execution", leaderElectionService.getNodeId());
            return;
        }

        executeBatch();
    }

    private void executeBatch() {
        log.info("Executing batch job on leader node {} (generation={})",
                leaderElectionService.getNodeId(), leaderElectionService.getCurrentGeneration());
    }
}
