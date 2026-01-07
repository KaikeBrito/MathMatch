package com.example.mathmatch.modules.payment.dto;

import com.example.mathmatch.modules.payment.model.PaymentMethod;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@AllArgsConstructor 
@NoArgsConstructor  
public class PaymentRequest {
 private UUID bookingId;
 private PaymentMethod method;
}