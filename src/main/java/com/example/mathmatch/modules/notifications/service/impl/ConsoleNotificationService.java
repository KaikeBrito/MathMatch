package com.example.mathmatch.modules.notifications.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import com.example.mathmatch.modules.notifications.service.NotificationService;

/**
 * Implementação de "Mock" para notificações.
 * Útil para desenvolvimento local sem configurar SMTP.
 * Se o EmailNotificationService estiver marcado com @Primary, este será ignorado pelo Spring.
 */
@Slf4j
@Service
public class ConsoleNotificationService implements NotificationService {

    @Override
    public void sendPaymentConfirmation(String toEmail, String studentName, String tutorName, String date, String meetingLink) {
        log.info("""
                📧 [EMAIL SIMULADO] Pagamento Confirmado!
                Para: {}
                Olá {}, sua aula com {} em {} está garantida.
                
                🔗 LINK DA AULA: {}
                (Guarde este link ou acesse pelo painel)
                """, toEmail, studentName, tutorName, date, meetingLink);
    }

    @Override
    public void sendClassReminder(String toEmail, String studentName, String link) {
        log.info("""
                🔔 [PUSH SIMULADO] Lembrete de Aula
                Para: {}
                Assunto: Sua aula começa em 15 min!
                Corpo: Olá {}, prepare-se. Link: {}
                """, toEmail, studentName, link);
    }

    @Override
    public void sendPasswordReset(String toEmail, String userName, String resetLink) {
        log.info("""
                🔑 [EMAIL SIMULADO] Recuperação de Senha
                Para: {}
                Olá {}, recebemos um pedido para redefinir sua senha.
                
                🔗 CLIQUE AQUI PARA RESETAR: {}
                (Este link expira em 30 minutos)
                """, toEmail, userName, resetLink);
    }

    @Override
    public void sendAccountVerification(String toEmail, String userName, String verificationLink) {
        log.info("""
                🚀 [EMAIL SIMULADO] Bem-vindo ao MathMatch!
                Para: {}
                Olá {}, obrigado pelo cadastro.
                
                🔗 CLIQUE PARA ATIVAR CONTA: {}
                """, toEmail, userName, verificationLink);
    }
    
    @Override
    public void  sendBookingCancellation(String toEmail, String studentName) {
        log.info("""
                🚀 [EMAIL SIMULADO] Bem-vindo ao MathMatch!
                Para: {}
                Notamos que o pagamento da sua reserva não foi identificado em 15 minutos
                Sua reserva foi cancelada automaticamente
                Se ainda quiser a aula, por favor faça um novo agendamento.
                """, toEmail, studentName);
    }

    @Override
    public void sendVerificationApproved(String toEmail, String tutorName) {
        log.info("""
                ✅ [EMAIL SIMULADO] Perfil Verificado!
                Para: {}
                Parabéns {}, seu perfil foi verificado. Agora você aparece nas buscas!
                """, toEmail, tutorName);
    }

    @Override
    public void sendVerificationRejected(String toEmail, String tutorName, String reason) {
        log.info("""
                ❌ [EMAIL SIMULADO] Documentação Não Aprovada
                Para: {}
                Olá {}, seus documentos não foram aprovados.
                Motivo: {}
                """, toEmail, tutorName, reason);
    }

    @Override
    public void sendVerificationResubmission(String toEmail, String tutorName, String notes) {
        log.info("""
                🔄 [EMAIL SIMULADO] Correção Necessária
                Para: {}
                Olá {}, solicitamos que corrija seus documentos.
                Observações: {}
                """, toEmail, tutorName, notes);
    }
}