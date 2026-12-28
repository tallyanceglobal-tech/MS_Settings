package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.BusinessUnit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BusinessUnitRepository extends JpaRepository<BusinessUnit, Long> {

	List<BusinessUnit> findByTenantIdOrderByOrgIdAsc(Long tenantId);

	Optional<BusinessUnit> findByOrgIdAndTenantId(Long orgId, Long tenantId);

	/** Search matches orgId OR name. */
	@Query("""
			SELECT b FROM BusinessUnit b
			WHERE b.tenantId = :tenantId
			  AND (
			    CONCAT(b.orgId, '') LIKE CONCAT('%', CONCAT(:search, '%'))
			    OR LOWER(COALESCE(b.name, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			  )
			ORDER BY b.orgId
			""")
	List<BusinessUnit> searchByTenantIdAndOrgIdOrName(
			@Param("tenantId") Long tenantId,
			@Param("search") String search);
}
