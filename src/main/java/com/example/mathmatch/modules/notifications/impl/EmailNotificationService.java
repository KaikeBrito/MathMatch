package com.example.mathmatch.modules.notifications.impl;

import com.example.mathmatch.modules.notifications.NotificationService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
@Primary
@RequiredArgsConstructor
@Slf4j
public class EmailNotificationService implements NotificationService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String senderEmail;

    @Override
    @Async
    public void sendPaymentConfirmation(String toEmail, String studentName, String tutorName, String date, String meetingLink) {
        String safeStudent = HtmlUtils.htmlEscape(studentName);
        String safeTutor = HtmlUtils.htmlEscape(tutorName);

        log.info("📧 [SMTP] Enviando confirmação de pagamento para: {}", toEmail);

        String subject = "Pagamento Confirmado! Sua aula está garantida ✅";
        String content = String.format("""
            <div style="font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #ddd; border-radius: 10px;">
                <h2 style="color: #2c3e50;">Olá, %s!</h2>
                <p>Seu pagamento foi processado e sua aula com <strong>%s</strong> está confirmada.</p>
                <div style="background-color: #f9f9f9; padding: 15px; border-left: 5px solid #27ae60; margin: 20px 0;">
                    <p>📅 <strong>Data:</strong> %s</p>
                    <p>👨‍🏫 <strong>Tutor:</strong> %s</p>
                </div>
                <div style="text-align: center; margin: 30px 0;">
                    <a href="%s" style="background-color: #3498db; color: white; padding: 12px 25px; text-decoration: none; border-radius: 5px;">Acessar Sala de Aula</a>
                </div>
            </div>
            """, safeStudent, safeTutor, date, safeTutor, meetingLink);

        sendHtmlEmail(toEmail, subject, content);
    }

    @Override
    @Async
    public void sendClassReminder(String toEmail, String studentName, String link) {
        String safeName = HtmlUtils.htmlEscape(studentName);
        String subject = "Sua aula começa em 15 minutos! ⏳";
        String content = String.format("<h3>Olá, %s!</h3><p>Sua aula vai começar: <a href='%s'>Link</a></p>", safeName, link);
        sendHtmlEmail(toEmail, subject, content);
    }

    @Override
    @Async
    public void sendPasswordReset(String toEmail, String userName, String resetLink) {
        sendHtmlEmail(toEmail, "Recuperação de Senha", "Clique aqui: " + resetLink);
    }

    @Override
    @Async
    public void sendAccountVerification(String toEmail, String userName, String verificationLink) {
        sendHtmlEmail(toEmail, "Ative sua conta", "Clique aqui: " + verificationLink);
    }

    @Override
    @Async
    public void sendBookingCancellation(String toEmail, String studentName) {
        sendHtmlEmail(toEmail, "Reserva Cancelada", "O tempo de pagamento expirou.");
    }

    private void sendHtmlEmail(String to, String subject, String htmlBody) {
        try {
            if (to == null || !to.contains("@")) {
                log.warn("⚠️ Email inválido ignorado: {}", to);
                return;
            }

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(senderEmail);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);

            mailSender.send(message);
            log.info("✅ [SMTP] Email enviado para: {}", to);
        } catch (MessagingException | RuntimeException e) {
            log.error("🔥 Falha crítica ao enviar email para {}: {}", to, e.getMessage());
        }
    }
}