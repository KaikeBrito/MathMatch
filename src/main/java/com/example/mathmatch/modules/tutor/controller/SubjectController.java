package com.example.mathmatch.modules.tutor.controller;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mathmatch.modules.tutor.dto.SubjectResponse;
import com.example.mathmatch.modules.tutor.repository.SubjectRepository;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/subjects")
@RequiredArgsConstructor
public class SubjectController {

    private final SubjectRepository subjectRepository;

    @GetMapping
    public List<SubjectResponse> listAll() {
        return subjectRepository.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .map(s -> new SubjectResponse(s.getId(), s.getName()))
                .toList();
    }
}
