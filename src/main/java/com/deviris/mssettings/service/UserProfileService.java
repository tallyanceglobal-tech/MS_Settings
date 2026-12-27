package com.deviris.mssettings.service;

import com.deviris.mssettings.dto.UserProfileResponse;

public interface UserProfileService {

	UserProfileResponse getCurrentUser();

	UserProfileResponse getByUserId(Long userId);
}
