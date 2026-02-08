package com.bandmanager.repository;

import com.bandmanager.entity.MemberRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemberRoleRepository extends JpaRepository<MemberRole, Long> {

    List<MemberRole> findByBandMemberId(Long bandMemberId);
}
