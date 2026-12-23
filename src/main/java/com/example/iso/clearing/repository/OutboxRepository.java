package com.example.iso.clearing.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.iso.clearing.model.OutboxEntity;

public interface OutboxRepository extends JpaRepository<OutboxEntity, String> {}