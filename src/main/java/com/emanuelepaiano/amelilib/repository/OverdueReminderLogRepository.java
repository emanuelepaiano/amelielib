package com.emanuelepaiano.amelielib.repository;

import com.emanuelepaiano.amelielib.model.OverdueReminderLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface OverdueReminderLogRepository extends JpaRepository<OverdueReminderLog, Long> {
    // OPS4 (TAG4.1): l'iscritto ha già ricevuto un promemoria dopo la data indicata (cooldown)
    boolean existsByMemberIdAndSentAtAfter(Long memberId, LocalDateTime sentAt);
}
