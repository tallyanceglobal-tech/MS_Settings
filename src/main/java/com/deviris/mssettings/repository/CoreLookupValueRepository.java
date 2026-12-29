package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CoreLookupValue;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CoreLookupValueRepository extends JpaRepository<CoreLookupValue, Long> {

	@Query("""
			SELECT v FROM CoreLookupValue v
			WHERE LOWER(v.lookupType) = LOWER(:lookupType)
			  AND v.lookupCode <> '__TYPE__'
			""")
	Page<CoreLookupValue> findByLookupTypeIgnoreCase(String lookupType, Pageable pageable);

	/** Optional search: matches lookupCode OR meaning. page/size still applied via Pageable. */
	@Query("""
			SELECT v FROM CoreLookupValue v
			WHERE LOWER(v.lookupType) = LOWER(:lookupType)
			  AND v.lookupCode <> '__TYPE__'
			  AND (
			    LOWER(COALESCE(v.lookupCode, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			    OR LOWER(COALESCE(v.meaning, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			  )
			""")
	Page<CoreLookupValue> findByLookupTypeAndSearch(
			@Param("lookupType") String lookupType,
			@Param("search") String search,
			Pageable pageable);

	@Query("""
			SELECT v FROM CoreLookupValue v
			WHERE LOWER(v.lookupType) = LOWER(:lookupType)
			  AND v.lookupCode <> '__TYPE__'
			  AND (:tenantId IS NULL OR v.tenantId IS NULL OR v.tenantId = :tenantId)
			""")
	Page<CoreLookupValue> findVisibleByLookupType(
			@Param("lookupType") String lookupType,
			@Param("tenantId") Long tenantId,
			Pageable pageable);

	@Query("""
			SELECT v FROM CoreLookupValue v
			WHERE LOWER(v.lookupType) = LOWER(:lookupType)
			  AND v.lookupCode <> '__TYPE__'
			  AND (:tenantId IS NULL OR v.tenantId IS NULL OR v.tenantId = :tenantId)
			  AND (
			    LOWER(COALESCE(v.lookupCode, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			    OR LOWER(COALESCE(v.meaning, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			    OR LOWER(COALESCE(v.description, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			  )
			""")
	Page<CoreLookupValue> findVisibleByLookupTypeAndSearch(
			@Param("lookupType") String lookupType,
			@Param("tenantId") Long tenantId,
			@Param("search") String search,
			Pageable pageable);

	@Query("""
			SELECT v.lookupType AS lookupType,
			       MAX(v.lookupTypeDesc) AS lookupName,
			       MAX(v.lookupTypePurpose) AS purpose,
			       MAX(v.editableFlag) AS editableFlag,
			       COUNT(CASE WHEN v.lookupCode = '__TYPE__' THEN NULL ELSE v.lookupValueId END) AS valueCount
			FROM CoreLookupValue v
			WHERE v.lookupType IS NOT NULL
			  AND (:tenantId IS NULL OR v.tenantId IS NULL OR v.tenantId = :tenantId)
			GROUP BY v.lookupType
			ORDER BY v.lookupType
			""")
	List<LookupTypeAggregate> summarizeTypes(@Param("tenantId") Long tenantId);

	@Query("""
			SELECT v FROM CoreLookupValue v
			WHERE LOWER(v.lookupType) = LOWER(:lookupType)
			  AND (:tenantId IS NULL OR v.tenantId IS NULL OR v.tenantId = :tenantId)
			ORDER BY v.lookupValueId ASC
			""")
	List<CoreLookupValue> findVisibleRowsByLookupType(
			@Param("lookupType") String lookupType,
			@Param("tenantId") Long tenantId);

	@Query("""
			SELECT v FROM CoreLookupValue v
			WHERE v.lookupValueId = :lookupValueId
			  AND (:tenantId IS NULL OR v.tenantId IS NULL OR v.tenantId = :tenantId)
			""")
	Optional<CoreLookupValue> findVisibleById(
			@Param("lookupValueId") Long lookupValueId,
			@Param("tenantId") Long tenantId);

	@Query("""
			SELECT COUNT(v) FROM CoreLookupValue v
			WHERE LOWER(v.lookupType) = LOWER(:lookupType)
			  AND LOWER(v.lookupCode) = LOWER(:lookupCode)
			  AND LOWER(COALESCE(v.language, '')) = LOWER(COALESCE(:language, ''))
			  AND (:tenantId IS NULL OR v.tenantId IS NULL OR v.tenantId = :tenantId)
			  AND (:excludeId IS NULL OR v.lookupValueId <> :excludeId)
			""")
	long countDuplicateCode(
			@Param("lookupType") String lookupType,
			@Param("lookupCode") String lookupCode,
			@Param("language") String language,
			@Param("tenantId") Long tenantId,
			@Param("excludeId") Long excludeId);
}
