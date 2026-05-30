package com.example.leader.service;

import java.time.Instant;

import com.example.leader.config.LeaderProperties;
import com.example.leader.model.LeaseDocument;
import com.mongodb.client.result.UpdateResult;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderElectionServiceTest {

    private static final String JOB_ID = "daily-settlement-job";
    private static final String NODE_ID = "node-a";

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private NodeIdentity nodeIdentity;

    private LeaderProperties properties;
    private SimpleMeterRegistry meterRegistry;
    private LeaderElectionService service;

    @BeforeEach
    void setUp() {
        properties = new LeaderProperties();
        properties.setJobId(JOB_ID);
        properties.setLeaseDurationSeconds(30);

        meterRegistry = new SimpleMeterRegistry();
        lenient().when(nodeIdentity.getNodeId()).thenReturn(NODE_ID);

        service = new LeaderElectionService(properties, nodeIdentity, mongoTemplate, meterRegistry);
        service.registerMetrics();
    }

    @Test
    void tryAcquireLeadership_whenAlreadyLeader_returnsTrueWithoutMongoCalls() {
        when(mongoTemplate.findAndModify(any(), any(), any(), eq(LeaseDocument.class)))
                .thenReturn(lease(NODE_ID, 1));

        assertTrue(service.tryAcquireLeadership());
        assertTrue(service.tryAcquireLeadership());

        verify(mongoTemplate).findAndModify(any(), any(), any(), eq(LeaseDocument.class));
        verify(mongoTemplate, never()).insert(any(LeaseDocument.class));
    }

    @Test
    void tryAcquireLeadership_whenExpiredLeaseTakeoverSucceeds_becomesLeader() {
        LeaseDocument takenOver = lease(NODE_ID, 4);

        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(LeaseDocument.class)))
                .thenReturn(takenOver);

        assertTrue(service.tryAcquireLeadership());

        assertTrue(service.isLeader());
        assertEquals(4, service.getCurrentGeneration());
        assertEquals(1.0, meterRegistry.counter("lease.acquisition.attempts").count());
        verify(mongoTemplate, never()).insert(any(LeaseDocument.class));
    }

    @Test
    void tryAcquireLeadership_whenInsertSucceeds_becomesLeader() {
        when(mongoTemplate.findAndModify(any(), any(), any(), eq(LeaseDocument.class)))
                .thenReturn(null);

        assertTrue(service.tryAcquireLeadership());

        assertTrue(service.isLeader());
        assertEquals(1, service.getCurrentGeneration());

        ArgumentCaptor<LeaseDocument> inserted = ArgumentCaptor.forClass(LeaseDocument.class);
        verify(mongoTemplate).insert(inserted.capture());
        assertEquals(JOB_ID, inserted.getValue().getId());
        assertEquals(NODE_ID, inserted.getValue().getOwner());
    }

    @Test
    void tryAcquireLeadership_whenDuplicateKey_returnsFalseAndIncrementsFailureMetric() {
        when(mongoTemplate.findAndModify(any(), any(), any(), eq(LeaseDocument.class)))
                .thenReturn(null);
        doThrow(new DuplicateKeyException("duplicate"))
                .when(mongoTemplate).insert(any(LeaseDocument.class));

        assertFalse(service.tryAcquireLeadership());

        assertFalse(service.isLeader());
        assertEquals(1.0, meterRegistry.counter("lease.acquisition.failures").count());
    }

    @Test
    void stillLeader_whenNotLeader_returnsFalse() {
        assertFalse(service.stillLeader());

        verify(mongoTemplate, never()).findById(any(), eq(LeaseDocument.class));
    }

    @Test
    void stillLeader_whenLeaseIsValid_returnsTrue() {
        becomeLeaderViaInsert();

        when(mongoTemplate.findById(JOB_ID, LeaseDocument.class))
                .thenReturn(lease(NODE_ID, 1, Instant.now().plusSeconds(30)));

        assertTrue(service.stillLeader());
        assertTrue(service.isLeader());
    }

    @Test
    void stillLeader_whenOwnerMismatch_losesLeadership() {
        becomeLeaderViaInsert();

        when(mongoTemplate.findById(JOB_ID, LeaseDocument.class))
                .thenReturn(lease("node-b", 1, Instant.now().plusSeconds(30)));

        assertFalse(service.stillLeader());
        assertFalse(service.isLeader());
    }

    @Test
    void stillLeader_whenGenerationMismatch_losesLeadership() {
        becomeLeaderViaInsert();

        when(mongoTemplate.findById(JOB_ID, LeaseDocument.class))
                .thenReturn(lease(NODE_ID, 99, Instant.now().plusSeconds(30)));

        assertFalse(service.stillLeader());
        assertFalse(service.isLeader());
    }

    @Test
    void stillLeader_whenLeaseExpired_losesLeadership() {
        becomeLeaderViaInsert();

        when(mongoTemplate.findById(JOB_ID, LeaseDocument.class))
                .thenReturn(lease(NODE_ID, 1, Instant.now().minusSeconds(1)));

        assertFalse(service.stillLeader());
        assertFalse(service.isLeader());
    }

    @Test
    void releaseLeaseOnShutdown_whenLeader_removesLeaseAndClearsState() {
        becomeLeaderViaInsert();

        service.releaseLeaseOnShutdown();

        verify(mongoTemplate).remove(any(Query.class), eq(LeaseDocument.class));
        assertFalse(service.isLeader());
        assertEquals(0, service.getCurrentGeneration());
    }

    @Test
    void releaseLeaseOnShutdown_whenNotLeader_doesNothing() {
        service.releaseLeaseOnShutdown();

        verify(mongoTemplate, never()).remove(any(Query.class), eq(LeaseDocument.class));
    }

    private void becomeLeaderViaInsert() {
        when(mongoTemplate.findAndModify(any(), any(), any(), eq(LeaseDocument.class)))
                .thenReturn(null);
        assertTrue(service.tryAcquireLeadership());
    }

    private static LeaseDocument lease(String owner, long generation) {
        return lease(owner, generation, Instant.now().plusSeconds(30));
    }

    private static LeaseDocument lease(String owner, long generation, Instant expiresAt) {
        Instant now = Instant.now();
        return new LeaseDocument(JOB_ID, owner, generation, expiresAt, now, now);
    }
}
