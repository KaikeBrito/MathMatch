package com.example.mathmatch.modules.tutor.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import com.example.mathmatch.modules.tutor.dto.SubjectResponse;
import com.example.mathmatch.modules.tutor.model.Subject;
import com.example.mathmatch.modules.tutor.repository.SubjectRepository;

class SubjectControllerTest {

    @Test
    void listAll_returnsSortedSubjects() {
        SubjectRepository repo = mock(SubjectRepository.class);
        UUID idA = UUID.randomUUID();
        UUID idB = UUID.randomUUID();
        when(repo.findAll(Sort.by(Sort.Direction.ASC, "name"))).thenReturn(List.of(
                Subject.builder().id(idB).name("B").build(),
                Subject.builder().id(idA).name("A").build()
        ));

        SubjectController controller = new SubjectController(repo);

        List<SubjectResponse> list = controller.listAll();
        assertThat(list).hasSize(2);
        assertThat(list.get(0).name()).isEqualTo("B");
        assertThat(list.get(1).name()).isEqualTo("A");
    }
}
