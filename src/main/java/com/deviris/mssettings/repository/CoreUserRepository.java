package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CoreUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CoreUserRepository extends JpaRepository<CoreUser, Long> {

	Optional<CoreUser> findByUsernameIgnoreCase(String username);

	Optional<CoreUser> findByEmailIgnoreCase(String email);
}
