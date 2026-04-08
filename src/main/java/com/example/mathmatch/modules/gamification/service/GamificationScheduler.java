package com.example.mathmatch.modules.gamification.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@RequiredArgsConstructor
public class GamificationScheduler {

    private final GamificationService gamificationService;

    @Scheduled(fixedRate = 120000)
    @SchedulerLock(name = "gamification_tick", lockAtMostFor = "2m", lockAtLeastFor = "30s")
    public void tick() {
        gamificationService.processCompletedLessonsBatch(200);
    }
}

