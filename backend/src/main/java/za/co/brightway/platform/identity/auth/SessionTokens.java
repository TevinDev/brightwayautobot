package za.co.brightway.platform.identity.auth;

public record SessionTokens(String accessToken, String refreshToken, long refreshExpiresInSeconds) {
}
