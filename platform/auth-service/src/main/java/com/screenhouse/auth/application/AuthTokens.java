package com.screenhouse.auth.application;

public record AuthTokens(String accessToken, String refreshToken, String tokenType, long expiresIn) { }
