package com.example.leader.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "leader")
public class LeaderProperties {

    private String jobId = "daily-settlement-job";
    private int leaseDurationSeconds = 30;
    private long renewIntervalMs = 10_000;
    private long acquisitionRetryMs = 2_000;
    private long batchIntervalMs = 60_000;
    private String nodeId;
}
