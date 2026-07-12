package com.programacion.taller3.repositories;

import com.programacion.taller3.domain.Chat;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ChatRepository extends JpaRepository<Chat, Long> {
    List<Chat> findByArchivedFalseOrderByUpdatedAtDesc();

    Optional<Chat> findByIdAndArchivedFalse(Long id);
}
