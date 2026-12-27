package com.deviris.mssettings.service;

import com.deviris.mssettings.entity.CoreUser;

public interface CurrentUserService {

	Long requireCurrentUserId();

	CoreUser requireCurrentUser();

	void assertSelf(Long userId);
}
