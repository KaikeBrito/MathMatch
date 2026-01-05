package com.example.mathmatch.modules.notifications.impl;

import com.example.mathmatch.modules.notifications.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ConsoleNotificationService implements NotificationService {

    @Override
    public void sendPaymentConfirmation(String toEmail, String studentName, String tutorName, String date) {
        log.info("📧 [EMAIL SIMULADO] Para: {}\nAssunto: Pagamento Confirmado!\nCorpo: Olá {}, sua aula com {} em {} está confirmada!", 
                toEmail, studentName, tutorName, date);
    }

    @Override
    public void sendClassReminder(String toEmail, String studentName, String link) {
        log.info("🔔 [PUSH SIMULADO] Para: {}\nAssunto: Sua aula começa em 15 min!\nCorpo: Olá {}, prepare-se. Link: {}", 
                toEmail, studentName, link);
    }
}