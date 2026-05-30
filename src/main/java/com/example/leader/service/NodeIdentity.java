package com.example.leader.service;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.UUID;

import com.example.leader.config.LeaderProperties;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class NodeIdentity {

    private final String nodeId;

    public NodeIdentity(LeaderProperties properties) {
        this.nodeId = resolveNodeId(properties.getNodeId());
    }

    public String getNodeId() {
        return nodeId;
    }

    private static String resolveNodeId(String configuredNodeId) {
        if (StringUtils.hasText(configuredNodeId)) {
            return configuredNodeId.trim();
        }
        return resolveHostName() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String resolveHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException ex) {
            return "unknown";
        }
    }
}
