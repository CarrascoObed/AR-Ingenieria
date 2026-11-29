package com.aring.repository;

import com.aring.model.RevisionInforme;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface RevisionInformeRepository extends JpaRepository<RevisionInforme, Long> {
    Optional<RevisionInforme> findByTareaId(Long tareaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RevisionInforme r where r.tarea.id = :tareaId")
    Optional<RevisionInforme> findByTareaIdForUpdate(@Param("tareaId") Long tareaId);

    List<RevisionInforme> findAllByTarea_IdIn(List<Long> tareaIds);
}
