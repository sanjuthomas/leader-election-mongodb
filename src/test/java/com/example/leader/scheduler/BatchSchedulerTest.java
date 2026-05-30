package com.example.leader.scheduler;

import com.example.leader.config.LeaderProperties;
import com.example.leader.service.LeaderElectionService;
import com.example.leader.service.LeaseRenewalService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BatchSchedulerTest {

    @Mock
    private LeaderElectionService leaderElectionService;

    @Mock
    private LeaseRenewalService leaseRenewalService;

    private BatchScheduler scheduler;

    @BeforeEach
    void setUp() {
        LeaderProperties properties = new LeaderProperties();
        properties.setAcquisitionRetryMs(2_000);
        properties.setRenewIntervalMs(10_000);
        properties.setBatchIntervalMs(60_000);

        scheduler = new BatchScheduler(properties, leaderElectionService, leaseRenewalService);
    }

    @Test
    void attemptLeadership_whenNotLeader_attemptsAcquisition() {
        when(leaderElectionService.isLeader()).thenReturn(false);
        when(leaderElectionService.tryAcquireLeadership()).thenReturn(false);

        scheduler.attemptLeadership();

        verify(leaderElectionService).tryAcquireLeadership();
    }

    @Test
    void attemptLeadership_whenAlreadyLeader_skipsAcquisition() {
        when(leaderElectionService.isLeader()).thenReturn(true);

        scheduler.attemptLeadership();

        verify(leaderElectionService, never()).tryAcquireLeadership();
    }

    @Test
    void renewLease_delegatesToRenewalService() {
        scheduler.renewLease();

        verify(leaseRenewalService).renewIfLeader();
    }

    @Test
    void runBatchIfLeader_whenNotLeader_skipsBatchExecution() {
        when(leaderElectionService.stillLeader()).thenReturn(false);

        scheduler.runBatchIfLeader();

        verify(leaderElectionService).stillLeader();
        verify(leaderElectionService, never()).getCurrentGeneration();
    }

    @Test
    void runBatchIfLeader_whenLeader_readsLeaderState() {
        when(leaderElectionService.stillLeader()).thenReturn(true);
        when(leaderElectionService.getNodeId()).thenReturn("node-a");
        when(leaderElectionService.getCurrentGeneration()).thenReturn(3L);

        scheduler.runBatchIfLeader();

        verify(leaderElectionService).stillLeader();
        verify(leaderElectionService, times(2)).getNodeId();
        verify(leaderElectionService).getCurrentGeneration();
    }
}
