package com.deviris.mssettings.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class AuthFilter extends OncePerRequestFilter {

	private final AuthTokenService authTokenService;
	private final ObjectMapper objectMapper;
	private final String publicLoginEntity;

	public AuthFilter(
			AuthTokenService authTokenService,
			ObjectMapper objectMapper,
			@Value("${auth.public-login-entity:USER_LOGIN}") String publicLoginEntity) {
		this.authTokenService = authTokenService;
		this.objectMapper = objectMapper;
		this.publicLoginEntity = publicLoginEntity;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
			return true;
		}
		String path = normalizedPath(request);

		// Only login endpoint is public among app APIs.
		if (path.endsWith("/auth/login")) {
			return true;
		}

		// Dynamic login form config must load before the user has a token.
		if (("GET".equalsIgnoreCase(request.getMethod()) || "HEAD".equalsIgnoreCase(request.getMethod()))
				&& path.contains("/ui-config")) {
			String entityName = request.getParameter("entityName");
			if (entityName != null && publicLoginEntity.equalsIgnoreCase(entityName.trim())) {
				return true;
			}
		}

		// Protect business APIs + API docs. Leave unrelated static paths alone.
		return !(path.startsWith("/api/")
				|| path.startsWith("/api-docs")
				|| path.startsWith("/swagger")
				|| path.startsWith("/v3/api-docs"));
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		try {
			String header = request.getHeader("Authorization");
			if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
				writeUnauthorized(response, "Authentication required. Use Authorization: Bearer <access_token>.");
				return;
			}
			String token = header.substring(7).trim();
			Map<String, Object> claims = authTokenService.parseAndValidate(token);
			AuthContext.set(claims);
			filterChain.doFilter(request, response);
		} catch (com.deviris.mssettings.exception.UnauthorizedException ex) {
			writeUnauthorized(response, ex.getMessage());
		} finally {
			AuthContext.clear();
		}
	}

	private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		Map<String, Object> body = new HashMap<>();
		body.put("timestamp", Instant.now().toString());
		body.put("status", 401);
		body.put("error", "Unauthorized");
		body.put("message", message);
		objectMapper.writeValue(response.getOutputStream(), body);
	}

	private static String normalizedPath(HttpServletRequest request) {
		String uri = request.getRequestURI();
		String context = request.getContextPath();
		if (context != null && !context.isEmpty() && uri.startsWith(context)) {
			uri = uri.substring(context.length());
		}
		return uri.toLowerCase(Locale.ROOT);
	}
}
