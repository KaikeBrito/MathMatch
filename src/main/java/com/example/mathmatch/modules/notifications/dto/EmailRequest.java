package com.example.mathmatch.modules.notifications.dto;

import java.io.Serializable;
import java.util.Map;

import com.example.mathmatch.modules.notifications.enums.NotificationType;

public record EmailRequest(
	    NotificationType type, 
	    String to, 
	    Map<String, String> params
	) implements Serializable {}