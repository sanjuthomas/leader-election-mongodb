package com.example.leader.model;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "job_leases")
public class LeaseDocument {

    @Id
    private String id;
    private String owner;
    private long generation;
    private Instant expiresAt;
    private Instant createdAt;
    private Instant lastRenewedAt;
}
