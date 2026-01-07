package com.example.mathmatch.modules.tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor 
@AllArgsConstructor 
public class TutorResponse implements Serializable { 

	private static final long serialVersionUID = 1L;
	private UUID id;
    private String name;
    private String bio;
    private Long hourlyRateCents;
    private List<String> subjects;
    private boolean verified;
    private String photoUrl;
    private Double rating;
    private Integer reviews;
}