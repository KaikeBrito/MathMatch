package com.example.mathmatch.modules.notifications.enums;

public enum NotificationType {
	PAYMENT_CONFIRMATION("payment-confirmation-template", "Pagamento Confirmado! ✅"),
    CLASS_REMINDER("class-reminder-template", "Lembrete: Sua aula começa em breve ⏳"),
    PASSWORD_RESET("password-reset-template", "Recuperação de Senha 🔑"),
    ACCOUNT_VERIFICATION("account-verification-template", "Bem-vindo! Ative sua conta 🚀"),
    BOOKING_CANCELLATION("booking-cancellation-template", "Aviso de Cancelamento de Reserva 🚫");
	
    private final String templateName;
    private final String subject;
    
    NotificationType(String templateName, String subject) {
        this.templateName = templateName;
        this.subject = subject;
    }

    public String getTemplateName() {
        return templateName;
    }

	public String getSubject() {
		return subject;
	}
    
}