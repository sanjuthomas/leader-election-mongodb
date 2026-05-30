package com.example.leader.service;

import com.example.leader.config.LeaderProperties;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeIdentityTest {

    @Test
    void usesConfiguredNodeId_whenProvided() {
        LeaderProperties properties = new LeaderProperties();
        properties.setNodeId("node-a");

        NodeIdentity identity = new NodeIdentity(properties);

        assertEquals("node-a", identity.getNodeId());
    }

    @Test
    void trimsConfiguredNodeId() {
        LeaderProperties properties = new LeaderProperties();
        properties.setNodeId("  node-b  ");

        NodeIdentity identity = new NodeIdentity(properties);

        assertEquals("node-b", identity.getNodeId());
    }

    @Test
    void generatesUniqueId_whenNotConfigured() {
        LeaderProperties properties = new LeaderProperties();

        NodeIdentity first = new NodeIdentity(properties);
        NodeIdentity second = new NodeIdentity(properties);

        assertNotEquals(first.getNodeId(), second.getNodeId());
        assertTrue(first.getNodeId().contains("-"));
    }
}
