package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.LoginRequest;
import com.deviris.mssettings.dto.LoginResponse;

public interface AuthService {
	LoginResponse login(LoginRequest request);
}
