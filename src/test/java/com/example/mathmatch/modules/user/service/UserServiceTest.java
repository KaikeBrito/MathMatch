package com.example.mathmatch.modules.user.service;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.user.dto.UpdateUserRequestDTO;
import com.example.mathmatch.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserServiceTest {

    @Test
    void getUserProfile_shouldThrowWhenMissing() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findById(any())).thenReturn(Optional.empty());

        UserService service = new UserService(repo);

        assertThatThrownBy(() -> service.getUserProfile(UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateMyProfile_shouldPersistNameAndPhone() {
        UserRepository repo = mock(UserRepository.class);
        UUID id = UUID.randomUUID();
        User user = User.builder()
                .id(id)
                .name("Old")
                .phone("1")
                .email("u@test.com")
                .password("x")
                .role(Role.STUDENT)
                .active(true)
                .build();

        when(repo.findById(id)).thenReturn(Optional.of(user));
        when(repo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserService service = new UserService(repo);
        var resp = service.updateMyProfile(id, new UpdateUserRequestDTO("New", "999"));

        assertThat(resp.name()).isEqualTo("New");
        assertThat(resp.phone()).isEqualTo("999");
    }
}

