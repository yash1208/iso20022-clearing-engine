package com.example.iso.clearing.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.iso.clearing.model.IdempotencyRecord;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, String> {}