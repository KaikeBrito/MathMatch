package com.example.mathmatch.modules.notifications.service.impl;

import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.notifications.async.RedisStreamProducer;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import com.example.mathmatch.modules.notifications.enums.NotificationType;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
@Primary
@RequiredArgsConstructor
public class AsyncNotificationProducer implements NotificationService {

    private final RedisStreamProducer producer;
    private static final String PARAM_STUDENT_NAME = "studentName";
    private static final String PARAM_USER_NAME = "userName";
    
    @Override
    public void sendPaymentConfirmation(String to, String studentName, String tutorName, String date, String meetingLink) {
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_STUDENT_NAME, studentName);
        params.put("tutorName", tutorName);
        params.put("date", date);
        params.put("meetingLink", meetingLink);
        
        producer.publish(new EmailRequest(NotificationType.PAYMENT_CONFIRMATION, to, params));
    }
    
    @Override
    public void sendClassReminder(String to, String studentName, String link) {
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_STUDENT_NAME, studentName);
        params.put("link", link);

        producer.publish(new EmailRequest(NotificationType.CLASS_REMINDER, to, params));
    }

    @Override
    public void sendPasswordReset(String to, String userName, String resetLink) {
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_USER_NAME, userName);
        params.put("resetLink", resetLink);

        producer.publish(new EmailRequest(NotificationType.PASSWORD_RESET, to, params));
    }

    @Override
    public void sendAccountVerification(String to, String userName, String verificationLink) {
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_USER_NAME, userName);
        params.put("verificationLink", verificationLink);

        producer.publish(new EmailRequest(NotificationType.ACCOUNT_VERIFICATION, to, params));
    }

    @Override
    public void sendBookingCancellation(String to, String studentName) {
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_STUDENT_NAME, studentName);

        producer.publish(new EmailRequest(NotificationType.BOOKING_CANCELLATION, to, params));
    }

    @Override
    public void sendVerificationApproved(String to, String tutorName) {
        Map<String, String> params = new HashMap<>();
        params.put("tutorName", tutorName);

        producer.publish(new EmailRequest(NotificationType.VERIFICATION_APPROVED, to, params));
    }

    @Override
    public void sendVerificationRejected(String to, String tutorName, String reason) {
        Map<String, String> params = new HashMap<>();
        params.put("tutorName", tutorName);
        params.put("reason", reason);

        producer.publish(new EmailRequest(NotificationType.VERIFICATION_REJECTED, to, params));
    }

    @Override
    public void sendVerificationResubmission(String to, String tutorName, String notes) {
        Map<String, String> params = new HashMap<>();
        params.put("tutorName", tutorName);
        params.put("notes", notes);

        producer.publish(new EmailRequest(NotificationType.VERIFICATION_RESUBMISSION, to, params));
    }
}