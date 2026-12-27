package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.UiConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UiConfigEntityRepository extends JpaRepository<UiConfigEntity, Long> {

	List<UiConfigEntity> findAllByOrderBySeqNoAscConfigEntityIdAsc();
}
