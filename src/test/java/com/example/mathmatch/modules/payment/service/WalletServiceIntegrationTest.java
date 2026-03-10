package com.example.mathmatch.modules.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.payment.dto.WithdrawRequestDTO;
import com.example.mathmatch.modules.payment.enums.TransactionStatus;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Wallet;
import com.example.mathmatch.modules.payment.model.WalletTransaction;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.payment.repository.WalletTransactionRepository;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
class WalletServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @MockitoBean
    private PaymentGateway paymentGateway;

    @MockitoBean private com.example.mathmatch.modules.payment.gateway.InvoiceGateway invoiceGateway;
    
    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public JavaMailSender javaMailSender() { return mock(JavaMailSender.class); }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", redis::getFirstMappedPort);
        
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "update");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("application.api.base-url", () -> "http://localhost:8080");
        registry.add("application.frontend.base-url", () -> "http://localhost:3000");
        
        registry.add("application.security.jwt.secret-key", () -> "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970");
        registry.add("application.security.jwt.expiration", () -> 3600000);
        registry.add("application.security.jwt.refresh-token", () -> 86400000);
        
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        registry.add("application.payment.webhook-secret", () -> "test-secret-key-123");
        
        registry.add("asaas.api.url", () -> "http://mock-asaas.com"); // URL Fictícia
        registry.add("asaas.api.key", () -> "mock-key");              // Chave Fictícia
       
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
        
        registry.add("application.meeting.livekit.url", () -> "wss://mock-livekit.com");
        registry.add("application.meeting.livekit.api-key", () -> "mock-key");
        registry.add("application.meeting.livekit.api-secret", () -> "mock-secret-key-that-must-be-long-enough");
        
        registry.add("spring.mail.username", () -> "test@mathmatch.com");
        registry.add("spring.mail.password", () -> "password");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "587");
    }

    @Autowired private WalletService walletService;
    @Autowired private WalletRepository walletRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private WalletTransactionRepository transactionRepository;
    @Autowired private RedisConnectionFactory redisConnectionFactory;

    private TutorProfile tutor;

    @BeforeEach
    void setup() {
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        tutorProfileRepository.deleteAll();
        userRepository.deleteAll();
        try { redisConnectionFactory.getConnection().serverCommands().flushAll(); } catch (Exception e) {}

        // CORREÇÃO ANTERIOR: Definindo Role
        User user = userRepository.save(User.builder()
                .name("Tutor Rich")
                .email("rich@test.com")
                .password("123")
                .role(com.example.mathmatch.modules.auth.model.Role.TUTOR) // Role Obrigatória
                .build());
        
        tutor = tutorProfileRepository.save(TutorProfile.builder().user(user).build());
    }

    // Método auxiliar para garantir integridade dos dados no teste
    private void linkWalletToTutor(Wallet wallet) {
        tutor.setWallet(wallet); // Atualiza referência em memória
        tutorProfileRepository.save(tutor); // Atualiza no banco se necessário (depende do cascade)
    }

    @Test
    @DisplayName("Integration: Saque completo (Fluxo Feliz)")
    void shouldCompleteWithdrawalFlow() {
        Wallet wallet = Wallet.builder()
                .tutor(tutor)
                .balanceCents(10000)
                .gatewayAccountId("acct_test")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();
        
        wallet = walletRepository.save(wallet);
        linkWalletToTutor(wallet); // <--- CORREÇÃO CRÍTICA: Garante que tutor.getWallet() não seja null

        WithdrawRequestDTO request = new WithdrawRequestDTO(5000); 

        walletService.requestWithdraw(tutor.getId(), request);

        Wallet updatedWallet = walletRepository.findById(wallet.getId()).orElseThrow();
        assertEquals(5000, updatedWallet.getBalanceCents());

        WalletTransaction tx = transactionRepository.findAll().get(0);
        assertEquals(TransactionStatus.COMPLETED, tx.getStatus());
    }

    @Test
    @DisplayName("Integration: Rollback Automático (Estorno) em falha bancária")
    void shouldRollbackIfGatewayFails() {
        Wallet wallet = Wallet.builder()
                .tutor(tutor)
                .balanceCents(10000)
                .gatewayAccountId("acct_fail")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();
        
        wallet = walletRepository.save(wallet);
        linkWalletToTutor(wallet); // <--- CORREÇÃO CRÍTICA

        doThrow(new RuntimeException("Erro Pix Indisponível"))
            .when(paymentGateway).transferFunds(anyString(), anyInt());

        WithdrawRequestDTO request = new WithdrawRequestDTO(5000);

        try {
            walletService.requestWithdraw(tutor.getId(), request);
        } catch (Exception e) {
            // Ignora erro esperado
        }

        Wallet finalWallet = walletRepository.findById(wallet.getId()).orElseThrow();
        assertEquals(10000, finalWallet.getBalanceCents());

        WalletTransaction tx = transactionRepository.findAll().get(0);
        assertEquals(TransactionStatus.FAILED, tx.getStatus());
    }

    @Test
    @DisplayName("Concurrency: Prevenção de Saque Duplo (Race Condition)")
    void shouldPreventDoubleWithdrawWithLocks() throws InterruptedException {
        Wallet wallet = Wallet.builder()
                .tutor(tutor)
                .balanceCents(10000)
                .gatewayAccountId("acct_race")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();
        
        wallet = walletRepository.save(wallet);
        linkWalletToTutor(wallet); // <--- CORREÇÃO CRÍTICA: Sem isso, o mock do gateway lança NPE nas threads

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        WithdrawRequestDTO request = new WithdrawRequestDTO(10000); 

        Runnable task = () -> {
            try {
                walletService.requestWithdraw(tutor.getId(), request);
                successCount.incrementAndGet();
            } catch (Exception e) {
                // Se der erro 502 aqui, é bug. Se der 400 (saldo insuficiente), é o esperado.
                // System.out.println("Erro na thread: " + e.getMessage()); 
                failCount.incrementAndGet();
            } finally {
                latch.countDown();
            }
        };

        executor.submit(task);
        executor.submit(task);

        latch.await();

        assertEquals(1, successCount.get(), "Apenas 1 saque deve funcionar");
        assertEquals(1, failCount.get(), "O segundo saque deve falhar por falta de saldo");

        Wallet finalWallet = walletRepository.findById(wallet.getId()).get();
        assertEquals(0, finalWallet.getBalanceCents());
    }
}