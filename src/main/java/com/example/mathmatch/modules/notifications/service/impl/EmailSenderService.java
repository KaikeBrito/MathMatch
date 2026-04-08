package com.example.mathmatch.modules.notifications.service.impl;

import com.example.mathmatch.modules.notifications.enums.NotificationType;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailSenderService { 

    private final JavaMailSender mailSender;
    private final SpringTemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String senderEmail;

    /**
     * Método genérico que processa qualquer template.
     * Deve ser chamado pelo seu Redis Consumer.
     * Nota: Removi @Async pois quem chama isso já é o Consumer (thread separada).
     */
    public void sendEmail(NotificationType type, String to, String subject, Map<String, Object> variables) {
        try {
            log.info("📧 [SMTP] Preparando email do tipo {}", type);
            log.debug("📧 [SMTP] Destinatário: {}", to);

            Context context = new Context();
            context.setVariables(variables);

            String htmlBody = templateEngine.process(type.getTemplateName(), context);

            sendHtmlEmail(to, subject, htmlBody);

        } catch (Exception e) {
            log.error("🔥 Erro ao processar template ou enviar email: {}", e.getMessage());
        }
    }

    private void sendHtmlEmail(String to, String subject, String htmlBody) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setFrom(senderEmail);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(htmlBody, true); 

        mailSender.send(message);
        log.info("✅ [SMTP] Email enviado com sucesso!");
    }
}