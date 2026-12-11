package com.deviris.mssettings.repository;

import com.deviris.mssettings.entity.CoreLookupValue;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CoreLookupValueRepository extends JpaRepository<CoreLookupValue, Long> {

	Page<CoreLookupValue> findByLookupTypeIgnoreCase(String lookupType, Pageable pageable);

	/** Optional search: matches lookupCode OR meaning. page/size still applied via Pageable. */
	@Query("""
			SELECT v FROM CoreLookupValue v
			WHERE LOWER(v.lookupType) = LOWER(:lookupType)
			  AND (
			    LOWER(COALESCE(v.lookupCode, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			    OR LOWER(COALESCE(v.meaning, '')) LIKE LOWER(CONCAT('%', CONCAT(:search, '%')))
			  )
			""")
	Page<CoreLookupValue> findByLookupTypeAndSearch(
			@Param("lookupType") String lookupType,
			@Param("search") String search,
			Pageable pageable);
}
