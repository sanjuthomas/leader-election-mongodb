package com.example.leader.repository;

import com.example.leader.model.LeaseDocument;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface LeaseRepository extends MongoRepository<LeaseDocument, String> {
}
