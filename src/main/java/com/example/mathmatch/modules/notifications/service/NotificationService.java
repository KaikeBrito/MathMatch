package com.example.mathmatch.modules.notifications.service;

public interface NotificationService {
    void sendPaymentConfirmation(String toEmail, String studentName, String tutorName, String date, String meetingLink);
    
    void sendClassReminder(String toEmail, String studentName, String link);
    
    void sendPasswordReset(String toEmail, String userName, String resetLink);
    
    void sendAccountVerification(String toEmail, String userName, String verificationLink);
    
    void sendBookingCancellation(String toEmail, String studentName);

    void sendVerificationApproved(String toEmail, String tutorName);

    void sendVerificationRejected(String toEmail, String tutorName, String reason);

    void sendVerificationResubmission(String toEmail, String tutorName, String notes);
}
