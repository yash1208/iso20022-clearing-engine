package com.example.iso.clearing.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.iso.clearing.model.PaymentEntity;

public interface PaymentRepository extends JpaRepository<PaymentEntity, String> {}