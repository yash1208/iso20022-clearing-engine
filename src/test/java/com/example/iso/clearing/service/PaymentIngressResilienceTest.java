/**
 * 
 */
package com.example.iso.clearing.service;

import com.example.iso.clearing.api.PaymentRequest;
import com.example.iso.clearing.service.PaymentIngressService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 
 */
@SpringBootTest
@Testcontainers
class PaymentIngressResilienceTest {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("clearing_db")
            .withUsername("clearing_user")
            .withPassword("clearing_pass");

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    private PaymentIngressService ingressService;

    @Test
    void shouldRejectConcurrentDuplicateSubmissions() throws Exception {
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        PaymentRequest req = new PaymentRequest(
                "E2E-SGD-20261219-001",
                "SG98DBS0001001",
                "IN12HDFC0002002",
                new BigDecimal("25000.00"),
                "SGD"
        );

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    ingressService.acceptPayment(req);
                    succeeded.incrementAndGet();
                } catch (Exception e) {
                    rejected.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }

        start.countDown();
        done.await(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, succeeded.get(), "Exactly one payment must succeed");
        assertEquals(9, rejected.get(), "All 9 concurrent duplicates must be rejected");
    }
}