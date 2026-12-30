package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.DrawingEntryLayout;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DrawingEntryLayoutRepository extends JpaRepository<DrawingEntryLayout, Long> {

	@Query("""
			SELECT l FROM DrawingEntryLayout l
			WHERE UPPER(l.dataModule) = UPPER(:dataModule)
			  AND (l.tenantId = :tenantId OR l.tenantId IS NULL)
			""")
	List<DrawingEntryLayout> findForModule(@Param("dataModule") String dataModule, @Param("tenantId") Long tenantId);
}
