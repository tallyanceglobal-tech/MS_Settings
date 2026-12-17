package com.deviris.mssettings.security;

import com.deviris.mssettings.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AuthTokenService {

	private final SecretKey secretKey;
	private final long ttlSeconds;

	public AuthTokenService(
			@Value("${auth.token-secret}") String secret,
			@Value("${auth.token-ttl-seconds:900}") long ttlSeconds) {
		byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
		// HS256 requires >= 256-bit key material
		if (keyBytes.length < 32) {
			byte[] padded = new byte[32];
			System.arraycopy(keyBytes, 0, padded, 0, Math.min(keyBytes.length, 32));
			keyBytes = padded;
		}
		this.secretKey = Keys.hmacShaKeyFor(keyBytes);
		this.ttlSeconds = ttlSeconds;
	}

	public long getTtlSeconds() {
		return ttlSeconds;
	}

	public String issueAccessToken(Long userId, String username, String role) {
		Instant now = Instant.now();
		Instant exp = now.plusSeconds(ttlSeconds);
		return Jwts.builder()
				.issuer("tallyance-ms-settings")
				.subject(String.valueOf(userId))
				.claim("username", username)
				.claim("role", role == null ? "" : role)
				.claim("type", "access")
				.issuedAt(Date.from(now))
				.expiration(Date.from(exp))
				.signWith(secretKey)
				.compact();
	}

	public Map<String, Object> parseAndValidate(String token) {
		if (token == null || token.isBlank()) {
			throw new UnauthorizedException("Missing or invalid access token.");
		}
		try {
			Claims claims = Jwts.parser()
					.verifyWith(secretKey)
					.requireIssuer("tallyance-ms-settings")
					.build()
					.parseSignedClaims(token)
					.getPayload();

			if (!"access".equals(String.valueOf(claims.get("type")))) {
				throw new UnauthorizedException("Invalid access token type.");
			}

			Map<String, Object> out = new LinkedHashMap<>();
			out.put("userId", Long.parseLong(claims.getSubject()));
			out.put("username", String.valueOf(claims.get("username")));
			out.put("role", String.valueOf(claims.get("role")));
			out.put("exp", claims.getExpiration().toInstant().getEpochSecond());
			return out;
		} catch (ExpiredJwtException ex) {
			throw new UnauthorizedException("Access token has expired.");
		} catch (JwtException | IllegalArgumentException ex) {
			throw new UnauthorizedException("Invalid access token.");
		}
	}
}
