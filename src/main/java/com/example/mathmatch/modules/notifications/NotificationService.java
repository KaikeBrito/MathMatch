package com.example.mathmatch.modules.notifications;

public interface NotificationService {
	void sendPaymentConfirmation(String toEmail, String studentName, String tutorName, String date);
    void sendClassReminder(String toEmail, String studentName, String link);
}
