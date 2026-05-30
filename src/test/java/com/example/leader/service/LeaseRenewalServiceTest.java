package com.example.leader.service;

import com.example.leader.config.LeaderProperties;
import com.example.leader.model.LeaseDocument;
import com.mongodb.client.result.UpdateResult;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaseRenewalServiceTest {

    private static final String JOB_ID = "daily-settlement-job";
    private static final String NODE_ID = "node-a";

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private LeaderElectionService leaderElectionService;

    @Mock
    private NodeIdentity nodeIdentity;

    private LeaderProperties properties;
    private SimpleMeterRegistry meterRegistry;
    private LeaseRenewalService service;

    @BeforeEach
    void setUp() {
        properties = new LeaderProperties();
        properties.setJobId(JOB_ID);
        properties.setLeaseDurationSeconds(30);

        meterRegistry = new SimpleMeterRegistry();
        lenient().when(nodeIdentity.getNodeId()).thenReturn(NODE_ID);

        service = new LeaseRenewalService(
                properties, leaderElectionService, nodeIdentity, mongoTemplate, meterRegistry);
    }

    @Test
    void renewIfLeader_whenNotLeader_doesNothing() {
        when(leaderElectionService.isLeader()).thenReturn(false);

        service.renewIfLeader();

        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(Update.class), eq(LeaseDocument.class));
    }

    @Test
    void renewIfLeader_whenUpdateSucceeds_incrementsRenewalMetric() {
        when(leaderElectionService.isLeader()).thenReturn(true);
        when(leaderElectionService.getCurrentGeneration()).thenReturn(2L);

        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(1L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(LeaseDocument.class)))
                .thenReturn(updateResult);

        service.renewIfLeader();

        assertEquals(1.0, meterRegistry.counter("lease.renewals").count());
        verify(leaderElectionService, never()).loseLeadership(any());
    }

    @Test
    void renewIfLeader_whenUpdateFails_losesLeadership() {
        when(leaderElectionService.isLeader()).thenReturn(true);
        when(leaderElectionService.getCurrentGeneration()).thenReturn(2L);

        UpdateResult updateResult = mock(UpdateResult.class);
        when(updateResult.getModifiedCount()).thenReturn(0L);
        when(mongoTemplate.updateFirst(any(Query.class), any(Update.class), eq(LeaseDocument.class)))
                .thenReturn(updateResult);

        service.renewIfLeader();

        assertEquals(1.0, meterRegistry.counter("lease.renewal.failures").count());
        verify(leaderElectionService).loseLeadership("Lease renewal failed");
    }
}
