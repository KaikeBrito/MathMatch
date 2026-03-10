package com.example.mathmatch.modules.tutor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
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

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.files.FileStorageService;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.tutor.dto.AvailabilityRequest;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.Subject;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.SubjectRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import jakarta.mail.internet.MimeMessage;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class TutorServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @TestConfiguration
    @EnableCaching
    static class TestConfig {
        @Bean
        @Primary
        public JavaMailSender javaMailSender() {
            JavaMailSender mailSender = mock(JavaMailSender.class);
            MimeMessage mimeMessage = mock(MimeMessage.class);
            when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
            return mailSender;
        }
    }

    
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", redis::getFirstMappedPort);
        registry.add("spring.cache.type", () -> "redis");
        
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "update");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("application.api.base-url", () -> "http://localhost:8080");
        registry.add("application.frontend.base-url", () -> "http://localhost:3000");
        
        registry.add("application.security.jwt.secret-key", () -> "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970");
        registry.add("application.security.jwt.expiration", () -> 3600000);
        registry.add("application.security.jwt.refresh-token", () -> 86400000);
        
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        registry.add("application.payment.webhook-secret", () -> "test-secret-key-123");
        
        registry.add("asaas.api.url", () -> "http://mock-asaas.com"); 
        registry.add("asaas.api.key", () -> "mock-key");              
       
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
    

    @Autowired private TutorService tutorService;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private AvailabilitySlotRepository availabilitySlotRepository;
    @Autowired private RedisConnectionFactory redisConnectionFactory;
    @Autowired private CacheManager cacheManager;

    @MockitoBean private FileStorageService fileStorageService;
    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private InvoiceGateway invoiceGateway;

    @BeforeEach
    void setup() {
        try {
            if (!redisConnectionFactory.getConnection().isClosed()) {
                redisConnectionFactory.getConnection().serverCommands().flushAll();
            }
        } catch (Exception e) {}
        
        availabilitySlotRepository.deleteAll();
        tutorProfileRepository.deleteAll();
        userRepository.deleteAll();
        
        if (cacheManager.getCache("tutors") != null) cacheManager.getCache("tutors").clear();
        if (cacheManager.getCache("tutor-slots") != null) cacheManager.getCache("tutor-slots").clear();
    }

    private TutorProfile createTutorInDb(String name, String bio, Double hourlyRate) {
        User user = User.builder()
                .name(name)
                .email(name.toLowerCase().replace(" ", "") + "@test.com")
                .password("123456")
                .role(Role.TUTOR)
                .active(true)
                .build();
        user = userRepository.save(user);

        Subject mathSubject = subjectRepository.findByName("Math")
                .orElseGet(() -> subjectRepository.save(new Subject(null, "Math")));
        
        TutorProfile profile = TutorProfile.builder()
                .user(user)
                .bio(bio)
                .hourlyRateCents((int) (hourlyRate * 100))
                .subjects(Set.of())
                .build();
        return tutorProfileRepository.save(profile);
    }

    @Test
    @DisplayName("Cache Miss: getProfile deve buscar no Banco, salvar no Redis e retornar")
    void shouldCacheProfileAfterFetchingFromDatabase() {
        TutorProfile profile = createTutorInDb("Miss User", "Bio Original", 50.0);
        UUID userId = profile.getId();

        TutorResponse response = tutorService.getProfile(userId);
        assertThat(response).isNotNull();
        assertThat(response.bio()).isEqualTo("Bio Original");

        Cache cache = cacheManager.getCache("tutors");
        assertThat(cache).isNotNull();

        Cache.ValueWrapper wrapper = cache.get(userId);
        if (wrapper == null) {
            wrapper = cache.get(userId.toString());
        }
        
        assertThat(wrapper).isNotNull(); 
        assertThat(wrapper.get()).isNotNull();
        
        TutorResponse cachedValue = (TutorResponse) wrapper.get();
        assertThat(cachedValue.bio()).isEqualTo("Bio Original");
    }

    @Test
    @DisplayName("Cache Hit: getProfile deve retornar dados do Redis sem ir ao Banco")
    void shouldReturnDataFromRedisAvoidingDatabase() {
        TutorProfile profile = createTutorInDb("Hit User", "Bio Banco", 50.0);
        UUID userId = profile.getId();
        
        TutorResponse primeiraChamada = tutorService.getProfile(userId);
        assertThat(primeiraChamada.bio()).isEqualTo("Bio Banco");

        profile.setBio("Bio Hackeada Pelo Banco");
        tutorProfileRepository.save(profile);

        TutorResponse segundaChamada = tutorService.getProfile(userId);

        assertThat(segundaChamada.bio()).isEqualTo("Bio Banco"); 
    }

    @Test
    @DisplayName("Cache Eviction: updateProfile deve atualizar Banco e limpar o Redis")
    void shouldUpdateDatabaseAndEvictCache() {
        TutorProfile profile = createTutorInDb("Evict User", "Bio Antiga", 20.0);
        UUID userId = profile.getId();
        
        tutorService.getProfile(userId);
        Cache cache = cacheManager.getCache("tutors");
        assertThat(cache).isNotNull(); 

        Object cachedValue = cache.get(userId) != null ? cache.get(userId).get() : 
                             (cache.get(userId.toString()) != null ? cache.get(userId.toString()).get() : null);
        
        assertThat(cachedValue).isNotNull();
        
        // Atualiza Perfil
        TutorProfileRequest updateRequest = TutorProfileRequest.builder()
                .bio("Bio Nova")
                .hourlyRateCents(8000)
                .subjects(List.of("Physics"))
                .build();
        
        tutorService.updateProfile(userId, updateRequest);

        // Verifica Banco
        TutorProfile dbProfile = tutorProfileRepository.findById(userId).orElseThrow();
        assertThat(dbProfile.getBio()).isEqualTo("Bio Nova");
        
        // Verifica Eviction (Cache deve estar vazio/nulo)
        assertThat(cache.get(userId)).isNull();
    }

    @Test
    @DisplayName("Integração: Deve adicionar disponibilidade e limpar cache de slots")
    void shouldAddAvailabilityAndEvictCache() {
        TutorProfile profile = createTutorInDb("Slot User", "Bio", 50.0);
        UUID userId = profile.getId();
        
        Cache cache = cacheManager.getCache("tutor-slots");
        cache.put(userId, List.of("DADOS ANTIGOS"));

        AvailabilityRequest request = new AvailabilityRequest(
        	    LocalDateTime.now().plusDays(1).withHour(10).withMinute(0),
        	    LocalDateTime.now().plusDays(1).withHour(11).withMinute(0)
        	);
        
        tutorService.addAvailability(userId, request);

        List<AvailabilitySlot> slots = availabilitySlotRepository.findAllByTutorUserIdAndStartTimeAfterOrderByStartTime(userId, LocalDateTime.now());
        assertThat(slots).hasSize(1);

        assertThat(cache.get(userId)).isNull();
    }
}