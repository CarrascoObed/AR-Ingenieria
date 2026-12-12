package com.aring.repository;

import com.aring.model.RevisionInforme;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RevisionInformeRepository extends JpaRepository<RevisionInforme, Long> {
    Optional<RevisionInforme> findByTareaId(Long tareaId);

    List<RevisionInforme> findAllByTarea_IdIn(List<Long> tareaIds);
}
