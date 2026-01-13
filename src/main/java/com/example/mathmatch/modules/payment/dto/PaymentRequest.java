package com.example.mathmatch.modules.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

import com.example.mathmatch.modules.payment.enums.PaymentMethod;

@Data
@AllArgsConstructor 
@NoArgsConstructor  
public class PaymentRequest {
 private UUID bookingId;
 private PaymentMethod method;
}