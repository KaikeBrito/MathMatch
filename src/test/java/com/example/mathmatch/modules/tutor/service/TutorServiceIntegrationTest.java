package com.example.mathmatch.modules.tutor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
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

import com.example.mathmatch.modules.auth.model.Role; // Ajuste o pacote se necessário
import com.example.mathmatch.modules.auth.model.User; // Ajuste o pacote
import com.example.mathmatch.modules.auth.repository.UserRepository; // Ajuste o pacote
import com.example.mathmatch.modules.files.FileStorageService;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class TutorServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @MockitoBean
    private JavaMailSender javaMailSender;

    @MockitoBean 
    private FileStorageService fileStorageService;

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
        registry.add("application.security.jwt.expiration-seconds", () -> 3600);
        registry.add("spring.mail.username", () -> "test@mathmatch.com");
        registry.add("spring.mail.password", () -> "password");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "587");
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
    }

    @Autowired
    private TutorService tutorService;

    @Autowired
    private TutorProfileRepository tutorProfileRepository;
    
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @BeforeEach
    void setup() {
        MimeMessage mimeMessage = new MimeMessage((Session) null);
        when(javaMailSender.createMimeMessage()).thenReturn(mimeMessage);
    }

    @AfterEach
    void tearDown() {
        tutorProfileRepository.deleteAll();
        userRepository.deleteAll();
        if (redisTemplate.getConnectionFactory() != null) {
            redisTemplate.getConnectionFactory().getConnection().serverCommands().flushAll();
        }
    }

    private TutorProfile createTutorInDb(String name, String bio, Double hourlyRate) {
        User user = User.builder()
                .name(name)
                .email(name.toLowerCase().replace(" ", "") + "@test.com")
                .password("123456")
                .role(Role.TUTOR)
                .build();
        user = userRepository.save(user);

        TutorProfile profile = TutorProfile.builder()
                .user(user)
                //.id(user.getId()) // Assumindo @MapsId ou mesmo ID
                .bio(bio)
                .hourlyRateCents((int) (hourlyRate * 100))
                .subjects(List.of("Math"))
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
        assertThat(response.getBio()).isEqualTo("Bio Original");

        String redisKey = "tutors::" + userId.toString();
        
        Object cachedValue = redisTemplate.opsForValue().get(redisKey);
        
        assertThat(cachedValue).isNotNull();
        assertThat(cachedValue.toString()).contains("Bio Original");
    }

    @Test
    @DisplayName("Cache Hit: getProfile deve retornar dados do Redis sem ir ao Banco")
    void shouldReturnDataFromRedisAvoidingDatabase() {
        TutorProfile profile = createTutorInDb("Hit User", "Bio Banco", 50.0);
        UUID userId = profile.getId();

        String redisKey = "tutors::" + userId.toString();
        
        TutorResponse cachedDto = TutorResponse.builder()
                .id(userId)
                .name("Hit User")
                .bio("Bio Cache") 
                .hourlyRateCents(5000L)
                .build();

        redisTemplate.opsForValue().set(redisKey, cachedDto);

        TutorResponse result = tutorService.getProfile(userId);

        assertThat(result.getBio()).isEqualTo("Bio Cache");
    }

    @Test
    @DisplayName("Cache Eviction: updateProfile deve atualizar Banco e limpar o Redis")
    void shouldUpdateDatabaseAndEvictCache() {
        TutorProfile profile = createTutorInDb("Evict User", "Bio Antiga", 20.0);
        UUID userId = profile.getId();
        
        tutorService.getProfile(userId);
        
        String redisKey = "tutors::" + userId.toString();
        assertThat(redisTemplate.hasKey(redisKey)).isTrue(); 

        TutorProfileRequest updateRequest = new TutorProfileRequest();
        updateRequest.setBio("Bio Nova");
        updateRequest.setHourlyRateCents(8000);

        tutorService.updateProfile(userId, updateRequest);

        TutorProfile dbProfile = tutorProfileRepository.findById(userId).orElseThrow();
        assertThat(dbProfile.getBio()).isEqualTo("Bio Nova");

        Object cacheAfterUpdate = redisTemplate.opsForValue().get(redisKey);
        assertThat(cacheAfterUpdate).isNull();
    }
}