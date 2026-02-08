package com.bandmanager.repository;

import com.bandmanager.entity.BandMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BandMemberRepository extends JpaRepository<BandMember, Long> {

    List<BandMember> findByBandId(Long bandId);

    List<BandMember> findByUserId(Long userId);

    Optional<BandMember> findByBandIdAndUserId(Long bandId, Long userId);

    boolean existsByBandIdAndUserId(Long bandId, Long userId);
}
