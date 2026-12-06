package com.select.domain.baby.repository;

import com.select.domain.baby.entity.BabyPermission;
import com.select.domain.baby.entity.BabyPermissionId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Set;

public interface BabyPermissionRepository extends JpaRepository<BabyPermission, BabyPermissionId> {
    void deleteByBabyIdAndBabyMemberId(Long babyId, Long babyMemberId);

    boolean existsByBabyIdAndBabyMemberIdAndPermission(Long babyId, Long babyMemberId, String permission);

    @Query("select p.permission from BabyPermission p where p.babyId = :babyId and p.babyMemberId = :memberId")
    Set<String> findCodes(@Param("babyId") Long babyId, @Param("memberId") Long memberId);

    @Modifying
    @Query("delete from BabyPermission p where p.babyId = :babyId and p.babyMemberId = :memberId and p.permission in :codes")
    void deleteCodes(@Param("babyId") Long babyId, @Param("memberId") Long memberId,
                     @Param("codes") Collection<String> codes);
}
