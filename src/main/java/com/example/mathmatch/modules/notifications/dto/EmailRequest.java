package com.example.mathmatch.modules.notifications.dto;

import java.io.Serializable;
import java.util.Map;

public record EmailRequest(
    String type,
    String to,
    Map<String, String> params
) implements Serializable {}