package com.deviris.mssettings.security;

import java.util.Map;

public final class AuthContext {

	private static final ThreadLocal<Map<String, Object>> CURRENT = new ThreadLocal<>();

	private AuthContext() {
	}

	public static void set(Map<String, Object> claims) {
		CURRENT.set(claims);
	}

	public static Map<String, Object> get() {
		return CURRENT.get();
	}

	public static void clear() {
		CURRENT.remove();
	}
}
