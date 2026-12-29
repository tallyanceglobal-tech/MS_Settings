package com.deviris.mssettings.security;

import com.deviris.mssettings.entity.CoreSettingMenu;
import com.deviris.mssettings.service.MenuCatalogService;
import com.deviris.mssettings.service.RoleAccessService;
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
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class PermissionFilter extends OncePerRequestFilter {

	private final RoleAccessService roleAccessService;
	private final MenuCatalogService menuCatalogService;
	private final ObjectMapper objectMapper;
	private final String publicLoginEntity;

	public PermissionFilter(
			RoleAccessService roleAccessService,
			MenuCatalogService menuCatalogService,
			ObjectMapper objectMapper,
			@Value("${auth.public-login-entity:USER_LOGIN}") String publicLoginEntity) {
		this.roleAccessService = roleAccessService;
		this.menuCatalogService = menuCatalogService;
		this.objectMapper = objectMapper;
		this.publicLoginEntity = publicLoginEntity;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
			return true;
		}
		if (AuthContext.get() == null) {
			return true;
		}
		String path = normalizedPath(request);
		if (path.endsWith("/auth/login")) {
			return true;
		}
		if (path.contains("/ui-config")) {
			String entityName = request.getParameter("entityName");
			if (entityName != null && publicLoginEntity.equalsIgnoreCase(entityName.trim())) {
				return true;
			}
		}
		return isBootstrapPath(path);
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		try {
			String path = normalizedPath(request);
			Set<String> permissions = roleAccessService.permissionNamesForCurrentUser();
			Long tenantId = roleAccessService.resolveTenantIdForCurrentUser();
			List<CoreSettingMenu> menus = menuCatalogService.menusForTenant(tenantId);

			CoreSettingMenu matched = matchMenu(path, request.getParameter("entityName"), menus);
			if (isLookupManageWrite(path, request.getMethod())) {
				CoreSettingMenu lookupMenu = findCoreLookupMenu(menus);
				if (lookupMenu != null) {
					matched = lookupMenu;
				}
			}
			if (matched != null && StringUtils.hasText(matched.getPerName())
					&& !permissions.contains(matched.getPerName().trim().toLowerCase(Locale.ROOT))) {
				writeForbidden(response, "Permission denied for this resource.");
				return;
			}

			if (matched == null && requiresAnyMenuPermission(path) && permissions.isEmpty()) {
				writeForbidden(response, "Permission denied for this resource.");
				return;
			}

			filterChain.doFilter(request, response);
		} catch (com.deviris.mssettings.exception.ForbiddenException
				| com.deviris.mssettings.exception.UnauthorizedException ex) {
			writeForbidden(response, ex.getMessage());
		}
	}

	private boolean isBootstrapPath(String path) {
		return path.contains("/users")
				|| path.contains("/tenant-preferences")
				|| path.contains("/setting-menus");
	}

	private boolean requiresAnyMenuPermission(String path) {
		return path.startsWith("/api/")
				&& !path.startsWith("/api-docs")
				&& !path.startsWith("/swagger");
	}

	private boolean isLookupManageWrite(String path, String method) {
		if (!"POST".equalsIgnoreCase(method) && !"PUT".equalsIgnoreCase(method)) {
			return false;
		}
		return path.contains("/lookup-values") || path.contains("/lookup-types");
	}

	private CoreSettingMenu findCoreLookupMenu(List<CoreSettingMenu> menus) {
		CoreSettingMenu fallback = null;
		for (CoreSettingMenu menu : menus) {
			if (menu == null || !StringUtils.hasText(menu.getUiName())) {
				continue;
			}
			String normalized = menu.getUiName().replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
			if (normalized.contains("core") && normalized.contains("lookup")) {
				return menu;
			}
			if (fallback == null && (normalized.equals("lookup")
					|| normalized.equals("lookups")
					|| normalized.equals("managelookups")
					|| normalized.equals("managelookup"))) {
				fallback = menu;
			}
		}
		return fallback;
	}

	private CoreSettingMenu matchMenu(String path, String entityName, List<CoreSettingMenu> menus) {
		CoreSettingMenu best = null;
		int bestLen = -1;
		for (CoreSettingMenu menu : menus) {
			int score = matchScore(path, entityName, menu);
			if (score > bestLen) {
				best = menu;
				bestLen = score;
			}
		}
		return best;
	}

	private int matchScore(String path, String entityName, CoreSettingMenu menu) {
		if (StringUtils.hasText(menu.getUiUrl())) {
			String uiUrl = menu.getUiUrl().trim().toLowerCase(Locale.ROOT);
			if (path.contains(uiUrl)) {
				return uiUrl.length() + 1000;
			}
		}
		if (!StringUtils.hasText(menu.getUiName())) {
			return -1;
		}
		String slug = slug(menu.getUiName());
		String compact = slug.replace("-", "");
		if (StringUtils.hasText(entityName)) {
			String entitySlug = slug(entityName);
			if (entitySlug.equals(slug) || entitySlug.replace("-", "").equals(compact)) {
				return slug.length() + 500;
			}
		}
		if (slug.length() >= 3 && (path.contains("/" + slug) || path.contains(slug))) {
			return slug.length();
		}
		if (compact.length() >= 4 && path.replace("-", "").contains(compact)) {
			return compact.length();
		}
		return -1;
	}

	private static String slug(String value) {
		return value.trim()
				.toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9]+", "-")
				.replaceAll("^-+|-+$", "");
	}

	private void writeForbidden(HttpServletResponse response, String message) throws IOException {
		response.setStatus(HttpServletResponse.SC_FORBIDDEN);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		Map<String, Object> body = new HashMap<>();
		body.put("timestamp", Instant.now().toString());
		body.put("status", 403);
		body.put("error", "Forbidden");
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
