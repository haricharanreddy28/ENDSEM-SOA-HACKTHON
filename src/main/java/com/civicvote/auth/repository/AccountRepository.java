package com.civicvote.auth.repository;

import com.civicvote.auth.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AccountRepository extends JpaRepository<Account, String> {

    boolean existsByRole(String role);

    List<Account> findByRoleOrderByAccountIdAsc(String role);

    /** Voters allowed to vote in the given election. */
    @Query("SELECT a FROM Account a JOIN a.eligibleElectionIds e WHERE a.role = 'VOTER' AND e = :electionId "
            + "ORDER BY a.accountId")
    List<Account> findVotersEligibleFor(@Param("electionId") Long electionId);
}
