package com.example.mathmatch.modules.gamification.service;

import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GamificationSchedulerTest {

    @Test
    void tick_shouldProcessBatch() {
        GamificationService service = mock(GamificationService.class);
        GamificationScheduler scheduler = new GamificationScheduler(service);

        scheduler.tick();

        verify(service).processCompletedLessonsBatch(200);
    }
}

