package com.focusmode.repository;

import com.focusmode.entity.DevicePairing;
import com.focusmode.entity.FocusSession;
import com.focusmode.entity.FocusSession.SessionStatus;
import com.focusmode.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface FocusSessionRepository extends JpaRepository<FocusSession, Long> {

    List<FocusSession> findByUserOrderByStartedAtDesc(User user);

    List<FocusSession> findAllByOrderByStartedAtDesc();

    Optional<FocusSession> findFirstByUserAndStatusOrderByStartedAtDesc(User user, SessionStatus status);

    Optional<FocusSession> findFirstByDevicePairingAndStatusOrderByStartedAtDesc(DevicePairing devicePairing, SessionStatus status);

    List<FocusSession> findByStatusAndExpiresAtBefore(SessionStatus status, Instant now);

    List<FocusSession> findByStatus(SessionStatus status);
}
