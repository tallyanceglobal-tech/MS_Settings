package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.UiConfigDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface UiConfigDetailRepository extends JpaRepository<UiConfigDetail, Long> {

	List<UiConfigDetail> findByConfigEntityIdIn(Collection<Long> configEntityIds);

	List<UiConfigDetail> findByConfigEntityId(Long configEntityId);
}
